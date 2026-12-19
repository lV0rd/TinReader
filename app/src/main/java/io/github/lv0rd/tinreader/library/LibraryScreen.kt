package io.github.lv0rd.tinreader.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Surface
import io.github.lv0rd.tinreader.data.ShelfWithCount
import kotlin.math.roundToInt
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
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
    var mainMenu by remember { mutableStateOf(false) }
    val viewMode by vm.viewMode.collectAsStateWithLifecycle()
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
                    title = { Text("${selection.size} selected", style = MaterialTheme.typography.titleMedium) },
                    actions = {
                        IconButton(onClick = vm::selectAll) { Icon(Icons.Default.SelectAll, "Select all") }
                        val allFinished = books.filter { it.id in selection }.all { it.finishedAt != null }
                        IconButton(onClick = vm::toggleSelectionFinished) {
                            Icon(
                                if (allFinished) Icons.Default.RemoveDone else Icons.Default.DoneAll,
                                if (allFinished) "Mark as not finished" else "Mark as finished",
                            )
                        }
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
                            Text("Arrange books", style = MaterialTheme.typography.titleMedium)
                            Text("Drag the ≡ handle on a cover", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                textStyle = MaterialTheme.typography.bodyLarge,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                currentShelf?.name ?: "Library",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            if (searching) vm.query.value = ""
                            searching = !searching
                        }) { Icon(if (searching) Icons.Default.Close else Icons.Default.Search, "Search") }
                        Box {
                            IconButton(onClick = { mainMenu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = mainMenu, onDismissRequest = { mainMenu = false }) {
                                MenuLabel("View")
                                ViewMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        leadingIcon = { Icon(mode.icon(), null) },
                                        trailingIcon = if (mode == viewMode) ({ Icon(Icons.Default.Check, null) }) else null,
                                        onClick = { vm.setViewMode(mode); mainMenu = false },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Sort: ${sort.label}") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, null) },
                                    onClick = { mainMenu = false; sortMenu = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Arrange books") },
                                    leadingIcon = { Icon(Icons.Default.DragHandle, null) },
                                    onClick = { vm.startArranging(); mainMenu = false; searching = false },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Library folders") },
                                    leadingIcon = { Icon(Icons.Default.Folder, null) },
                                    onClick = { mainMenu = false; foldersSheet = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Appearance") },
                                    leadingIcon = { Icon(Icons.Default.Palette, null) },
                                    onClick = { mainMenu = false; appearanceSheet = true },
                                )
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                MenuLabel("Sort by")
                                SortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        trailingIcon = if (mode == sort) ({ Icon(Icons.Default.Check, null) }) else null,
                                        onClick = { vm.setSort(mode); sortMenu = false },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!selecting && !arranging) {
                FloatingActionButton(onClick = { importShelfId = null; addSheet = true }) {
                    Icon(Icons.Default.Add, "Add books")
                }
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
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(16.dp, 4.dp))
            }
            when {
                books.isEmpty() && query.isNotBlank() -> EmptyState("No books match your search.")
                books.isEmpty() && currentShelfId != null ->
                    EmptyState("This shelf is empty.\nIn All, long-press books to select them, then tap the add-to-shelf icon.")
                books.isEmpty() -> EmptyState("Your library is empty.\nTap + to scan a folder or pick files.")
                else -> BookGrid(
                    books = books,
                    viewMode = viewMode,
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
private fun MenuLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private fun ViewMode.icon() = when (this) {
    ViewMode.GRID -> Icons.Default.GridView
    ViewMode.COMPACT -> Icons.Default.Apps
    ViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
}

@Composable
private fun ShelfChips(
    totalBooks: Int,
    shelves: List<ShelfWithCount>,
    currentShelfId: Long?,
    onSelect: (Long?) -> Unit,
    onNewShelf: () -> Unit,
    onManage: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { SmallChip("All  $totalBooks", selected = currentShelfId == null) { onSelect(null) } }
        items(shelves, key = { it.shelf.id }) { s ->
            SmallChip("${s.shelf.name}  ${s.bookCount}", selected = currentShelfId == s.shelf.id) { onSelect(s.shelf.id) }
        }
        item { SmallChip("+ Shelf", selected = false, outlined = true, onClick = onNewShelf) }
        if (shelves.isNotEmpty()) {
            item { SmallChip("Edit", selected = false, outlined = true, onClick = onManage) }
        }
    }
}

/** A compact pill, smaller than Material's default chip. */
@Composable
private fun SmallChip(label: String, selected: Boolean, outlined: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) colors.secondaryContainer else Color.Transparent,
        border = if (selected) null else BorderStroke(1.dp, if (outlined) colors.outlineVariant else colors.outline.copy(alpha = 0.5f)),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun BookGrid(
    books: List<Book>,
    viewMode: ViewMode,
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

    // Books you're reading get their own section on top, most recent first. Finished books lead the
    // rest of the library (latest finished first), then everything else in your chosen sort.
    // Arranging shows everything in one list.
    val reading = if (arranging) emptyList() else books.filter { it.lastOpenedAt != null && it.finishedAt == null }.sortedByDescending { it.lastOpenedAt }
    val rest = if (arranging) local else {
        books.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt } +
            books.filter { it.lastOpenedAt == null && it.finishedAt == null }
    }

    val click: (Book) -> Unit = { book ->
        when {
            arranging -> Unit
            selecting -> onToggle(book.id)
            else -> onOpen(book)
        }
    }
    val longClick: (Book) -> Unit = { book -> if (!arranging) onToggle(book.id) }

    val (columns, hGap, vGap) = when (viewMode) {
        ViewMode.GRID -> Triple(GridCells.Adaptive(96.dp), 10.dp, 14.dp)
        ViewMode.COMPACT -> Triple(GridCells.Adaptive(68.dp), 8.dp, 10.dp)
        ViewMode.LIST -> Triple(GridCells.Fixed(1), 0.dp, 2.dp)
    }

    LazyVerticalGrid(
        state = gridState,
        columns = columns,
        contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 96.dp),
        horizontalArrangement = Arrangement.spacedBy(hGap),
        verticalArrangement = Arrangement.spacedBy(vGap),
    ) {
        if (reading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "reading-section") {
                ReadingSection(reading, viewMode, selection, selecting, click, longClick)
            }
            if (rest.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "rest-header") {
                    SectionHeader("Library", rest.size)
                }
            }
        }
        items(rest, key = { it.id }) { book ->
            ReorderableItem(reorderState, key = book.id) { dragging ->
                val handle = Modifier.draggableHandle(onDragStopped = { onOrderChanged(local.map { it.id }) })
                if (viewMode == ViewMode.LIST) {
                    BookRow(book, book.id in selection, selecting, arranging, dragging, handle, { click(book) }, { longClick(book) })
                } else {
                    BookCard(book, viewMode == ViewMode.COMPACT, book.id in selection, selecting, arranging, dragging, handle, { click(book) }, { longClick(book) })
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text("  $count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Tinted block with the books you've opened, most recently read first. */
@Composable
private fun ReadingSection(
    books: List<Book>,
    viewMode: ViewMode,
    selection: Set<Long>,
    selecting: Boolean,
    onClick: (Book) -> Unit,
    onLongClick: (Book) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Continue reading", style = MaterialTheme.typography.titleSmall)
                Text("  ${books.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            if (viewMode == ViewMode.LIST) {
                Column(Modifier.padding(horizontal = 6.dp)) {
                    books.forEach { book ->
                        BookRow(book, book.id in selection, selecting, false, false, Modifier, { onClick(book) }, { onLongClick(book) })
                    }
                }
            } else {
                val width = if (viewMode == ViewMode.COMPACT) 68.dp else 92.dp
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(books, key = { it.id }) { book ->
                        Box(Modifier.width(width)) {
                            BookCard(book, viewMode == ViewMode.COMPACT, book.id in selection, selecting, false, false, Modifier, { onClick(book) }, { onLongClick(book) })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(
    book: Book,
    compact: Boolean,
    selected: Boolean,
    selecting: Boolean,
    arranging: Boolean,
    dragging: Boolean,
    handle: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(if (compact) 4.dp else 6.dp)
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
            Cover(book, compact)
            if (selecting) SelectionMark(selected, Modifier.align(Alignment.TopStart))
            if (book.finishedAt != null) FinishedBadge(Modifier.align(Alignment.TopEnd).padding(4.dp))
            if (arranging) DragHandleBadge(handle, Modifier.align(Alignment.Center))
            if (book.progression > 0) {
                LinearProgressIndicator(
                    progress = { book.progression.toFloat() },
                    trackColor = Color.Black.copy(alpha = 0.35f),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Text(
            book.title,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (!compact) {
            book.author?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookRow(
    book: Book,
    selected: Boolean,
    selecting: Boolean,
    arranging: Boolean,
    dragging: Boolean,
    handle: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            dragging -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> Color.Transparent
        },
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(44.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Cover(book, compact = true)
                if (selecting) SelectionMark(selected, Modifier.align(Alignment.Center), small = true)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(book.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                book.author?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    LinearProgressIndicator(progress = { book.progression.toFloat() }, modifier = Modifier.width(72.dp).height(3.dp))
                    Text(
                        if (book.finishedAt != null) "  Finished · ${book.format.uppercase()}"
                        else "  ${(book.progression * 100).roundToInt()}% · ${book.format.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (arranging) DragHandleBadge(handle, Modifier)
        }
    }
}

@Composable
private fun Cover(book: Book, compact: Boolean) {
    if (book.coverPath != null) {
        AsyncImage(
            model = File(book.coverPath),
            contentDescription = book.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                book.title,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(6.dp),
            )
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier, small: Boolean = false) {
    Icon(
        if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
        contentDescription = if (selected) "Selected" else "Not selected",
        tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
        modifier = modifier
            .padding(if (small) 0.dp else 4.dp)
            .size(if (small) 20.dp else 22.dp)
            .background(Color.Black.copy(alpha = 0.35f), CircleShape),
    )
}

@Composable
private fun FinishedBadge(modifier: Modifier) {
    Box(
        modifier.size(20.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Check, "Finished", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun DragHandleBadge(handle: Modifier, modifier: Modifier) {
    Box(
        modifier
            .then(handle)
            .size(40.dp)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.DragHandle, "Drag to move", tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun EmptyState(text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}
