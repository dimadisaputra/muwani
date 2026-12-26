package com.muwani.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class TxType {
    EXPENSE,
    INCOME,

    /** Paying a card's debt: money moves from [Txn.accountId] to [Txn.toAccountId]. Neither spending nor income. */
    TRANSFER;

    companion object {
        /** The types a user picks and categories belong to. */
        val categorized = listOf(EXPENSE, INCOME)
    }
}

enum class AccountKind { CASH, BANK, CREDIT_CARD, PAYLATER }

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

/** Where money sits: cash, a bank account, or a card that carries debt. */
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: AccountKind,
    /** Hundredths. Asset: starting balance. Liability: existing debt. */
    val openingBalance: Long = 0,
    /** Hundredths. Only meaningful for [AccountKind.CREDIT_CARD] and [AccountKind.PAYLATER]. */
    val creditLimit: Long? = null,
    /** 1-31. Only meaningful for [AccountKind.CREDIT_CARD] and [AccountKind.PAYLATER]. */
    val dueDay: Int? = null,
) {
    /** Credit cards and paylater carry debt instead of a balance. */
    val isLiability get() = kind == AccountKind.CREDIT_CARD || kind == AccountKind.PAYLATER
}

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
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["toAccountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("categoryId"), Index("timestamp"), Index("accountId"), Index("toAccountId")],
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
    val accountId: Long? = null,
    /** The card being paid; only set for [TxType.TRANSFER]. */
    val toAccountId: Long? = null,
)

data class TxnWithCategory(
    @Embedded val txn: Txn,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: Category?,
    @Relation(parentColumn = "accountId", entityColumn = "id")
    val account: Account? = null,
    @Relation(parentColumn = "toAccountId", entityColumn = "id")
    val toAccount: Account? = null,
) {
    /**
     * Effect on one account's balance, or on overall income minus expense when [accountId] is null.
     * A transfer nets to zero overall.
     */
    fun signedFor(accountId: Long?): Long = when (txn.type) {
        TxType.INCOME -> txn.amount
        TxType.EXPENSE -> -txn.amount
        TxType.TRANSFER -> when (accountId) {
            null -> 0
            txn.toAccountId -> txn.amount
            else -> -txn.amount
        }
    }
}

/** An account plus its net flow (income minus expense, plus transfers in, minus transfers out). */
data class AccountBalance(@Embedded val account: Account, val net: Long) {
    /**
     * Display amount in hundredths: assets grow with [net], liabilities shrink. Never negative —
     * a credit balance just clamps to zero for display; [Account.openingBalance] stays untouched.
     */
    val balance: Long get() = if (account.isLiability) (account.openingBalance - net).coerceAtLeast(0) else account.openingBalance + net

    /** Debt in hundredths; zero for assets. */
    val debt: Long get() = if (account.isLiability) balance else 0L
}
