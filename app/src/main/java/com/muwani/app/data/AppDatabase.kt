package com.muwani.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Category::class, Txn::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun txnDao(): TxnDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "muwani.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(SeedCallback)
                .build()
    }

    private object SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            DefaultCategories.all.forEachIndexed { i, c ->
                val values = ContentValues().apply {
                    put("name", c.name)
                    put("type", c.type.name)
                    put("icon", c.icon)
                    put("color", c.color)
                    put("position", i)
                }
                db.insert("categories", SQLiteDatabase.CONFLICT_NONE, values)
            }
        }
    }
}

/** Adds [Category.position]; existing rows keep their id order. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE categories ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE categories SET position = id")
    }
}

/** Adds [Txn.quantity]; existing rows stay single-unit. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN quantity INTEGER NOT NULL DEFAULT 1")
    }
}

object DefaultCategories {
    val all = listOf(
        Category(name = "Food & Drink", type = TxType.EXPENSE, icon = "restaurant", color = 0xFFE57373),
        Category(name = "Groceries", type = TxType.EXPENSE, icon = "cart", color = 0xFF81C784),
        Category(name = "Transport", type = TxType.EXPENSE, icon = "car", color = 0xFF64B5F6),
        Category(name = "Shopping", type = TxType.EXPENSE, icon = "bag", color = 0xFFBA68C8),
        Category(name = "Bills", type = TxType.EXPENSE, icon = "receipt", color = 0xFFFFB74D),
        Category(name = "Entertainment", type = TxType.EXPENSE, icon = "movie", color = 0xFFF06292),
        Category(name = "Health", type = TxType.EXPENSE, icon = "health", color = 0xFF4DB6AC),
        Category(name = "Other", type = TxType.EXPENSE, icon = "more", color = 0xFF90A4AE),
        Category(name = "Salary", type = TxType.INCOME, icon = "work", color = 0xFF4CAF50),
        Category(name = "Bonus", type = TxType.INCOME, icon = "gift", color = 0xFFFFCA28),
        Category(name = "Investment", type = TxType.INCOME, icon = "savings", color = 0xFF26A69A),
        Category(name = "Other", type = TxType.INCOME, icon = "more", color = 0xFF90A4AE),
    )
}
