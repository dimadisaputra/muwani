package com.muwani.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.data.Txn
import com.muwani.app.data.TxnWithCategory
import com.muwani.app.ui.theme.LocalMoneyColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DayGroup(val date: LocalDate, val items: List<TxnWithCategory>, val net: Long)

/** Groups by local calendar day, keeping the incoming order. Nets are from [accountId]'s side when given. */
fun List<TxnWithCategory>.byDay(accountId: Long? = null, zone: ZoneId = ZoneId.systemDefault()): List<DayGroup> =
    groupBy { Instant.ofEpochMilli(it.txn.timestamp).atZone(zone).toLocalDate() }
        .map { (d, items) -> DayGroup(d, items, items.sumOf { it.signedFor(accountId) }) }

/** Transactions under sticky day headers, with swipe to delete. */
fun LazyListScope.txnDays(
    days: List<DayGroup>,
    money: MoneyFormatter,
    onOpen: (Long) -> Unit,
    onDelete: (Txn) -> Unit,
    accountId: Long? = null,
) {
    days.forEach { day ->
        stickyHeader(key = "h-${day.date}") { DayHeader(day.date, day.net, money) }
        items(day.items, key = { it.txn.id }) { item ->
            SwipeToDelete(modifier = Modifier.animateItem(), onDelete = { onDelete(item.txn) }) {
                TxnRow(item, money, onClick = { onOpen(item.txn.id) }, accountId = accountId)
            }
        }
    }
}

/** Shows "Transaction deleted"; true when the user taps Undo. */
suspend fun SnackbarHostState.offerUndo(): Boolean {
    currentSnackbarData?.dismiss()
    return showSnackbar("Transaction deleted", actionLabel = "Undo", duration = SnackbarDuration.Short) ==
        SnackbarResult.ActionPerformed
}

private val OtherYearFormat = DateTimeFormatter.ofPattern("d MMM yyyy")

@Composable
private fun DayHeader(date: LocalDate, net: Long, money: MoneyFormatter) {
    val today = LocalDate.now()
    val label = when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.year != today.year -> date.format(OtherYearFormat)
        else -> date.format(DayHeaderFormat)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(money.formatSigned(net), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Look of a debt payment, which has no category of its own. */
private val PaymentAvatar = Category(name = "", type = TxType.TRANSFER, icon = "payments", color = 0xFF90A4AE)

@Composable
fun TxnRow(item: TxnWithCategory, money: MoneyFormatter, onClick: () -> Unit, accountId: Long? = null) {
    val transfer = item.txn.type == TxType.TRANSFER
    val title = when {
        transfer -> item.toAccount?.let { "Payment to ${it.name}" } ?: "Debt payment"
        else -> item.category?.name ?: "Uncategorized"
    }
    val source = item.account?.takeIf { transfer }?.let { "From ${it.name}" }
    val income = item.txn.type == TxType.INCOME
    // "2 × 12.50" for multi-unit rows: amount is the total, so divide back to the unit price.
    val unit = item.txn.quantity.takeIf { it > 1 }?.let { "$it × ${money.format(item.txn.amount / it)}" }
    val supporting = listOfNotNull(source, unit, item.txn.note.takeIf { it.isNotBlank() }).joinToString(" · ")
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { CategoryAvatar(if (transfer) PaymentAvatar else item.category) },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (supporting.isEmpty()) null else {
            { Text(supporting, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = {
            Text(
                if (transfer && accountId == null) money.format(item.txn.amount) else money.formatSigned(item.signedFor(accountId)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (income) LocalMoneyColors.current.income else MaterialTheme.colorScheme.onSurface,
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDelete(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(); true } else false
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val color by animateColorAsState(
                if (state.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                label = "swipe",
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(color)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) { content() }
}
