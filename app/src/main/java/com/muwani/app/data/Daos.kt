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

    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE -amount END), 0) FROM transactions")
    fun observeBalance(): Flow<Long>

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
