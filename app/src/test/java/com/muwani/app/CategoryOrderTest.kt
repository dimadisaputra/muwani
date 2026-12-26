package com.muwani.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.muwani.app.data.AppDatabase
import com.muwani.app.data.Category
import com.muwani.app.data.DefaultCategories
import com.muwani.app.data.MIGRATION_1_2
import com.muwani.app.data.MIGRATION_2_3
import com.muwani.app.data.MIGRATION_3_4
import com.muwani.app.data.MIGRATION_4_5
import com.muwani.app.data.TxType
import com.muwani.app.ui.categories.CategoriesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Category position: the 1 -> 2 migration, reordering, and where new ones land. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CategoryOrderTest {
    @Before fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun resetMain() = Dispatchers.resetMain()

    /** Schema statements copied verbatim from schemas/…AppDatabase/1.json, incl. its setupQueries. */
    private val v1Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` INTEGER NOT NULL, `type` TEXT NOT NULL, `categoryId` INTEGER, `note` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)",
        "CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '59f421f88d47fe4d601e5f2ff2b388a4')",
    )

    @Test fun migration_adds_position_and_keeps_id_order() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migration-v1.db")
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            v1Schema.forEach { db.execSQL(it) }
            listOf(1L to "EXPENSE", 2L to "EXPENSE", 3L to "INCOME", 4L to "INCOME").forEach { (id, type) ->
                db.insert(
                    "categories",
                    null,
                    ContentValues().apply {
                        put("id", id)
                        put("name", "Cat$id")
                        put("type", type)
                        put("icon", "more")
                        put("color", 0xFF000000)
                    },
                )
            }
            db.version = 1
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, "migration-v1.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()
        try {
            val byId = db.categoryDao().all()
            assertEquals(listOf(1L, 2L, 3L, 4L), byId.map { it.id })
            byId.forEach { assertEquals("position of ${it.id}", it.id, it.position.toLong()) }
            // observeAll() is ORDER BY type, position.
            val ordered = db.categoryDao().observeAll().first()
            assertEquals(listOf(1L, 2L, 3L, 4L), ordered.map { it.id })
            assertEquals(listOf(TxType.EXPENSE, TxType.EXPENSE, TxType.INCOME, TxType.INCOME), ordered.map { it.type })
        } finally {
            db.close()
        }
    }

    @Test fun reorder_renumbers_and_new_category_goes_last() = runBlocking {
        val container = ApplicationProvider.getApplicationContext<MuwaniApp>().container
        val vm = CategoriesViewModel(container)
        val watcher = launch { vm.categories.collect {} }
        try {
            val expected = DefaultCategories.all.count { it.type == TxType.EXPENSE }
            await { vm.categories.value.count { it.type == TxType.EXPENSE } == expected }

            val before = vm.categories.value.filter { it.type == TxType.EXPENSE }
            val wanted = before.drop(1) + before.first()
            vm.reorder(wanted)
            await { vm.categories.value.filter { it.type == TxType.EXPENSE }.firstOrNull()?.id == before[1].id }

            val after = vm.categories.value.filter { it.type == TxType.EXPENSE }
            assertEquals(wanted.map { it.id }, after.map { it.id })
            assertEquals((0 until after.size).toList(), after.map(Category::position))

            vm.save(Category(name = "Newest", type = TxType.EXPENSE, icon = "more", color = 0xFF000000))
            await { vm.categories.value.any { it.name == "Newest" } }
            val last = vm.categories.value.last { it.type == TxType.EXPENSE }
            assertEquals("Newest", last.name)
            assertEquals(after.size, last.position)
        } finally {
            watcher.cancel()
        }
    }

    private suspend fun await(cond: () -> Boolean) = withTimeout(10_000) {
        while (!cond()) delay(25)
    }
}
