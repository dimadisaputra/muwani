package com.muwani.app.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muwani.app.BuildConfig
import com.muwani.app.data.ThemeMode
import com.muwani.app.ui.appViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onCategories: () -> Unit, onAccounts: () -> Unit) {
    val vm = appViewModel { c, _ -> SettingsViewModel(c) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showTheme by rememberSaveable { mutableStateOf(false) }
    var showCurrency by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val stamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::exportJson)
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(vm::exportCsv)
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::readImport)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings", fontWeight = FontWeight.SemiBold) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            Section("General")
            val cur = runCatching { Currency.getInstance(settings.currencyCode) }.getOrNull()
            Item(Icons.Rounded.Payments, "Currency", cur?.let { "${it.getDisplayName(Locale.getDefault())} (${it.currencyCode})" } ?: settings.currencyCode) {
                showCurrency = true
            }
            Item(Icons.Rounded.Category, "Categories", "Add, rename or recolor", onCategories)
            Item(Icons.Rounded.AccountBalanceWallet, "Accounts", "Cash, bank, cards and their balances", onAccounts)

            Section("Appearance")
            Item(Icons.Rounded.DarkMode, "Theme", themeLabel(settings.themeMode)) { showTheme = true }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    modifier = Modifier.clickable { vm.setDynamic(!settings.dynamicColor) },
                    leadingContent = { Icon(Icons.Rounded.Palette, null) },
                    headlineContent = { Text("Dynamic color") },
                    supportingContent = { Text("Match your wallpaper colors") },
                    trailingContent = { Switch(checked = settings.dynamicColor, onCheckedChange = vm::setDynamic) },
                )
            }

            Section("Backup")
            Item(Icons.Rounded.Upload, "Export backup", "Save all data to a JSON file") {
                exportJson.launch("muwani-backup-$stamp.json")
            }
            Item(Icons.Rounded.Download, "Import backup", "Restore from a JSON file") {
                importJson.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*"))
            }
            Item(Icons.Rounded.TableChart, "Export CSV", "For spreadsheets") {
                exportCsv.launch("muwani-transactions-$stamp.csv")
            }
            Text(
                "Your data is stored only on this device. Muwani has no internet access — keep a backup file somewhere safe.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Section("About")
            Item(Icons.Rounded.Info, "Muwani", "Version ${BuildConfig.VERSION_NAME}", null)
        }
    }

    if (showTheme) {
        AlertDialog(
            onDismissRequest = { showTheme = false },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = settings.themeMode == mode,
                                    role = Role.RadioButton,
                                    onClick = { vm.setTheme(mode); showTheme = false },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.themeMode == mode, onClick = null)
                            Text(themeLabel(mode), Modifier.padding(start = 16.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTheme = false }) { Text("Close") } },
        )
    }

    if (showCurrency) {
        CurrencyDialog(
            selected = settings.currencyCode,
            onPick = { vm.setCurrency(it); showCurrency = false },
            onDismiss = { showCurrency = false },
        )
    }

    pending?.let { backup ->
        val date = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")
            .format(Instant.ofEpochMilli(backup.exportedAt).atZone(ZoneId.systemDefault()))
        AlertDialog(
            onDismissRequest = vm::cancelImport,
            title = { Text("Replace all data?") },
            text = {
                Text(
                    "This backup from $date has ${backup.transactions.size} transactions and " +
                        "${backup.categories.size} categories. Everything currently in the app will be replaced.",
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmImport) { Text("Replace") } },
            dismissButton = { TextButton(onClick = vm::cancelImport) { Text("Cancel") } },
        )
    }
}

private fun themeLabel(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> "System default"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun Item(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: (() -> Unit)?) {
    ListItem(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
    )
}

@Composable
private fun CurrencyDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember {
        Currency.getAvailableCurrencies()
            .filter { runCatching { it.getDisplayName(Locale.getDefault()) }.isSuccess }
            .sortedBy { it.getDisplayName(Locale.getDefault()) }
    }
    val filtered = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) all else all.filter {
            it.currencyCode.contains(q, true) || it.getDisplayName(Locale.getDefault()).contains(q, true) || it.symbol.contains(q, true)
        }
    }
    // Open at the current currency; a search starts from its first match.
    val listState = rememberLazyListState(all.indexOfFirst { it.currencyCode == selected }.coerceAtLeast(0))
    LaunchedEffect(query) { if (query.isNotEmpty()) listState.scrollToItem(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Currency") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(state = listState, modifier = Modifier.padding(top = 8.dp).height(360.dp)) {
                    items(filtered, key = { it.currencyCode }) { c ->
                        ListItem(
                            modifier = Modifier.clickable { onPick(c.currencyCode) },
                            headlineContent = { Text(c.getDisplayName(Locale.getDefault())) },
                            supportingContent = { Text("${c.currencyCode} · ${c.symbol}") },
                            trailingContent = { RadioButton(selected = c.currencyCode == selected, onClick = null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
