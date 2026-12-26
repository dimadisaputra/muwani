package com.muwani.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Category::class, Txn::class, Account::class], version = 5, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun txnDao(): TxnDao
    abstract fun categoryDao(): CategoryDao
    abstract fun accountDao(): AccountDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "muwani.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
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
            db.execSQL(DEFAULT_ACCOUNT_INSERT)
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

/** Adds payment accounts; every existing transaction lands on the default Cash account. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(ACCOUNTS_CREATE)
        db.execSQL(DEFAULT_ACCOUNT_INSERT)
        // accountId is nullable with a foreign key, so SQLite cannot ALTER it in; rebuild the table.
        db.execSQL("ALTER TABLE transactions RENAME TO transactions_old")
        db.execSQL(TRANSACTIONS_CREATE)
        db.execSQL(
            "INSERT INTO transactions (id, amount, type, categoryId, note, timestamp, quantity, accountId) " +
                "SELECT id, amount, type, categoryId, note, timestamp, quantity, 1 FROM transactions_old",
        )
        db.execSQL("DROP TABLE transactions_old")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestamp` ON `transactions` (`timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
    }
}

/** Adds [Txn.toAccountId] for debt payments. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE transactions ADD COLUMN toAccountId INTEGER " +
                "REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toAccountId` ON `transactions` (`toAccountId`)")
    }
}

/** Copied verbatim from schemas/…AppDatabase/4.json. */
internal const val ACCOUNTS_CREATE =
    "CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
        "`kind` TEXT NOT NULL, `openingBalance` INTEGER NOT NULL, `creditLimit` INTEGER, `dueDay` INTEGER)"

internal const val TRANSACTIONS_CREATE =
    "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` INTEGER NOT NULL, " +
        "`type` TEXT NOT NULL, `categoryId` INTEGER, `note` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, " +
        "`accountId` INTEGER, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
        "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"

internal const val DEFAULT_ACCOUNT_INSERT =
    "INSERT INTO accounts (id, name, kind, openingBalance, creditLimit, dueDay) VALUES (1, 'Cash', 'CASH', 0, NULL, NULL)"

/** The account every transaction lands on until the user makes another. */
val DefaultAccount = Account(id = 1, name = "Cash", kind = AccountKind.CASH)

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
