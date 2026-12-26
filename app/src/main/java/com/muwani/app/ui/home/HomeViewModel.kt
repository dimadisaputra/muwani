package com.muwani.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.AccountBalance
import com.muwani.app.data.AppContainer
import com.muwani.app.data.AppSettings
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import com.muwani.app.data.TxnWithCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class DayGroup(val date: LocalDate, val items: List<TxnWithCategory>, val net: Long)

data class HomeState(
    val month: YearMonth = YearMonth.now(),
    val balance: Long = 0,
    val income: Long = 0,
    val expense: Long = 0,
    val days: List<DayGroup> = emptyList(),
    val accounts: List<AccountBalance> = emptyList(),
    val debt: Long = 0,
    val currency: String = AppSettings().currencyCode,
    val loading: Boolean = true,
)

fun YearMonth.range(zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> =
    atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
        plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val c: AppContainer) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.now())

    private val monthTxns = month.flatMapLatest { m ->
        val (start, end) = m.range()
        c.txns.observeRange(start, end)
    }

    val state: StateFlow<HomeState> = combine(
        month,
        monthTxns,
        c.txns.observeBalance(),
        c.accounts.observeBalances(),
        c.settings.settings,
    ) { m, list, bal, accounts, s ->
        val zone = ZoneId.systemDefault()
        val days = list.groupBy { java.time.Instant.ofEpochMilli(it.txn.timestamp).atZone(zone).toLocalDate() }
            .map { (d, items) -> DayGroup(d, items, items.sumOf { it.signedAmount }) }
        HomeState(
            month = m,
            balance = bal,
            income = list.filter { it.txn.type == TxType.INCOME }.sumOf { it.txn.amount },
            expense = list.filter { it.txn.type == TxType.EXPENSE }.sumOf { it.txn.amount },
            days = days,
            accounts = accounts,
            debt = accounts.sumOf { it.debt },
            currency = s.currencyCode,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun setMonth(m: YearMonth) { month.value = m }

    fun delete(txn: Txn) = viewModelScope.launch { c.txns.delete(txn) }
    fun restore(txn: Txn) = viewModelScope.launch { c.txns.upsert(txn) }
}
