package com.muwani.app.ui.edit

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.ui.accounts.iconVector
import com.muwani.app.ui.appViewModel
import com.muwani.app.ui.components.AmountInput
import com.muwani.app.ui.components.BottomButton
import com.muwani.app.ui.components.CategoryAvatar
import com.muwani.app.ui.components.GroupingTransformation
import com.muwani.app.ui.components.rememberMoneyFormatter
import com.muwani.app.ui.theme.LocalMoneyColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(onClose: () -> Unit) {
    val vm = appViewModel { c, h -> EditViewModel(c, h) }
    val form by vm.form.collectAsStateWithLifecycle()
    val allCategories by vm.categories.collectAsStateWithLifecycle()
    val allAccounts by vm.accounts.collectAsStateWithLifecycle()
    // Debt is paid with money you have, not with another card.
    val accounts = if (form.isPayment) allAccounts.filter { !it.isLiability } else allAccounts
    val currency by vm.currency.collectAsStateWithLifecycle()
    val money = rememberMoneyFormatter(currency)
    val categories = allCategories.filter { it.type == form.type }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val grouping = remember { GroupingTransformation() }

    LaunchedEffect(form.loaded) {
        if (form.loaded && form.isNew && !form.isPayment) focus.requestFocus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                },
                title = {
                    if (form.isPayment) {
                        Text(
                            allAccounts.find { it.id == form.toAccountId }?.let { "Pay ${it.name}" } ?: "Debt payment",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        TypePicker(form.type, vm::setType, Modifier.padding(end = if (form.isNew) 16.dp else 0.dp))
                    }
                },
                actions = {
                    if (!form.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                        }
                    }
                },
            )
        },
        bottomBar = { BottomButton("Save", onClick = { vm.save(onClose) }, enabled = form.canSave) },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding)) {
            // Spare height goes around the amount, which keeps the category and details low, in thumb reach.
            // When there is none (keyboard open, many categories) the form just scrolls.
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(28.dp))
                Spacer(Modifier.weight(1f))
                val amountColor = if (form.type == TxType.INCOME) LocalMoneyColors.current.income else MaterialTheme.colorScheme.onSurface
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        money.symbol,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = form.amountRaw,
                        onValueChange = { vm.setAmount(AmountInput.sanitize(it, money.fractionDigits)) },
                        textStyle = MaterialTheme.typography.displayMedium.copy(
                            color = amountColor,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Start,
                        ),
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = grouping,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (money.fractionDigits > 0) KeyboardType.Decimal else KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .width(IntrinsicSize.Min)
                            .focusRequester(focus),
                        decorationBox = { inner ->
                            if (form.amountRaw.isEmpty()) {
                                Text(
                                    "0",
                                    style = MaterialTheme.typography.displayMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            inner()
                        },
                    )
                }
                if (form.qty > 1) {
                    Text(
                        "× ${form.qty} = " + money.format(form.total),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (form.overpaid) {
                    Text(
                        "You only owe ${money.format(form.maxAmount ?: 0)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(28.dp))
                Spacer(Modifier.weight(1f))

                if (!form.isPayment) {
                    CategoryGrid(categories, form.categoryId, onPick = {
                        vm.setCategory(it)
                        // Amount and category are done; drop the keyboard to show the details and Save.
                        focusManager.clearFocus()
                    })
                    Spacer(Modifier.height(12.dp))
                }
                if (form.loaded && form.isPayment && accounts.isEmpty()) {
                    Text(
                        "Add a cash or bank account in Settings to pay from.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    if (accounts.isNotEmpty()) {
                        BoxWithConstraints {
                            val rowWidth = maxWidth
                            var open by remember { mutableStateOf(false) }
                            val account = accounts.find { it.id == form.accountId }
                            PickerRow(
                                account?.kind?.iconVector ?: Icons.Rounded.Payments,
                                label = if (form.isPayment) "Pay from" else "Account",
                                value = account?.name ?: "Choose",
                                onClick = { open = true },
                            )
                            DropdownMenu(
                                expanded = open,
                                onDismissRequest = { open = false },
                                modifier = Modifier.width(rowWidth),
                                shape = MaterialTheme.shapes.large,
                                // The default is the card's own color, which makes the two blend together.
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                accounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text(acc.name) },
                                        leadingIcon = { Icon(acc.kind.iconVector, contentDescription = null) },
                                        trailingIcon = if (acc.id == form.accountId) {
                                            { Icon(Icons.Rounded.Check, contentDescription = "Selected") }
                                        } else {
                                            null
                                        },
                                        onClick = { vm.setAccount(acc.id); open = false },
                                    )
                                }
                            }
                        }
                    }
                    PickerRow(Icons.Rounded.CalendarToday, "Date", dateLabel(form.date, form.time), onClick = { showDate = true })
                    if (!form.isPayment) QuantityRow(form, vm::setQty)
                    NoteRow(
                        form.note,
                        vm::setNote,
                        onDone = { if (form.canSave) vm.save(onClose) else keyboard?.hide() },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showDate) {
        DateTimeDialog(
            form.date,
            form.time,
            onDismiss = { showDate = false },
            onConfirm = { date, time ->
                vm.setDate(date)
                time?.let(vm::setTime)
                showDate = false
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete transaction?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onClose) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypePicker(type: TxType, onPick: (TxType) -> Unit, modifier: Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        TxType.categorized.forEachIndexed { i, t ->
            SegmentedButton(
                selected = type == t,
                onClick = { onPick(t) },
                shape = SegmentedButtonDefaults.itemShape(i, TxType.categorized.size),
            ) { Text(if (t == TxType.EXPENSE) "Expense" else "Income", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

private const val GRID_COLUMNS = 4

/** Fixed columns, so each category keeps its place. */
@Composable
private fun CategoryGrid(categories: List<Category>, selectedId: Long?, onPick: (Long) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        categories.chunked(GRID_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { cat ->
                    val selected = cat.id == selectedId
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.large)
                            .selectable(selected, role = Role.RadioButton) { onPick(cat.id) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryAvatar(
                            cat,
                            Modifier.border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape),
                            size = 48.dp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            cat.name,
                            // Tight enough for "Entertainment" in a quarter of a narrow phone.
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                            fontWeight = if (selected) FontWeight.Bold else null,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One line of the details card: icon, then content. */
@Composable
private fun DetailRow(icon: ImageVector, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        content()
    }
}

@Composable
private fun PickerRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    DetailRow(icon, Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        )
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 12.dp),
        )
    }
}

@Composable
private fun QuantityRow(form: EditForm, onChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    DetailRow(Icons.Rounded.Tag) {
        Text(
            "Quantity",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onChange((form.qty - 1).toString()) }, enabled = form.qty > 1) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
        }
        BasicTextField(
            value = form.qtyRaw,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            ),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
            modifier = Modifier
                .width(44.dp)
                .semantics { contentDescription = "Quantity" },
        )
        IconButton(onClick = { onChange((form.qty + 1).toString()) }, enabled = form.qty < 9999) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
        }
    }
}

@Composable
private fun NoteRow(note: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    DetailRow(Icons.AutoMirrored.Rounded.Notes) {
        BasicTextField(
            value = note,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            decorationBox = { inner ->
                // Padding is inside the field so the whole row height takes the tap.
                Box(Modifier.padding(vertical = 12.dp)) {
                    if (note.isEmpty()) {
                        Text("Add a note", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun timeFormat(): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a")

/** "Today", or "Today, 9:30 AM" once a time is set. */
@Composable
private fun dateLabel(date: LocalDate, time: LocalTime?): String {
    val today = LocalDate.now()
    val day = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
    }
    return if (time == null) day else "$day, ${time.format(timeFormat())}"
}

/** Calendar with the time below it. Nothing applies until OK; [onConfirm] gets null for an untouched "Now". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeDialog(date: LocalDate, time: LocalTime?, onDismiss: () -> Unit, onConfirm: (LocalDate, LocalTime?) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    var picked by remember { mutableStateOf(time) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val day = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                onConfirm(day ?: date, picked)
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        // Scrolls on short screens instead of pushing the time off the dialog.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            DatePicker(state = state, title = null, headline = null, showModeToggle = false)
            HorizontalDivider()
            PickerRow(Icons.Rounded.Schedule, "Time", picked?.format(timeFormat()) ?: "Now", onClick = { showTime = true })
        }
    }
    if (showTime) {
        TimeDialog(picked, onDismiss = { showTime = false }, onConfirm = { picked = it })
    }
}

/** The stock Material 3 time picker: clock dial, with a toggle to type the time instead. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime?, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val start = remember { initial ?: LocalTime.now() }
    // Hour format defaults to the phone's 12/24-hour setting.
    val state = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute)
    var mode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { TimePickerDialogDefaults.Title(displayMode = mode) },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                displayMode = mode,
                onDisplayModeChange = {
                    mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)); onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        if (mode == TimePickerDisplayMode.Picker) TimePicker(state) else TimeInput(state)
    }
}
