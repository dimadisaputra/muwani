package com.muwani.app.ui.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.AppContainer
import com.muwani.app.data.AppSettings
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import com.muwani.app.data.TxnWithCategory
import com.muwani.app.ui.home.range
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

data class CategoryTxnsState(
    val category: Category? = null,
    val total: Long = 0,
    val count: Int = 0,
    val items: List<TxnWithCategory> = emptyList(),
    val currency: String = AppSettings().currencyCode,
)

class CategoryTxnsViewModel(private val c: AppContainer, handle: SavedStateHandle) : ViewModel() {
    /** Route id 0 means the uncategorized bucket. */
    private val categoryId: Long? = (handle.get<Long>("id") ?: 0L).takeIf { it != 0L }
    val month: YearMonth = handle.get<String>("month")
        ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        ?: YearMonth.now()
    private val type: TxType = handle.get<String>("type")
        ?.let { runCatching { TxType.valueOf(it) }.getOrNull() }
        ?: TxType.EXPENSE

    private val items: Flow<List<TxnWithCategory>> = month.range().let { (start, end) ->
        c.txns.observeRangeForCategory(start, end, type, categoryId)
    }

    private val category: Flow<Category?> = flow { emit(categoryId?.let { c.categories.get(it) }) }

    val state: StateFlow<CategoryTxnsState> = combine(items, category, c.settings.settings) { list, cat, s ->
        CategoryTxnsState(
            category = cat,
            total = list.sumOf { it.txn.amount },
            count = list.size,
            items = list,
            currency = s.currencyCode,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryTxnsState())

    fun delete(txn: Txn) = viewModelScope.launch { c.txns.delete(txn) }
    fun restore(txn: Txn) = viewModelScope.launch { c.txns.upsert(txn) }
}
