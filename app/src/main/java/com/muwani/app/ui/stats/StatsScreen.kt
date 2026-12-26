package com.muwani.app.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.ui.appViewModel
import com.muwani.app.ui.components.CategoryAvatar
import com.muwani.app.ui.components.MoneyFormatter
import com.muwani.app.ui.components.MonthSwitcher
import com.muwani.app.ui.components.UncategorizedColor
import com.muwani.app.ui.components.rememberMoneyFormatter
import java.time.YearMonth
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onOpenCategory: (Category?, YearMonth, TxType) -> Unit) {
    val vm = appViewModel { c, _ -> StatsViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val money = rememberMoneyFormatter(state.currency)

    Scaffold(topBar = { TopAppBar(title = { Text("Insights", fontWeight = FontWeight.SemiBold) }) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                MonthSwitcher(state.month, vm::setMonth, Modifier.padding(horizontal = 4.dp))
                SingleChoiceSegmentedButtonRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    TxType.categorized.forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = state.type == t,
                            onClick = { vm.setType(t) },
                            shape = SegmentedButtonDefaults.itemShape(i, TxType.categorized.size),
                        ) { Text(if (t == TxType.EXPENSE) "Expense" else "Income") }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Donut(state, money)
                Spacer(Modifier.height(24.dp))
            }
            if (state.slices.isEmpty()) {
                item {
                    Text(
                        "No ${if (state.type == TxType.EXPENSE) "expenses" else "income"} recorded this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
            items(state.slices, key = { it.category?.id ?: -1L }) { slice ->
                SliceRow(slice, money, onClick = { onOpenCategory(slice.category, state.month, state.type) })
            }
        }
    }
}

@Composable
private fun Donut(state: StatsState, money: MoneyFormatter) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(state.month, state.type, state.slices.size) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(700))
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(200.dp)) {
            val stroke = 28.dp.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            val gap = if (state.slices.size > 1) 2f else 0f
            var start = -90f
            state.slices.forEach { s ->
                val sweep = 360f * s.fraction * progress.value
                if (sweep > gap) {
                    drawArc(
                        color = s.category?.let { Color(it.color) } ?: UncategorizedColor,
                        startAngle = start + gap / 2,
                        sweepAngle = sweep - gap,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Butt),
                    )
                }
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (state.type == TxType.EXPENSE) "Spent" else "Earned",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                money.format(state.total),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
                modifier = Modifier.width(140.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SliceRow(slice: Slice, money: MoneyFormatter, onClick: () -> Unit) {
    val color = slice.category?.let { Color(it.color) } ?: UncategorizedColor
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryAvatar(slice.category)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    slice.category?.name ?: "Uncategorized",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(money.format(slice.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { slice.fraction },
                    color = color,
                    trackColor = color.copy(alpha = 0.15f),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "${(slice.fraction * 100).roundToInt()}% · ${slice.count}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
