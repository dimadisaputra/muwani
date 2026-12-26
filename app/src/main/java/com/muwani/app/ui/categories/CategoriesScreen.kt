package com.muwani.app.ui.categories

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

class CategoriesViewModel(private val c: AppContainer) : ViewModel() {
    val categories = c.categories.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun save(cat: Category) = viewModelScope.launch { c.categories.upsert(cat) }
    fun delete(cat: Category) = viewModelScope.launch { c.categories.delete(cat) }
    fun moveUp(cat: Category) = move(cat, -1)
    fun moveDown(cat: Category) = move(cat, +1)

    /** Swaps [cat] with its neighbour inside its own type, then renumbers that type 0..n-1. */
    private fun move(cat: Category, delta: Int) {
        val list = categories.value.filter { it.type == cat.type }
        val i = list.indexOfFirst { it.id == cat.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        val next = list.toMutableList().apply { set(i, list[j]); set(j, list[i]) }
        viewModelScope.launch { c.categories.updateAll(next.mapIndexed { idx, it -> it.copy(position = idx) }) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val vm = appViewModel { c, _ -> CategoriesViewModel(c) }
    val all by vm.categories.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val type = if (tab == 0) TxType.EXPENSE else TxType.INCOME
    var editing by remember { mutableStateOf<Category?>(null) }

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
            val shown = all.filter { it.type == type }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                itemsIndexed(shown, key = { _, c -> c.id }) { index, cat ->
                    ListItem(
                        modifier = Modifier.clickable { editing = cat },
                        leadingContent = { CategoryAvatar(cat) },
                        headlineContent = { Text(cat.name) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { vm.moveUp(cat) }, enabled = index > 0) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, "Move up")
                                }
                                IconButton(onClick = { vm.moveDown(cat) }, enabled = index < shown.lastIndex) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, "Move down")
                                }
                            }
                        },
                    )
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
                    items(CategoryIcons.palette) { c ->
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .background(Color(c), CircleShape)
                                .clickable { color = c },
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
                                .background(
                                    if (selected) Color(color).copy(alpha = 0.2f) else Color.Transparent,
                                    CircleShape,
                                )
                                .then(if (selected) Modifier.border(2.dp, Color(color), CircleShape) else Modifier)
                                .clickable { icon = key },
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
            Column(horizontalAlignment = Alignment.End) {
                androidx.compose.foundation.layout.Row {
                    if (onDelete != null) {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        },
    )
}
