package com.muwani.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.AppContainer
import com.muwani.app.data.AppSettings
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.ui.home.range
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

data class Slice(val category: Category?, val amount: Long, val fraction: Float, val count: Int)

data class StatsState(
    val month: YearMonth = YearMonth.now(),
    val type: TxType = TxType.EXPENSE,
    val total: Long = 0,
    val slices: List<Slice> = emptyList(),
    val currency: String = AppSettings().currencyCode,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(c: AppContainer) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())
    private val type = MutableStateFlow(TxType.EXPENSE)

    val state: StateFlow<StatsState> = combine(
        month,
        type,
        month.flatMapLatest { m -> val (s, e) = m.range(); c.txns.observeRange(s, e) },
        c.settings.settings,
    ) { m, t, list, settings ->
        val filtered = list.filter { it.txn.type == t }
        val total = filtered.sumOf { it.txn.amount }
        val slices = filtered.groupBy { it.category?.id }
            .map { (_, items) ->
                val sum = items.sumOf { it.txn.amount }
                Slice(items.first().category, sum, if (total > 0) sum.toFloat() / total else 0f, items.size)
            }
            .sortedByDescending { it.amount }
        StatsState(m, t, total, slices, settings.currencyCode)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsState())

    fun setMonth(m: YearMonth) { month.value = m }
    fun setType(t: TxType) { type.value = t }
}
