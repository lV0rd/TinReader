package io.github.lv0rd.tinreader.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import io.github.lv0rd.tinreader.data.LibraryFolder
import io.github.lv0rd.tinreader.data.ShelfWithCount
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBooksSheet(
    shelves: List<ShelfWithCount>,
    targetShelfId: Long?,
    onTargetChange: (Long?) -> Unit,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Add books", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (shelves.isNotEmpty()) {
                Text(
                    "Put the new books on",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = targetShelfId == null, onClick = { onTargetChange(null) }, label = { Text("No shelf") })
                    }
                    items(shelves, key = { it.shelf.id }) { s ->
                        FilterChip(
                            selected = targetShelfId == s.shelf.id,
                            onClick = { onTargetChange(s.shelf.id) },
                            label = { Text(s.shelf.name) },
                        )
                    }
                }
                Spacer(Modifier.heightIn(min = 8.dp))
            }
            SheetOption(
                icon = { Icon(Icons.Default.CreateNewFolder, null) },
                title = "Scan a folder",
                subtitle = "Finds every EPUB and PDF in it and its subfolders. Books stay where they are, and new ones show up automatically.",
                onClick = onPickFolder,
            )
            SheetOption(
                icon = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null) },
                title = "Pick files",
                subtitle = "Choose one or more files. TinReader keeps its own copy.",
                onClick = onPickFiles,
            )
        }
    }
}

@Composable
private fun SheetOption(icon: @Composable () -> Unit, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = icon,
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersSheet(
    folders: List<LibraryFolder>,
    onAdd: () -> Unit,
    onRescan: () -> Unit,
    onRemove: (LibraryFolder) -> Unit,
    onDismiss: () -> Unit,
) {
    var toRemove by remember { mutableStateOf<LibraryFolder?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Library folders", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (folders.isEmpty()) {
                Text(
                    "No folders yet. Add the folder where you keep your books and TinReader will find them all, including subfolders.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(folders, key = { it.id }) { f ->
                    ListItem(
                        leadingContent = { Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(f.name) },
                        trailingContent = {
                            IconButton(onClick = { toRemove = f }) { Icon(Icons.Default.Delete, "Remove folder") }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = onAdd, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add folder")
                }
                OutlinedButton(onClick = onRescan, enabled = folders.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Refresh, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Rescan")
                }
            }
        }
    }
    toRemove?.let { f ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove folder?") },
            text = { Text("Books from \"${f.name}\" will be removed from your library, with their highlights and notes. The files on your phone stay untouched.") },
            confirmButton = { TextButton(onClick = { onRemove(f); toRemove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}

/** Put the selected books on shelves. Checkbox is filled if all selected books are on that shelf, dashed if some are. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfPickerSheet(
    shelves: List<ShelfWithCount>,
    selectedCount: Int,
    membership: Map<Long, Int>,
    onToggle: (shelfId: Long, onShelf: Boolean) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                "Add $selectedCount book${if (selectedCount == 1) "" else "s"} to shelves",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(shelves, key = { it.shelf.id }) { s ->
                    val n = membership[s.shelf.id] ?: 0
                    val state = when {
                        n == 0 -> ToggleableState.Off
                        n >= selectedCount -> ToggleableState.On
                        else -> ToggleableState.Indeterminate
                    }
                    val toggle = { onToggle(s.shelf.id, state != ToggleableState.On) }
                    ListItem(
                        leadingContent = { TriStateCheckbox(state = state, onClick = toggle) },
                        headlineContent = { Text(s.shelf.name) },
                        supportingContent = { Text("${s.bookCount} book${if (s.bookCount == 1) "" else "s"}") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(onClick = toggle).padding(horizontal = 8.dp),
                    )
                }
            }
            TextButton(onClick = { creating = true }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("New shelf")
            }
        }
    }
    if (creating) {
        NameDialog(title = "New shelf", initial = "", confirm = "Create", onConfirm = { onCreate(it); creating = false }, onDismiss = { creating = false })
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Name") },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Reorder (drag the handle), rename and delete shelves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageShelvesSheet(
    shelves: List<ShelfWithCount>,
    onReorder: (List<Long>) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val local = remember(shelves) { shelves.toMutableStateList() }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        local.add(to.index, local.removeAt(from.index))
    }
    var renaming by remember { mutableStateOf<ShelfWithCount?>(null) }
    var deleting by remember { mutableStateOf<ShelfWithCount?>(null) }
    var creating by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Shelves", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (local.isEmpty()) {
                Text(
                    "No shelves yet. Create one, then select books in your library to put them on it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    "Drag ≡ to change the order.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 440.dp)) {
                items(local, key = { it.shelf.id }) { s ->
                    ReorderableItem(reorderState, key = s.shelf.id) { dragging ->
                        ListItem(
                            leadingContent = {
                                Icon(
                                    Icons.Default.DragHandle,
                                    contentDescription = "Drag to reorder",
                                    modifier = Modifier.draggableHandle(onDragStopped = { onReorder(local.map { it.shelf.id }) }),
                                )
                            },
                            headlineContent = { Text(s.shelf.name) },
                            supportingContent = { Text("${s.bookCount} book${if (s.bookCount == 1) "" else "s"}") },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { renaming = s }) { Icon(Icons.Default.Edit, "Rename") }
                                    IconButton(onClick = { deleting = s }) { Icon(Icons.Default.Delete, "Delete shelf") }
                                }
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
            TextButton(onClick = { creating = true }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("New shelf")
            }
        }
    }

    renaming?.let { s ->
        NameDialog("Rename shelf", s.shelf.name, "Save", onConfirm = { onRename(s.shelf.id, it); renaming = null }, onDismiss = { renaming = null })
    }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${s.shelf.name}\"?") },
            text = { Text("Only the shelf is deleted. Its books stay in your library.") },
            confirmButton = { TextButton(onClick = { onDelete(s.shelf.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    if (creating) {
        NameDialog("New shelf", "", "Create", onConfirm = { onCreate(it); creating = false }, onDismiss = { creating = false })
    }
}
