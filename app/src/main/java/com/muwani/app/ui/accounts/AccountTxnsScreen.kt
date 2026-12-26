package com.muwani.app.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.AccountBalance
import com.muwani.app.data.AppContainer
import com.muwani.app.data.Txn
import com.muwani.app.ui.appViewModel
import com.muwani.app.ui.components.BottomButton
import com.muwani.app.ui.components.DayGroup
import com.muwani.app.ui.components.MoneyFormatter
import com.muwani.app.ui.components.byDay
import com.muwani.app.ui.components.offerUndo
import com.muwani.app.ui.components.rememberMoneyFormatter
import com.muwani.app.ui.components.txnDays
import com.muwani.app.ui.theme.LocalMoneyColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountTxnsState(val account: AccountBalance?, val days: List<DayGroup>, val currency: String)

class AccountTxnsViewModel(private val c: AppContainer, handle: SavedStateHandle) : ViewModel() {
    val accountId: Long = handle.get<Long>("id") ?: 0L

    /** Null until loaded, so the empty state doesn't flash. */
    val state = combine(
        c.accounts.observeBalances(),
        c.txns.observeForAccount(accountId),
        c.settings.settings,
    ) { accounts, txns, s ->
        AccountTxnsState(accounts.find { it.account.id == accountId }, txns.byDay(accountId), s.currencyCode)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(txn: Txn) = viewModelScope.launch { c.txns.delete(txn) }
    fun restore(txn: Txn) = viewModelScope.launch { c.txns.upsert(txn) }
}

/** Every transaction of one account, by day. All time, so the list adds up to the balance on top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountTxnsScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onPay: (Long) -> Unit) {
    val vm = appViewModel { c, h -> AccountTxnsViewModel(c, h) }
    val loaded by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        loaded?.account?.account?.name.orEmpty(),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
        bottomBar = {
            if ((loaded?.account?.debt ?: 0) > 0) BottomButton("Pay debt", onClick = { onPay(vm.accountId) })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val state = loaded ?: return@Scaffold
        val money = rememberMoneyFormatter(state.currency)
        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            state.account?.let { item(key = "header") { Header(it, money) } }
            if (state.days.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "No transactions in this account yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            txnDays(
                state.days,
                money,
                onOpen = onOpen,
                onDelete = { txn ->
                    vm.delete(txn)
                    scope.launch { if (snackbar.offerUndo()) vm.restore(txn) }
                },
                accountId = vm.accountId,
            )
        }
    }
}

@Composable
private fun Header(b: AccountBalance, money: MoneyFormatter) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Text(
            b.account.kind.label() + if (b.account.isLiability) " · Debt" else " · Balance",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            money.formatBalance(b.balance),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (b.debt > 0) LocalMoneyColors.current.expense else Color.Unspecified,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
        )
    }
}
