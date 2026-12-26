package com.muwani.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.muwani.app.data.Account
import com.muwani.app.data.AccountKind
import com.muwani.app.data.AppDatabase
import com.muwani.app.data.MIGRATION_1_2
import com.muwani.app.data.MIGRATION_2_3
import com.muwani.app.data.MIGRATION_3_4
import com.muwani.app.data.MIGRATION_4_5
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Payment accounts: the 3 -> 4 migration, debt math and the backup format. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AccountsTest {
    private val app = ApplicationProvider.getApplicationContext<MuwaniApp>()
    private val c = app.container

    @Before fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun resetMain() = Dispatchers.resetMain()

    /** Schema statements copied verbatim from schemas/…AppDatabase/3.json, incl. its setupQueries. */
    private val v3Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` INTEGER NOT NULL, `type` TEXT NOT NULL, `categoryId` INTEGER, `note` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)",
        "CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '75cba58c31ffb8cce36d987b8d059491')",
    )

    @Test fun migration_3_to_4_keeps_rows_and_assigns_cash() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migration-v3.db")
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            v3Schema.forEach { db.execSQL(it) }
            db.insert(
                "categories",
                null,
                ContentValues().apply {
                    put("id", 1L)
                    put("name", "Food & Drink")
                    put("type", "EXPENSE")
                    put("icon", "restaurant")
                    put("color", 0xFFE57373)
                    put("position", 0)
                },
            )
            db.insert(
                "transactions",
                null,
                ContentValues().apply {
                    put("id", 1L)
                    put("amount", 1000L)
                    put("type", "EXPENSE")
                    put("categoryId", 1L)
                    put("note", "Coffee")
                    put("timestamp", 1_700_000_000_000L)
                    put("quantity", 2)
                },
            )
            db.version = 3
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, "migration-v3.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()
        try {
            val expected = Txn(
                id = 1,
                amount = 1000,
                type = TxType.EXPENSE,
                categoryId = 1,
                note = "Coffee",
                timestamp = 1_700_000_000_000,
                quantity = 2,
                accountId = 1,
            )
            assertEquals(expected, db.txnDao().get(1))

            val accounts = db.accountDao().all()
            assertEquals(1, accounts.size)
            assertEquals(1L, accounts.single().id)
            assertEquals(AccountKind.CASH, accounts.single().kind)
            assertEquals("Cash", accounts.single().name)
        } finally {
            db.close()
        }
    }

    @Test fun credit_card_expense_raises_debt() = runBlocking {
        val cash = c.accounts.all().first()
        c.accounts.upsert(Account(name = "Visa", kind = AccountKind.CREDIT_CARD))
        val cardId = c.accounts.all().first { it.name == "Visa" }.id
        c.txns.upsert(
            Txn(amount = 2500, type = TxType.EXPENSE, categoryId = null, note = "", timestamp = 1_000, accountId = cardId),
        )

        val balances = c.accounts.observeBalances().first()
        val card = balances.first { it.account.id == cardId }
        assertEquals(-2500L, card.net)
        assertEquals(2500L, card.debt)
        assertEquals(0L, balances.first { it.account.id == cash.id }.balance)
    }

    @Test fun payment_lowers_both_accounts_and_survives_backup() = runBlocking {
        c.accounts.upsert(Account(name = "Visa", kind = AccountKind.CREDIT_CARD, openingBalance = 10_000))
        val cardId = c.accounts.all().first { it.name == "Visa" }.id
        c.txns.upsert(Txn(amount = 4_000, type = TxType.TRANSFER, categoryId = null, note = "", timestamp = 1, accountId = 1, toAccountId = cardId))
        suspend fun check() {
            val b = c.accounts.observeBalances().first().associateBy { it.account.id }
            assertEquals(6_000L, b[cardId]!!.debt)
            assertEquals(-4_000L, b[1L]!!.balance)
            assertEquals(0L, c.txns.observeBalance().first())
            assertEquals(4_000L, c.txns.observeForAccount(cardId).first().single().signedFor(cardId))
            assertEquals(-4_000L, c.txns.observeForAccount(1).first().single().signedFor(1))
        }
        check()
        val file = File(app.cacheDir, "payment.json")
        c.backup.exportJson(Uri.fromFile(file), "USD")
        c.txns.clear()
        c.accounts.clear()
        c.backup.restore(c.backup.read(Uri.fromFile(file)))
        check()

        // Deleting the card must not give the bank its money back.
        c.accounts.delete(c.accounts.get(cardId)!!)
        assertEquals(-4_000L, c.accounts.observeBalances().first().single().balance)
    }

    @Test fun backup_round_trips_accounts_and_backfills_old_files() = runBlocking {
        val account = Account(name = "Bangkok Bank", kind = AccountKind.BANK, openingBalance = 500_000)
        c.accounts.upsert(account)
        val accountId = c.accounts.all().first { it.name == "Bangkok Bank" }.id
        c.txns.upsert(
            Txn(amount = 1250, type = TxType.EXPENSE, categoryId = null, note = "Lunch", timestamp = 1_700_000_000_000, accountId = accountId),
        )

        val file = File(app.cacheDir, "accounts.json")
        c.backup.exportJson(Uri.fromFile(file), "THB")
        val text = file.readText()
        assertTrue(text, text.contains("\"accounts\""))
        assertTrue(text, text.contains("\"accountId\""))

        c.txns.clear()
        c.accounts.clear()
        c.backup.restore(c.backup.read(Uri.fromFile(file)))

        val restored = c.accounts.all().first { it.name == "Bangkok Bank" }
        assertEquals(accountId, restored.id)
        assertEquals(AccountKind.BANK, restored.kind)
        assertEquals(500_000L, restored.openingBalance)
        assertEquals(accountId, c.txns.all().single().accountId)

        // A v2 file has no accounts list at all; the app must still end up with one.
        val old = File(app.cacheDir, "v2.json").apply {
            writeText(
                """{"app":"muwani","version":2,"exportedAt":0,"currency":"USD","categories":[],
                   "transactions":[{"id":7,"amount":100,"type":"EXPENSE","note":"","timestamp":5}]}""",
            )
        }
        c.backup.restore(c.backup.read(Uri.fromFile(old)))

        val cash = c.accounts.all().single()
        assertEquals(AccountKind.CASH, cash.kind)
        assertEquals(cash.id, c.txns.all().single().accountId)
    }
}
