package com.muwani.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class TxType { EXPENSE, INCOME }

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TxType,
    /** Key into [com.muwani.app.ui.components.CategoryIcons]. */
    val icon: String,
    /** ARGB color. */
    val color: Long,
    /** Sort order within [type]; lower first. */
    val position: Int = 0,
)

/**
 * A single money movement. [amount] is always positive and stored in
 * hundredths of the currency unit (fixed scale 2) to avoid floating point errors.
 */
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("categoryId"), Index("timestamp")],
)
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Long,
    val type: TxType,
    val categoryId: Long?,
    val note: String,
    /** Epoch millis. */
    val timestamp: Long,
    /** How many units this covers; [amount] is already the total, so unit price is amount / quantity. */
    val quantity: Int = 1,
)

data class TxnWithCategory(
    @Embedded val txn: Txn,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: Category?,
) {
    val signedAmount: Long get() = if (txn.type == TxType.INCOME) txn.amount else -txn.amount
}
