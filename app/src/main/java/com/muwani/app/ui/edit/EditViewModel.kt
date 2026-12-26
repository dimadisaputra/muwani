package com.muwani.app.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val categoryId: Long? = null,
    val note: String = "",
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime? = null,
    val loaded: Boolean = false,
) {
    val isNew get() = id == 0L
    val canSave get() = (AmountInput.toMinor(amountRaw) ?: 0) > 0
}

class EditViewModel(private val c: AppContainer, handle: SavedStateHandle) : ViewModel() {
    private val txnId: Long = handle.get<Long>("id") ?: 0L

    private val _form = MutableStateFlow(EditForm(id = txnId))
    val form: StateFlow<EditForm> = _form.asStateFlow()

    val categories: StateFlow<List<Category>> = c.categories.observeAll()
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
                    amountRaw = money.toRaw(existing.amount),
                    categoryId = existing.categoryId,
                    note = existing.note,
                    date = dt.toLocalDate(),
                    time = dt.toLocalTime(),
                    loaded = true,
                )
            } else {
                val first = c.categories.all().firstOrNull { it.type == TxType.EXPENSE }
                _form.update { it.copy(id = 0, categoryId = first?.id, loaded = true) }
            }
        }
    }

    fun setType(type: TxType) = _form.update { f ->
        if (f.type == type) return@update f
        val cat = categories.value.firstOrNull { it.type == type }
        f.copy(type = type, categoryId = cat?.id)
    }

    fun setAmount(raw: String) = _form.update { it.copy(amountRaw = raw) }
    fun setCategory(id: Long) = _form.update { it.copy(categoryId = id) }
    fun setNote(note: String) = _form.update { it.copy(note = note) }
    fun setDate(date: LocalDate) = _form.update { it.copy(date = date) }
    fun setTime(time: LocalTime) = _form.update { it.copy(time = time) }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        val amount = AmountInput.toMinor(f.amountRaw) ?: return
        if (amount <= 0) return
        val zone = ZoneId.systemDefault()
        // New entries take the current time of day so same-day items stay in entry order.
        val time = f.time ?: LocalTime.now()
        val ts = f.date.atTime(time).atZone(zone).toInstant().toEpochMilli()
        viewModelScope.launch {
            c.txns.upsert(Txn(id = f.id, amount = amount, type = f.type, categoryId = f.categoryId, note = f.note.trim(), timestamp = ts))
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
