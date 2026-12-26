package com.muwani.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TxnDao {
    @Transaction
    @Query("SELECT * FROM transactions WHERE timestamp >= :start AND timestamp < :end ORDER BY timestamp DESC, id DESC")
    fun observeRange(start: Long, end: Long): Flow<List<TxnWithCategory>>

    /** One category's transactions in a range, or the uncategorized ones when [categoryId] is null. */
    @Transaction
    @Query(
        "SELECT * FROM transactions WHERE timestamp >= :start AND timestamp < :end AND type = :type " +
            "AND ((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId) " +
            "ORDER BY timestamp DESC, id DESC",
    )
    fun observeRangeForCategory(start: Long, end: Long, type: TxType, categoryId: Long?): Flow<List<TxnWithCategory>>

    /** One account's whole history including debt payments in or out, newest first. */
    @Transaction
    @Query("SELECT * FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId ORDER BY timestamp DESC, id DESC")
    fun observeForAccount(accountId: Long): Flow<List<TxnWithCategory>>

    /** All income minus all expenses, whatever the account. */
    @Query("SELECT COALESCE(SUM(CASE type WHEN 'INCOME' THEN amount WHEN 'EXPENSE' THEN -amount ELSE 0 END), 0) FROM transactions")
    fun observeBalance(): Flow<Long>

    /** Account of the newest entry that has one, to preselect for the next. */
    @Query("SELECT accountId FROM transactions WHERE type != 'TRANSFER' AND accountId IS NOT NULL ORDER BY id DESC LIMIT 1")
    suspend fun lastUsedAccountId(): Long?

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): Txn?

    @Upsert
    suspend fun upsert(txn: Txn)

    @Delete
    suspend fun delete(txn: Txn)

    @Transaction
    @Query("SELECT * FROM transactions ORDER BY timestamp ASC, id ASC")
    suspend fun allWithCategory(): List<TxnWithCategory>

    @Query("SELECT * FROM transactions ORDER BY id ASC")
    suspend fun all(): List<Txn>

    @Insert
    suspend fun insertAll(items: List<Txn>)

    @Query("DELETE FROM transactions")
    suspend fun clear()
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY kind ASC, id ASC")
    fun observeAll(): Flow<List<Account>>

    @Query("SELECT accounts.*, COALESCE(SUM(CASE WHEN t.type = 'INCOME' OR t.toAccountId = accounts.id THEN t.amount ELSE -t.amount END), 0) AS net FROM accounts LEFT JOIN transactions t ON t.accountId = accounts.id OR t.toAccountId = accounts.id GROUP BY accounts.id ORDER BY accounts.kind ASC, accounts.id ASC")
    fun observeBalances(): Flow<List<AccountBalance>>

    @Query("SELECT * FROM accounts ORDER BY kind ASC, id ASC")
    suspend fun all(): List<Account>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: Long): Account?

    @Upsert
    suspend fun upsert(account: Account)

    @Delete
    suspend fun delete(account: Account)

    @Insert
    suspend fun insertAll(items: List<Account>)

    @Query("DELETE FROM accounts")
    suspend fun clear()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type ASC, position ASC")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun all(): List<Category>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun get(id: Long): Category?

    @Upsert
    suspend fun upsert(category: Category)

    @Delete
    suspend fun delete(category: Category)

    @Insert
    suspend fun insertAll(items: List<Category>)

    /** Multi-row update in one transaction. */
    @Update
    suspend fun updateAll(items: List<Category>)

    @Query("DELETE FROM categories")
    suspend fun clear()
}
