package com.muwani.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.muwani.app.data.AppDatabase
import com.muwani.app.data.BackupException
import com.muwani.app.data.BackupFile
import com.muwani.app.data.MIGRATION_1_2
import com.muwani.app.data.MIGRATION_2_3
import com.muwani.app.data.MIGRATION_3_4
import com.muwani.app.data.MIGRATION_4_5
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import com.muwani.app.ui.edit.EditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Quantity per transaction: the 2 -> 3 migration, the amount math, and backup compatibility. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class QuantityTest {
    private val app = ApplicationProvider.getApplicationContext<MuwaniApp>()
    private val c = app.container

    // viewModelScope -> Dispatchers.Main, which has no looper drain while runBlocking blocks it.
    @Before fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun resetMain() = Dispatchers.resetMain()

    /** Schema statements copied verbatim from schemas/…AppDatabase/2.json, incl. its setupQueries. */
    private val v2Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL, `position` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` INTEGER NOT NULL, `type` TEXT NOT NULL, `categoryId` INTEGER, `note` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)",
        "CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '37e3035c38a69d88bfada820209d8e8f')",
    )

    @Test fun migration_2_to_3_adds_quantity_without_touching_amount() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migration-v2.db")
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            v2Schema.forEach { db.execSQL(it) }
            // No `quantity` column at v2: this is what a pre-upgrade row looks like.
            db.insert(
                "transactions",
                null,
                ContentValues().apply {
                    put("id", 1L)
                    put("amount", 1250L)
                    put("type", "EXPENSE")
                    putNull("categoryId")
                    put("note", "Lunch")
                    put("timestamp", 1_700_000_000_000L)
                },
            )
            db.version = 2
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, "migration-v2.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()
        try {
            val row = db.txnDao().get(1L)!!
            assertEquals(1, row.quantity)
            assertEquals(1250L, row.amount)
            assertEquals("Lunch", row.note)
        } finally {
            db.close()
        }
    }

    @Test fun amount_is_quantity_times_unit_price() = runBlocking {
        c.txns.clear()
        val vm = EditViewModel(c, SavedStateHandle())
        vm.form.first { it.loaded }

        // A zero quantity normalizes to "empty", i.e. one unit, so nothing is saveable until an amount exists.
        vm.setQty("0")
        assertEquals("", vm.form.value.qtyRaw)
        assertFalse(vm.form.value.canSave)

        vm.setAmount("12.50")
        vm.setQty("2")
        vm.save {}

        val row = newest()
        assertEquals(2500L, row.amount)
        assertEquals(2, row.quantity)
    }

    @Test fun backup_keeps_quantity_and_accepts_old_files() = runBlocking {
        c.txns.clear()
        c.txns.upsert(Txn(amount = 2500, type = TxType.EXPENSE, categoryId = null, note = "Coffees", timestamp = 5, quantity = 2))

        val file = File(app.cacheDir, "qty-backup.json")
        c.backup.exportJson(Uri.fromFile(file), "USD")
        assertTrue(file.readText(), file.readText().contains("\"quantity\""))

        c.txns.clear()
        c.backup.restore(c.backup.read(Uri.fromFile(file)))
        val restored = c.txns.all().single()
        assertEquals(2, restored.quantity)
        assertEquals(2500L, restored.amount)

        // A file from the previous app version has no `quantity` key at all.
        val old = File(app.cacheDir, "qty-backup-v1.json").apply {
            writeText(
                """{"app":"muwani","version":1,"exportedAt":0,"currency":"USD","categories":[],
                   "transactions":[{"id":7,"amount":900,"type":"EXPENSE","timestamp":5}]}""",
            )
        }
        c.backup.restore(c.backup.read(Uri.fromFile(old)))
        val migrated = c.txns.get(7)!!
        assertEquals(1, migrated.quantity)
        assertEquals(900L, migrated.amount)

        // Files claiming a newer format are still refused.
        val future = File(app.cacheDir, "qty-backup-future.json").apply {
            writeText("""{"app":"muwani","version":${BackupFile.VERSION + 1},"exportedAt":0,"currency":"USD","categories":[],"transactions":[]}""")
        }
        try {
            c.backup.read(Uri.fromFile(future))
            fail("a newer version should be rejected")
        } catch (_: BackupException) {
        }
    }

    private suspend fun newest(): Txn = withTimeout(5_000) {
        var rows = c.txns.all()
        while (rows.isEmpty()) {
            delay(20)
            rows = c.txns.all()
        }
        rows.last()
    }
}
