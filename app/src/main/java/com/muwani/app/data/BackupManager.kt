package com.muwani.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable
data class BackupFile(
    val app: String = APP_ID,
    val version: Int = VERSION,
    val exportedAt: Long,
    val currency: String,
    val categories: List<CategoryDto>,
    /** Absent in v1 and v2 files. */
    val accounts: List<AccountDto> = emptyList(),
    val transactions: List<TxnDto>,
) {
    companion object {
        const val APP_ID = "muwani"
        const val VERSION = 4
    }
}

@Serializable
data class CategoryDto(val id: Long, val name: String, val type: String, val icon: String, val color: Long, val position: Int = 0)

@Serializable
data class AccountDto(
    val id: Long,
    val name: String,
    val kind: String,
    /** Hundredths. */
    val openingBalance: Long = 0,
    val creditLimit: Long? = null,
    val dueDay: Int? = null,
)

@Serializable
data class TxnDto(
    val id: Long,
    /** Hundredths of the currency unit. */
    val amount: Long,
    val type: String,
    val categoryId: Long? = null,
    val note: String = "",
    val timestamp: Long,
    /** Units covered by [amount]; older backups predate this and mean 1. */
    val quantity: Int = 1,
    val accountId: Long? = null,
    /** Only for TRANSFER; absent before v4. */
    val toAccountId: Long? = null,
)

class BackupException(message: String) : Exception(message)

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportJson(uri: Uri, currency: String): Int = withContext(Dispatchers.IO) {
        val categories = db.categoryDao().all()
        val accounts = db.accountDao().all()
        val txns = db.txnDao().all()
        val backup = BackupFile(
            exportedAt = System.currentTimeMillis(),
            currency = currency,
            categories = categories.map { CategoryDto(it.id, it.name, it.type.name, it.icon, it.color, it.position) },
            accounts = accounts.map { AccountDto(it.id, it.name, it.kind.name, it.openingBalance, it.creditLimit, it.dueDay) },
            transactions = txns.map { TxnDto(it.id, it.amount, it.type.name, it.categoryId, it.note, it.timestamp, it.quantity, it.accountId, it.toAccountId) },
        )
        write(uri, json.encodeToString(BackupFile.serializer(), backup))
        txns.size
    }

    suspend fun exportCsv(uri: Uri): Int = withContext(Dispatchers.IO) {
        val rows = db.txnDao().allWithCategory()
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
        val sb = StringBuilder("date,type,category,amount,note\n")
        rows.forEach { r ->
            sb.append(fmt.format(Instant.ofEpochMilli(r.txn.timestamp))).append(',')
                .append(r.txn.type.name.lowercase()).append(',')
                .append(csv(r.category?.name ?: r.toAccount?.let { "Payment to ${it.name}" } ?: "")).append(',')
                .append(BigDecimal.valueOf(if (r.txn.type == TxType.TRANSFER) r.txn.amount else r.signedFor(null), 2).toPlainString()).append(',')
                .append(csv(r.txn.note)).append('\n')
        }
        write(uri, sb.toString())
        rows.size
    }

    /** Parses and validates a backup without touching the database. */
    suspend fun read(uri: Uri): BackupFile = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            ?: throw BackupException("Couldn't open the file")
        val backup = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            throw BackupException("This isn't a valid Muwani backup")
        }
        if (backup.app != BackupFile.APP_ID) throw BackupException("This isn't a Muwani backup")
        if (backup.version > BackupFile.VERSION) throw BackupException("Backup is from a newer app version. Please update Muwani.")
        val types = TxType.entries.map { it.name }.toSet()
        val kinds = AccountKind.entries.map { it.name }.toSet()
        val categoryIds = backup.categories.map { it.id }.toSet()
        val accountIds = backup.accounts.map { it.id }.toSet()
        if (categoryIds.size != backup.categories.size) throw BackupException("Backup has duplicate categories")
        if (accountIds.size != backup.accounts.size) throw BackupException("Backup has duplicate accounts")
        if (backup.transactions.map { it.id }.toSet().size != backup.transactions.size) throw BackupException("Backup has duplicate transactions")
        if (backup.categories.any { c -> TxType.categorized.none { it.name == c.type } } ||
            backup.accounts.any { it.kind !in kinds } ||
            backup.transactions.any { it.type !in types || it.amount < 0 || it.quantity < 1 }
        ) {
            throw BackupException("Backup contains invalid data")
        }
        backup
    }

    /** Replaces all local data with the backup contents. */
    suspend fun restore(backup: BackupFile) = withContext(Dispatchers.IO) {
        val categoryIds = backup.categories.map { it.id }.toSet()
        val accountIds = backup.accounts.map { it.id }.toSet()
        db.withTransaction {
            db.txnDao().clear()
            db.accountDao().clear()
            db.categoryDao().clear()
            db.categoryDao().insertAll(backup.categories.map { Category(it.id, it.name, TxType.valueOf(it.type), it.icon, it.color, it.position) })
            db.accountDao().insertAll(
                backup.accounts.map {
                    Account(it.id, it.name, AccountKind.valueOf(it.kind), it.openingBalance, it.creditLimit, it.dueDay)
                },
            )
            // v1 and v2 backups have no accounts; never leave the app account-less.
            val fallbackAccountId = if (backup.accounts.isEmpty()) {
                db.accountDao().insertAll(listOf(DefaultAccount))
                DefaultAccount.id
            } else {
                null
            }
            db.txnDao().insertAll(
                backup.transactions.map {
                    Txn(
                        id = it.id,
                        amount = it.amount,
                        type = TxType.valueOf(it.type),
                        // Drop dangling references instead of failing the FK constraint.
                        categoryId = it.categoryId?.takeIf { id -> id in categoryIds },
                        note = it.note,
                        timestamp = it.timestamp,
                        quantity = it.quantity.coerceAtLeast(1),
                        accountId = it.accountId?.takeIf { id -> id in accountIds } ?: fallbackAccountId,
                        toAccountId = it.toAccountId?.takeIf { id -> id in accountIds && it.type == TxType.TRANSFER.name },
                    )
                },
            )
        }
        settings.setCurrency(backup.currency)
    }

    private fun write(uri: Uri, content: String) {
        // "wt" truncates when overwriting an existing file.
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw BackupException("Couldn't create the file")
        out.bufferedWriter().use { it.write(content) }
    }

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
}
