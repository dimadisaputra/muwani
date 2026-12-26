package com.muwani.app.ui.categories

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.AppContainer
import com.muwani.app.data.Category
import com.muwani.app.data.TxType
import com.muwani.app.ui.appViewModel
import com.muwani.app.ui.components.CategoryAvatar
import com.muwani.app.ui.components.CategoryIcons
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

class CategoriesViewModel(private val c: AppContainer) : ViewModel() {
    val categories = c.categories.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** New categories go to the end of their type. */
    fun save(cat: Category) = viewModelScope.launch {
        val position = if (cat.id != 0L) cat.position
        else c.categories.all().filter { it.type == cat.type }.maxOfOrNull { it.position + 1 } ?: 0
        c.categories.upsert(cat.copy(position = position))
    }

    fun delete(cat: Category) = viewModelScope.launch { c.categories.delete(cat) }

    /** Persists [ordered], all the categories of one type, as positions 0..n-1. */
    fun reorder(ordered: List<Category>) = viewModelScope.launch {
        c.categories.updateAll(ordered.mapIndexed { i, cat -> cat.copy(position = i) })
    }
}

private fun <T> List<T>.moved(from: Int, to: Int) = toMutableList().apply { add(to, removeAt(from)) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val vm = appViewModel { c, _ -> CategoriesViewModel(c) }
    val all by vm.categories.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val type = if (tab == 0) TxType.EXPENSE else TxType.INCOME
    var editing by remember { mutableStateOf<Category?>(null) }

    // Order while dragging; kept after the drop until the database emits, so the row doesn't jump back.
    var dragOrder by remember(type) { mutableStateOf<List<Category>?>(null) }
    val shown = dragOrder ?: all.filter { it.type == type }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        dragOrder = (dragOrder ?: all.filter { it.type == type }).moved(from.index, to.index)
    }
    LaunchedEffect(all) { if (!reorderState.isAnyItemDragging) dragOrder = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editing = Category(name = "", type = type, icon = "more", color = CategoryIcons.palette.random())
            }) { Icon(Icons.Rounded.Add, "Add category") }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Expense") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Income") })
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 88.dp)) {
                itemsIndexed(shown, key = { _, c -> c.id }) { index, cat ->
                    ReorderableItem(reorderState, key = cat.id) { dragging ->
                        val elevation by animateDpAsState(if (dragging) 6.dp else 0.dp, label = "drag")
                        ListItem(
                            modifier = Modifier
                                .clickable { editing = cat }
                                .semantics {
                                    customActions = buildList {
                                        if (index > 0) add(
                                            CustomAccessibilityAction("Move up") { vm.reorder(shown.moved(index, index - 1)); true },
                                        )
                                        if (index < shown.lastIndex) add(
                                            CustomAccessibilityAction("Move down") { vm.reorder(shown.moved(index, index + 1)); true },
                                        )
                                    }
                                },
                            leadingContent = { CategoryAvatar(cat) },
                            headlineContent = { Text(cat.name) },
                            trailingContent = {
                                // Screen readers reorder through the row's custom actions instead.
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .draggableHandle(onDragStopped = { dragOrder?.let { vm.reorder(it) } }),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.DragHandle, contentDescription = null) }
                            },
                            tonalElevation = elevation,
                            shadowElevation = elevation,
                        )
                    }
                }
            }
        }
    }

    editing?.let { cat ->
        CategoryDialog(
            initial = cat,
            onDismiss = { editing = null },
            onSave = { vm.save(it); editing = null },
            onDelete = if (cat.id != 0L) ({ vm.delete(cat); editing = null }) else null,
        )
    }
}

@Composable
private fun CategoryDialog(
    initial: Category,
    onDismiss: () -> Unit,
    onSave: (Category) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var icon by rememberSaveable { mutableStateOf(initial.icon) }
    var color by rememberSaveable { mutableStateOf(initial.color) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${initial.name}\"?") },
            text = { Text("Transactions in this category will become uncategorized. They won't be deleted.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New category" else "Edit category") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CategoryAvatar(initial.copy(icon = icon, color = color), size = 56.dp)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Text("Color", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    userScrollEnabled = false,
                    modifier = Modifier.height(72.dp),
                ) {
                    itemsIndexed(CategoryIcons.palette) { i, c ->
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(Color(c))
                                .selectable(selected = c == color, role = Role.RadioButton) { color = c }
                                .semantics { contentDescription = "Color ${i + 1} of ${CategoryIcons.palette.size}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c == color) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(44.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.height(180.dp),
                ) {
                    items(CategoryIcons.all.keys.toList()) { key ->
                        val selected = key == icon
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    if (selected) Color(color).copy(alpha = 0.2f) else Color.Transparent,
                                    CircleShape,
                                )
                                .then(if (selected) Modifier.border(2.dp, Color(color), CircleShape) else Modifier)
                                .selectable(selected = selected, role = Role.RadioButton) { icon = key },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                CategoryIcons.get(key),
                                contentDescription = key,
                                tint = if (selected) Color(color) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(initial.copy(name = name.trim(), icon = icon, color = color)) },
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
