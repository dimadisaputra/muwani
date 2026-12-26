package com.muwani.app.ui.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.Account
import com.muwani.app.data.AccountKind
import com.muwani.app.data.AppContainer
import com.muwani.app.data.AppSettings
import com.muwani.app.ui.appViewModel
import com.muwani.app.ui.components.AmountInput
import com.muwani.app.ui.components.GroupingTransformation
import com.muwani.app.ui.components.MoneyFormatter
import com.muwani.app.ui.components.rememberMoneyFormatter
import com.muwani.app.ui.theme.LocalMoneyColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AccountsViewModel(private val c: AppContainer) : ViewModel() {
    /** Null until loaded, so the empty state doesn't flash. */
    val balances = c.accounts.observeBalances().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val currency = c.settings.settings.map { it.currencyCode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings().currencyCode)

    fun save(account: Account) = viewModelScope.launch { c.accounts.upsert(account) }
    fun delete(account: Account) = viewModelScope.launch { c.accounts.delete(account) }
}

internal fun AccountKind.label() = when (this) {
    AccountKind.CASH -> "Cash"
    AccountKind.BANK -> "Bank"
    AccountKind.CREDIT_CARD -> "Credit card"
    AccountKind.PAYLATER -> "Pay later"
}

internal val AccountKind.iconVector: ImageVector
    get() = when (this) {
        AccountKind.CASH -> Icons.Rounded.Payments
        AccountKind.BANK -> Icons.Rounded.AccountBalance
        AccountKind.CREDIT_CARD -> Icons.Rounded.CreditCard
        AccountKind.PAYLATER -> Icons.Rounded.Schedule
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(onBack: () -> Unit) {
    val vm = appViewModel { c, _ -> AccountsViewModel(c) }
    val balances by vm.balances.collectAsStateWithLifecycle()
    val currency by vm.currency.collectAsStateWithLifecycle()
    val money = rememberMoneyFormatter(currency)
    var editing by remember { mutableStateOf<Account?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accounts") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = Account(name = "", kind = AccountKind.CASH) }) {
                Icon(Icons.Rounded.Add, "Add account")
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
        ) {
            if (balances?.isEmpty() == true) {
                item {
                    Text(
                        "No accounts yet. Tap + to add one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(balances.orEmpty(), key = { it.account.id }) { b ->
                val debt = b.account.isLiability
                ListItem(
                    modifier = Modifier.clickable { editing = b.account },
                    leadingContent = { Icon(b.account.kind.iconVector, contentDescription = null) },
                    headlineContent = { Text(b.account.name) },
                    supportingContent = { Text(b.account.subtitle(money)) },
                    trailingContent = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (b.balance < 0) "−" + money.format(-b.balance) else money.format(b.balance),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (debt) LocalMoneyColors.current.expense else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            if (debt) {
                                Text("Debt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                )
            }
        }
    }

    editing?.let { acc ->
        AccountDialog(
            initial = acc,
            money = money,
            onDismiss = { editing = null },
            onSave = { vm.save(it); editing = null },
            onDelete = if (acc.id != 0L) ({ vm.delete(acc); editing = null }) else null,
        )
    }
}

private fun Account.subtitle(money: MoneyFormatter): String {
    val kindLabel = kind.label()
    if (!isLiability) return kindLabel
    val parts = mutableListOf(kindLabel)
    creditLimit?.let { parts += "Limit " + money.format(it) }
    dueDay?.let { parts += "Due day $it" }
    return parts.joinToString(" · ")
}

@Composable
private fun AccountDialog(
    initial: Account,
    money: MoneyFormatter,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var kindName by rememberSaveable { mutableStateOf(initial.kind.name) }
    var openingRaw by rememberSaveable { mutableStateOf(money.toRaw(initial.openingBalance)) }
    var limitRaw by rememberSaveable { mutableStateOf(money.toRaw(initial.creditLimit ?: 0L)) }
    var dueRaw by rememberSaveable { mutableStateOf(initial.dueDay?.toString() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val kind = AccountKind.valueOf(kindName)
    val liability = kind == AccountKind.CREDIT_CARD || kind == AccountKind.PAYLATER

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${initial.name}\"?") },
            text = { Text("Its transactions stay, but become unassigned. Nothing is deleted except the account.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New account" else "Edit account") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                KindField(kind, onPick = { kindName = it.name })
                Spacer(Modifier.height(12.dp))
                MoneyField(
                    value = openingRaw,
                    onValueChange = { openingRaw = it },
                    label = if (liability) "Current debt" else "Starting balance",
                    money = money,
                )
                if (liability) {
                    Spacer(Modifier.height(12.dp))
                    MoneyField(
                        value = limitRaw,
                        onValueChange = { limitRaw = it },
                        label = "Credit limit (optional)",
                        money = money,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = dueRaw,
                        onValueChange = { dueRaw = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Due day (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            kind = kind,
                            openingBalance = AmountInput.toMinor(openingRaw) ?: 0L,
                            creditLimit = if (liability) AmountInput.toMinor(limitRaw) else null,
                            dueDay = if (liability) dueRaw.toIntOrNull()?.coerceIn(1, 31) else null,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindField(kind: AccountKind, onPick: (AccountKind) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = kind.label(),
            onValueChange = {},
            readOnly = true,
            label = { Text("Type") },
            leadingIcon = { Icon(kind.iconVector, contentDescription = null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AccountKind.entries.forEach { k ->
                DropdownMenuItem(
                    text = { Text(k.label()) },
                    leadingIcon = { Icon(k.iconVector, contentDescription = null) },
                    onClick = { onPick(k); expanded = false },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@Composable
private fun MoneyField(value: String, onValueChange: (String) -> Unit, label: String, money: MoneyFormatter) {
    val grouping = remember { GroupingTransformation() }
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(AmountInput.sanitize(it, money.fractionDigits)) },
        label = { Text(label) },
        prefix = { Text(money.symbol) },
        singleLine = true,
        visualTransformation = grouping,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (money.fractionDigits > 0) KeyboardType.Decimal else KeyboardType.Number,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
