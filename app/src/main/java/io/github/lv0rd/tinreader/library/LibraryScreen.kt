package io.github.lv0rd.tinreader.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.ui.AppThemeSettings
import coil.compose.AsyncImage
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    vm: LibraryViewModel,
    themeSettings: AppThemeSettings,
    onThemeChange: (AppThemeSettings) -> Unit,
    onOpen: (Book) -> Unit,
) {
    val books by vm.books.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val shelves by vm.shelves.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val totalBooks by vm.totalBooks.collectAsStateWithLifecycle()
    val currentShelfId by vm.currentShelfId.collectAsStateWithLifecycle()
    val currentShelf by vm.currentShelf.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val membership by vm.selectionMembership.collectAsStateWithLifecycle()
    val arranging by vm.arranging.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    var searching by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var appearanceSheet by remember { mutableStateOf(false) }
    var addSheet by remember { mutableStateOf(false) }
    var foldersSheet by remember { mutableStateOf(false) }
    var shelfPicker by remember { mutableStateOf(false) }
    var manageShelves by remember { mutableStateOf(false) }
    var newShelf by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    /** The shelf you chose for books you're adding (null = none). */
    var importShelfId by remember { mutableStateOf<Long?>(null) }
    val selecting = selection.isNotEmpty()

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BackHandler(enabled = selecting || arranging || searching || currentShelfId != null) {
        when {
            selecting -> vm.clearSelection()
            arranging -> vm.arranging.value = false
            searching -> { searching = false; vm.query.value = "" }
            else -> vm.openShelf(null)
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it, importShelfId) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.addFolder(it, importShelfId) }
    }

    Scaffold(
        topBar = {
            when {
                selecting -> TopAppBar(
                    navigationIcon = { IconButton(onClick = vm::clearSelection) { Icon(Icons.Default.Close, "Cancel selection") } },
                    title = { Text("${selection.size} selected") },
                    actions = {
                        IconButton(onClick = vm::selectAll) { Icon(Icons.Default.SelectAll, "Select all") }
                        IconButton(onClick = { shelfPicker = true }) { Icon(Icons.Default.LibraryAdd, "Add to shelves") }
                        if (currentShelfId != null) {
                            IconButton(onClick = vm::removeSelectionFromCurrentShelf) {
                                Icon(Icons.Default.RemoveCircleOutline, "Take off this shelf")
                            }
                        }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Remove from library") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                )

                arranging -> TopAppBar(
                    title = {
                        Column {
                            Text("Arrange books")
                            Text(
                                "Drag the ≡ handle on a cover",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = { TextButton(onClick = { vm.arranging.value = false }) { Text("Done") } },
                )

                else -> TopAppBar(
                    title = {
                        if (searching) {
                            TextField(
                                value = query,
                                onValueChange = { vm.query.value = it },
                                placeholder = { Text("Search title or author") },
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(currentShelf?.name ?: "Library", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            if (searching) vm.query.value = ""
                            searching = !searching
                        }) { Icon(if (searching) Icons.Default.Close else Icons.Default.Search, "Search") }
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                SortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label, fontWeight = if (mode == sort) FontWeight.Bold else FontWeight.Normal) },
                                        trailingIcon = if (mode == sort) ({ Icon(Icons.Default.Check, null) }) else null,
                                        onClick = { vm.setSort(mode); sortMenu = false },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Arrange books…") },
                                    leadingIcon = { Icon(Icons.Default.DragHandle, null) },
                                    onClick = { vm.startArranging(); sortMenu = false; searching = false },
                                )
                            }
                        }
                        IconButton(onClick = { foldersSheet = true }) { Icon(Icons.Default.Folder, "Library folders") }
                        IconButton(onClick = { appearanceSheet = true }) { Icon(Icons.Default.Palette, "Appearance") }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!selecting && !arranging) {
                ExtendedFloatingActionButton(
                    onClick = { importShelfId = null; addSheet = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add books") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ShelfChips(
                totalBooks = totalBooks,
                shelves = shelves,
                currentShelfId = currentShelfId,
                onSelect = vm::openShelf,
                onNewShelf = { newShelf = true },
                onManage = { manageShelves = true },
            )
            busy?.let {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(it, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(16.dp, 4.dp))
            }
            when {
                books.isEmpty() && query.isNotBlank() -> EmptyState("No books match your search.")
                books.isEmpty() && currentShelfId != null ->
                    EmptyState("This shelf is empty.\nIn All, long-press books to select them, then tap the add-to-shelf icon.")
                books.isEmpty() -> EmptyState("Your library is empty.\nTap \"Add books\" to scan a folder or pick files.")
                else -> BookGrid(
                    books = books,
                    selection = selection,
                    arranging = arranging,
                    onOpen = onOpen,
                    onToggle = vm::toggleSelected,
                    onOrderChanged = vm::saveBookOrder,
                )
            }
        }
    }

    if (appearanceSheet) AppearanceSheet(themeSettings, onChange = onThemeChange, onDismiss = { appearanceSheet = false })

    if (addSheet) {
        AddBooksSheet(
            shelves = shelves,
            targetShelfId = importShelfId,
            onTargetChange = { importShelfId = it },
            onPickFiles = {
                addSheet = false
                filePicker.launch(arrayOf("application/epub+zip", "application/pdf", "application/octet-stream"))
            },
            onPickFolder = { addSheet = false; folderPicker.launch(null) },
            onDismiss = { addSheet = false },
        )
    }

    if (foldersSheet) {
        FoldersSheet(
            folders = folders,
            onAdd = { foldersSheet = false; importShelfId = null; folderPicker.launch(null) },
            onRescan = { foldersSheet = false; vm.rescanFolders() },
            onRemove = vm::removeFolder,
            onDismiss = { foldersSheet = false },
        )
    }

    if (shelfPicker && selecting) {
        ShelfPickerSheet(
            shelves = shelves,
            selectedCount = selection.size,
            membership = membership,
            onToggle = vm::setSelectionOnShelf,
            onCreate = { vm.createShelf(it, withSelection = true) },
            onDismiss = { shelfPicker = false },
        )
    }

    if (manageShelves) {
        ManageShelvesSheet(
            shelves = shelves,
            onReorder = vm::saveShelfOrder,
            onRename = vm::renameShelf,
            onDelete = vm::deleteShelf,
            onCreate = { vm.createShelf(it, withSelection = false) },
            onDismiss = { manageShelves = false },
        )
    }

    if (newShelf) {
        NameDialog("New shelf", "", "Create", onConfirm = { vm.createShelf(it, withSelection = false); newShelf = false }, onDismiss = { newShelf = false })
    }

    if (confirmDelete) {
        val n = selection.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove $n book${if (n == 1) "" else "s"}?") },
            text = {
                Text(
                    "They'll be removed from your library with their highlights, notes and bookmarks. " +
                        "Books from your folders stay on your phone and won't be re-added by rescans."
                )
            },
            confirmButton = { TextButton(onClick = { vm.deleteSelected(); confirmDelete = false }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ShelfChips(
    totalBooks: Int,
    shelves: List<io.github.lv0rd.tinreader.data.ShelfWithCount>,
    currentShelfId: Long?,
    onSelect: (Long?) -> Unit,
    onNewShelf: () -> Unit,
    onManage: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(selected = currentShelfId == null, onClick = { onSelect(null) }, label = { Text("All · $totalBooks") })
        }
        items(shelves, key = { it.shelf.id }) { s ->
            FilterChip(
                selected = currentShelfId == s.shelf.id,
                onClick = { onSelect(s.shelf.id) },
                label = { Text("${s.shelf.name} · ${s.bookCount}") },
            )
        }
        item {
            AssistChip(onClick = onNewShelf, label = { Text("New shelf") }, leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) })
        }
        if (shelves.isNotEmpty()) {
            item {
                AssistChip(onClick = onManage, label = { Text("Edit") }, leadingIcon = { Icon(Icons.Default.Edit, null, Modifier.size(18.dp)) })
            }
        }
    }
}

@Composable
private fun BookGrid(
    books: List<Book>,
    selection: Set<Long>,
    arranging: Boolean,
    onOpen: (Book) -> Unit,
    onToggle: (Long) -> Unit,
    onOrderChanged: (List<Long>) -> Unit,
) {
    val gridState = rememberLazyGridState()
    // While arranging, drags move items in this local list; the order is saved when you let go.
    val local = remember(books) { books.toMutableStateList() }
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        local.add(to.index, local.removeAt(from.index))
    }
    val selecting = selection.isNotEmpty()

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(if (arranging) local else books, key = { it.id }) { book ->
            ReorderableItem(reorderState, key = book.id) { dragging ->
                BookCard(
                    book = book,
                    selected = book.id in selection,
                    selecting = selecting,
                    arranging = arranging,
                    dragging = dragging,
                    handle = Modifier.draggableHandle(onDragStopped = { onOrderChanged(local.map { it.id }) }),
                    onClick = {
                        when {
                            arranging -> Unit
                            selecting -> onToggle(book.id)
                            else -> onOpen(book)
                        }
                    },
                    onLongClick = { if (!arranging) onToggle(book.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(
    book: Book,
    selected: Boolean,
    selecting: Boolean,
    arranging: Boolean,
    dragging: Boolean,
    handle: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(if (dragging) Modifier.shadow(12.dp, shape) else Modifier)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        ) {
            if (book.coverPath != null) {
                AsyncImage(
                    model = File(book.coverPath),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(10.dp),
                )
            }
            Text(
                book.format.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            if (selecting) {
                Icon(
                    if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.35f), CircleShape),
                )
            }
            if (arranging) {
                Box(
                    handle
                        .align(Alignment.Center)
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.DragHandle, "Drag to move", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        if (book.progression > 0) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { book.progression.toFloat() },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        Text(
            book.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        book.author?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyState(text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.MenuBook, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}
