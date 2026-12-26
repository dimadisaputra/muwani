package com.muwani.app.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.Account
import com.muwani.app.data.AppContainer
import com.muwani.app.data.AppSettings
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import com.muwani.app.ui.components.AmountInput
import com.muwani.app.ui.components.MoneyFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class EditForm(
    val id: Long = 0,
    val type: TxType = TxType.EXPENSE,
    val amountRaw: String = "",
    val qtyRaw: String = "1",
    val categoryId: Long? = null,
    val accountId: Long? = null,
    /** The card being paid, for [TxType.TRANSFER]. */
    val toAccountId: Long? = null,
    /** What is owed on that card; a payment can't exceed it. */
    val maxAmount: Long? = null,
    val note: String = "",
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime? = null,
    val loaded: Boolean = false,
) {
    val isNew get() = id == 0L

    /** Blank or unparsable input behaves as a single unit. */
    val qty get() = (qtyRaw.toIntOrNull() ?: 1).coerceAtLeast(1)
    val total get() = (AmountInput.toMinor(amountRaw) ?: 0) * qty
    val isPayment get() = type == TxType.TRANSFER
    val overpaid get() = maxAmount != null && total > maxAmount
    val canSave get() = total > 0 && !overpaid && (!isPayment || accountId != null)
}

class EditViewModel(private val c: AppContainer, handle: SavedStateHandle) : ViewModel() {
    private val txnId: Long = handle.get<Long>("id") ?: 0L

    /** Set when opened from a card's "Pay debt" button. */
    private val payTo: Long = handle.get<Long>("payTo") ?: 0L

    private val _form = MutableStateFlow(EditForm(id = txnId))
    val form: StateFlow<EditForm> = _form.asStateFlow()

    val categories: StateFlow<List<Category>> = c.categories.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val accounts: StateFlow<List<Account>> = c.accounts.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currency: StateFlow<String> = c.settings.settings.map { it.currencyCode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings().currencyCode)

    init {
        viewModelScope.launch {
            val money = MoneyFormatter(c.settings.settings.first().currencyCode)
            val existing = if (txnId != 0L) c.txns.get(txnId) else null
            if (existing != null) {
                val dt = Instant.ofEpochMilli(existing.timestamp).atZone(ZoneId.systemDefault())
                _form.value = EditForm(
                    id = existing.id,
                    type = existing.type,
                    amountRaw = money.toRaw(existing.amount / existing.quantity.coerceAtLeast(1)),
                    qtyRaw = existing.quantity.toString(),
                    categoryId = existing.categoryId,
                    accountId = existing.accountId,
                    toAccountId = existing.toAccountId,
                    // This payment is already taken off the debt, so add it back.
                    maxAmount = existing.toAccountId?.let { owed(it, money, existing.amount) },
                    note = existing.note,
                    date = dt.toLocalDate(),
                    time = dt.toLocalTime(),
                    loaded = true,
                )
            } else if (payTo != 0L) {
                val debt = owed(payTo, money)
                _form.value = EditForm(
                    type = TxType.TRANSFER,
                    amountRaw = money.toRaw(debt),
                    accountId = c.accounts.all().firstOrNull { !it.isLiability }?.id,
                    toAccountId = payTo,
                    maxAmount = debt,
                    loaded = true,
                )
            } else {
                val first = c.categories.all().filter { it.type == TxType.EXPENSE }.minByOrNull { it.position }
                val account = c.txns.lastUsedAccountId() ?: c.accounts.all().firstOrNull()?.id
                _form.update { it.copy(id = 0, categoryId = first?.id, accountId = account, loaded = true) }
            }
        }
    }

    /** Debt on a card, not counting [paid], rounded the way the amount field shows it. */
    private suspend fun owed(cardId: Long, money: MoneyFormatter, paid: Long = 0): Long {
        val card = c.accounts.observeBalances().first().find { it.account.id == cardId } ?: return paid
        val debt = (card.account.openingBalance - card.net + paid).coerceAtLeast(paid)
        return AmountInput.toMinor(money.toRaw(debt)) ?: 0L
    }

    fun setType(type: TxType) = _form.update { f ->
        if (f.type == type) return@update f
        val cat = categories.value.firstOrNull { it.type == type }
        f.copy(type = type, categoryId = cat?.id)
    }

    fun setAmount(raw: String) = _form.update { it.copy(amountRaw = raw) }

    /** Digits only, at most 4, no leading zeros; empty means one unit. */
    fun setQty(raw: String) = _form.update { it.copy(qtyRaw = raw.filter { ch -> ch.isDigit() }.take(4).trimStart('0')) }

    fun setCategory(id: Long) = _form.update { it.copy(categoryId = id) }
    fun setAccount(id: Long) = _form.update { it.copy(accountId = id) }
    fun setNote(note: String) = _form.update { it.copy(note = note) }
    fun setDate(date: LocalDate) = _form.update { it.copy(date = date) }
    fun setTime(time: LocalTime) = _form.update { it.copy(time = time) }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (!f.canSave) return
        val unitPrice = AmountInput.toMinor(f.amountRaw) ?: return
        val qty = f.qty
        val amount = unitPrice * qty
        if (amount <= 0) return
        val zone = ZoneId.systemDefault()
        // New entries take the current time of day so same-day items stay in entry order.
        val time = f.time ?: LocalTime.now()
        val ts = f.date.atTime(time).atZone(zone).toInstant().toEpochMilli()
        viewModelScope.launch {
            c.txns.upsert(
                Txn(
                    id = f.id,
                    amount = amount,
                    type = f.type,
                    categoryId = f.categoryId,
                    note = f.note.trim(),
                    timestamp = ts,
                    quantity = qty,
                    accountId = f.accountId,
                    toAccountId = f.toAccountId,
                ),
            )
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            c.txns.get(txnId)?.let { c.txns.delete(it) }
            onDone()
        }
    }
}
