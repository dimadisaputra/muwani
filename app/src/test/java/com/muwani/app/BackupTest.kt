package com.muwani.app

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.muwani.app.data.BackupException
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val app = ApplicationProvider.getApplicationContext<MuwaniApp>()
    private val c = app.container

    @Test fun export_then_restore_round_trips() = runBlocking {
        val cats = c.categories.all()
        assertEquals(12, cats.size) // seeded defaults
        val food = cats.first { it.name == "Food & Drink" }
        c.txns.upsert(Txn(amount = 1250, type = TxType.EXPENSE, categoryId = food.id, note = "Lunch, with \"friends\"", timestamp = 1_700_000_000_000))
        c.txns.upsert(Txn(amount = 500000, type = TxType.INCOME, categoryId = null, note = "", timestamp = 1_700_000_100_000))
        c.settings.setCurrency("EUR")

        val file = File(app.cacheDir, "backup.json")
        val n = c.backup.exportJson(Uri.fromFile(file), "EUR")
        assertEquals(2, n)
        val before = c.txns.all()

        // Wipe and change state, then restore
        c.txns.clear()
        c.categories.delete(food)
        c.settings.setCurrency("USD")

        val parsed = c.backup.read(Uri.fromFile(file))
        c.backup.restore(parsed)

        assertEquals(before, c.txns.all())
        assertEquals(cats, c.categories.all())
        assertEquals("EUR", c.settings.settings.first().currencyCode)
        assertEquals(-1250L + 500000L, c.txns.observeBalance().first())
    }

    @Test fun csv_escapes_fields() = runBlocking {
        c.txns.upsert(Txn(amount = 1999, type = TxType.EXPENSE, categoryId = null, note = "a,b \"c\"", timestamp = 0))
        val file = File(app.cacheDir, "out.csv")
        c.backup.exportCsv(Uri.fromFile(file))
        val lines = file.readLines()
        assertEquals("date,type,category,amount,note", lines[0])
        assertTrue(lines[1], lines[1].endsWith(",expense,,-19.99,\"a,b \"\"c\"\"\""))
    }

    @Test fun rejects_garbage_and_dangling_refs_are_dropped() = runBlocking {
        val bad = File(app.cacheDir, "bad.json").apply { writeText("{\"hello\":1}") }
        try { c.backup.read(Uri.fromFile(bad)); fail() } catch (_: BackupException) {}

        val dangling = File(app.cacheDir, "d.json").apply {
            writeText(
                """{"app":"muwani","version":1,"exportedAt":0,"currency":"USD","categories":[],
                   "transactions":[{"id":7,"amount":100,"type":"EXPENSE","categoryId":99,"timestamp":5}]}""",
            )
        }
        c.backup.restore(c.backup.read(Uri.fromFile(dangling)))
        val t = c.txns.get(7)!!
        assertNull(t.categoryId)
        assertEquals(0, c.categories.all().size)
    }
}
