package io.github.lv0rd.tinreader.library

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.Image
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
    updater: io.github.lv0rd.tinreader.update.Updater,
    themeSettings: AppThemeSettings,
    onThemeChange: (AppThemeSettings) -> Unit,
    onOpen: (Book) -> Unit,
    onNavigate: (Screen) -> Unit = {},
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

    val stacks by vm.stacks.collectAsStateWithLifecycle()
    val openSeries by vm.openSeries.collectAsStateWithLifecycle()
    var seriesPicker by remember { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }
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
    var aboutSheet by remember { mutableStateOf(false) }
    var updateDialog by remember { mutableStateOf(false) }
    val updatePrompt by updater.prompt.collectAsStateWithLifecycle()
    val updateState by updater.state.collectAsStateWithLifecycle()
    val updateReady = updateState is io.github.lv0rd.tinreader.update.UpdateState.Available ||
        updateState is io.github.lv0rd.tinreader.update.UpdateState.Downloading ||
        updateState is io.github.lv0rd.tinreader.update.UpdateState.ReadyToInstall

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BackHandler(enabled = selecting || arranging || query.isNotEmpty() || currentShelfId != null) {
        when {
            selecting -> vm.clearSelection()
            arranging -> vm.arranging.value = false
            query.isNotEmpty() -> vm.query.value = ""
            else -> vm.openShelf(null)
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it, importShelfId) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.addFolder(it, importShelfId) }
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val status by vm.statusFilter.collectAsStateWithLifecycle()
    BackHandler(drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !arranging && !selecting,
        drawerContent = {
            LibraryDrawer(
                totalBooks = totalBooks,
                shelves = shelves,
                currentShelfId = currentShelfId,
                onSelect = { vm.openShelf(it); scope.launch { drawerState.close() } },
                onNewShelf = { newShelf = true },
                onManage = { manageShelves = true; scope.launch { drawerState.close() } },
                onFolders = { foldersSheet = true; scope.launch { drawerState.close() } },
                onAppearance = { appearanceSheet = true; scope.launch { drawerState.close() } },
                updateReady = updateReady,
                onAbout = { aboutSheet = true; scope.launch { drawerState.close() } },
                onNavigate = { s -> onNavigate(s); scope.launch { drawerState.close() } },
            )
        },
    ) {
    Scaffold(
        topBar = {
            when {
                selecting -> TopAppBar(
                    navigationIcon = { IconButton(onClick = vm::clearSelection) { Icon(Icons.Default.Close, tr(R.string.cancel_selection)) } },
                    title = { Text("${selection.size}", style = MaterialTheme.typography.titleMedium) },
                    actions = {
                        IconButton(onClick = vm::selectAll) { Icon(Icons.Default.SelectAll, tr(R.string.select_all)) }
                        val allFinished = books.filter { it.id in selection }.all { it.finishedAt != null }
                        IconButton(onClick = vm::toggleSelectionFinished) {
                            Icon(
                                if (allFinished) Icons.Default.RemoveDone else Icons.Default.DoneAll,
                                if (allFinished) tr(R.string.mark_not_finished) else tr(R.string.mark_finished),
                            )
                        }
                        IconButton(onClick = { seriesPicker = true }) { Icon(Icons.Default.AutoAwesomeMotion, tr(R.string.put_in_series)) }
                        IconButton(onClick = { shelfPicker = true }) { Icon(Icons.Default.LibraryAdd, tr(R.string.add_to_shelves)) }
                        if (currentShelfId != null) {
                            IconButton(onClick = vm::removeSelectionFromCurrentShelf) {
                                Icon(Icons.Default.RemoveCircleOutline, tr(R.string.take_off_shelf))
                            }
                        }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, tr(R.string.remove_from_library)) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                )

                arranging -> TopAppBar(
                    title = {
                        Column {
                            Text(tr(R.string.arrange_books), style = MaterialTheme.typography.titleMedium)
                            Text(tr(R.string.arrange_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = { TextButton(onClick = { vm.arranging.value = false }) { Text(tr(R.string.done)) } },
                )

                else -> SearchBarRow(
                    query = query,
                    placeholder = currentShelf?.let { tr(R.string.search_in, it.name) } ?: tr(R.string.search_library),
                    onQuery = { vm.query.value = it },
                    onMenu = { scope.launch { drawerState.open() } },
                    menu = {
                        Box {
                            IconButton(onClick = { mainMenu = true }) { Icon(Icons.Default.MoreVert, tr(R.string.more)) }
                            DropdownMenu(expanded = mainMenu, onDismissRequest = { mainMenu = false }) {
                                MenuLabel(tr(R.string.view))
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
                                    text = { Text(tr(R.string.sort_label, sort.label)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, null) },
                                    onClick = { mainMenu = false; sortMenu = true },
                                )
                                DropdownMenuItem(
                                    text = { Text(tr(R.string.arrange_books)) },
                                    leadingIcon = { Icon(Icons.Default.DragHandle, null) },
                                    onClick = { vm.startArranging(); mainMenu = false },
                                )
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                MenuLabel(tr(R.string.sort_by))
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
                    Icon(Icons.Default.Add, tr(R.string.add_books))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            currentShelf?.let { shelf -> ShelfHeader(shelf.name, onClose = { vm.openShelf(null) }) }
            if (!arranging) StatusChips(status, onSelect = { vm.statusFilter.value = it })
            busy?.let {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(16.dp, 4.dp))
            }
            val shown = remember(books, status) {
                when (status) {
                    StatusFilter.ALL -> books
                    StatusFilter.READING -> books.filter { it.lastOpenedAt != null && it.finishedAt == null }.sortedByDescending { it.lastOpenedAt }
                    StatusFilter.FINISHED -> books.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt }
                    StatusFilter.UNREAD -> books.filter { it.lastOpenedAt == null && it.finishedAt == null }
                }
            }
            when {
                shown.isEmpty() && query.isNotBlank() -> EmptyState(tr(R.string.empty_search))
                shown.isEmpty() && status != StatusFilter.ALL -> EmptyState(
                    when (status) {
                        StatusFilter.READING -> tr(R.string.empty_reading)
                        StatusFilter.FINISHED -> tr(R.string.empty_finished)
                        else -> tr(R.string.empty_unread)
                    }
                )
                shown.isEmpty() && currentShelfId != null ->
                    EmptyState(tr(R.string.empty_shelf))
                shown.isEmpty() -> EmptyState(tr(R.string.empty_library))
                else -> BookGrid(
                    books = shown,
                    sections = status == StatusFilter.ALL && query.isBlank(),
                    viewMode = viewMode,
                    selection = selection,
                    arranging = arranging,
                    stacks = stacks,
                    onOpenSeries = { vm.openSeries.value = it },
                    onToggleAll = vm::toggleAll,
                    onOpen = onOpen,
                    onToggle = vm::toggleSelected,
                    onOrderChanged = vm::saveBookOrder,
                )
            }
        }
    }
    }

    if (aboutSheet) {
        io.github.lv0rd.tinreader.update.AboutSheet(updater, onShowUpdate = { updateDialog = true }, onDismiss = { aboutSheet = false })
    }
    if (updateDialog || updatePrompt) {
        io.github.lv0rd.tinreader.update.UpdateDialog(updater, onDismiss = { updateDialog = false; updater.prompt.value = false })
    }

    if (appearanceSheet) AppearanceSheet(themeSettings, onChange = onThemeChange, onDismiss = { appearanceSheet = false })

    if (addSheet) {
        AddBooksSheet(
            shelves = shelves,
            targetShelfId = importShelfId,
            onTargetChange = { importShelfId = it },
            onPickFiles = {
                addSheet = false
                // Any file: many phones label MOBI, FB2 or comic files with no type at all.
                filePicker.launch(arrayOf("*/*"))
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

    openSeries?.let { stacks[it] }?.let { stack ->
        SeriesSheet(
            stack = stack,
            onOpen = { vm.openSeries.value = null; onOpen(it) },
            onReorder = { vm.saveVolumeOrder(stack.series.id, it) },
            onTakeOut = { vm.takeOutOfSeries(it.id) },
            onRename = { vm.renameSeries(stack.series.id, it) },
            onUngroup = { vm.openSeries.value = null; vm.ungroupSeries(stack.series.id) },
            onDismiss = { vm.openSeries.value = null },
        )
    }
    if (seriesPicker && selecting) {
        SeriesPickerDialog(
            stacks = stacks.values.toList(),
            onPick = { id, name -> vm.selectionToSeries(id, name); seriesPicker = false },
            onDismiss = { seriesPicker = false },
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
        NameDialog(tr(R.string.new_shelf), "", tr(R.string.create), onConfirm = { vm.createShelf(it, withSelection = false); newShelf = false }, onDismiss = { newShelf = false })
    }

    if (confirmDelete) {
        val n = selection.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(trp(R.plurals.remove_books_title, n)) },
            text = {
                Text(
                    tr(R.string.remove_books_text)
                )
            },
            confirmButton = { TextButton(onClick = { vm.deleteSelected(); confirmDelete = false }) { Text(tr(R.string.remove)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr(R.string.cancel)) } },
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

/** Rounded search field across the top, with the shelves drawer on the left and the menu on the right. */
@Composable
private fun SearchBarRow(
    query: String,
    placeholder: String,
    onQuery: (String) -> Unit,
    onMenu: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(56.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, tr(R.string.shelves_and_settings)) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, tr(R.string.clear_search)) }
            } else {
                Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            menu()
        }
    }
}

/** Side drawer: your library, your shelves (in your order), folders and appearance. */
@Composable
private fun LibraryDrawer(
    totalBooks: Int,
    shelves: List<ShelfWithCount>,
    currentShelfId: Long?,
    onSelect: (Long?) -> Unit,
    onNewShelf: () -> Unit,
    onManage: () -> Unit,
    onFolders: () -> Unit,
    onAppearance: () -> Unit,
    updateReady: Boolean,
    onAbout: () -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    ModalDrawerSheet(Modifier.width(300.dp)) {
        LazyColumn(contentPadding = PaddingValues(12.dp)) {
            item {
                Row(Modifier.padding(16.dp, 12.dp, 16.dp, 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("TinReader", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            item {
                NavigationDrawerItem(
                    label = { Text(tr(R.string.library)) },
                    icon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, null) },
                    badge = { Text("$totalBooks") },
                    selected = currentShelfId == null,
                    onClick = { onSelect(null) },
                )
            }
            item {
                Row(Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.shelves), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (shelves.isNotEmpty()) TextButton(onClick = onManage) { Text(tr(R.string.edit)) }
                }
            }
            items(shelves, key = { it.shelf.id }) { s ->
                NavigationDrawerItem(
                    label = { Text(s.shelf.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Default.Bookmarks, null) },
                    badge = { Text("${s.bookCount}") },
                    selected = currentShelfId == s.shelf.id,
                    onClick = { onSelect(s.shelf.id) },
                )
            }
            item {
                NavigationDrawerItem(
                    label = { Text(tr(R.string.new_shelf)) },
                    icon = { Icon(Icons.Default.Add, null) },
                    selected = false,
                    onClick = onNewShelf,
                )
            }
            item { HorizontalDivider(Modifier.padding(vertical = 12.dp, horizontal = 16.dp)) }
            item {
                NavigationDrawerItem(label = { Text(tr(R.string.search_all_books)) }, icon = { Icon(Icons.AutoMirrored.Filled.ManageSearch, null) }, selected = false, onClick = { onNavigate(Screen.SEARCH) })
            }
            item {
                NavigationDrawerItem(label = { Text(tr(R.string.reading_stats)) }, icon = { Icon(Icons.Default.Insights, null) }, selected = false, onClick = { onNavigate(Screen.STATS) })
            }
            item {
                NavigationDrawerItem(label = { Text(tr(R.string.backup_sync)) }, icon = { Icon(Icons.Default.CloudSync, null) }, selected = false, onClick = { onNavigate(Screen.BACKUP) })
            }
            item {
                NavigationDrawerItem(label = { Text(tr(R.string.library_folders)) }, icon = { Icon(Icons.Default.Folder, null) }, selected = false, onClick = onFolders)
            }
            item {
                NavigationDrawerItem(label = { Text(tr(R.string.appearance)) }, icon = { Icon(Icons.Default.Palette, null) }, selected = false, onClick = onAppearance)
            }
            item {
                NavigationDrawerItem(
                    label = { Text(tr(R.string.about_updates)) },
                    icon = { Icon(Icons.Default.Info, null) },
                    badge = if (updateReady) ({ Text(tr(R.string.update), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }) else null,
                    selected = false,
                    onClick = onAbout,
                )
            }
            // Online catalogs: tucked away at the bottom, there when you want them.
            item {
                TextButton(onClick = { onNavigate(Screen.CATALOGS) }, modifier = Modifier.padding(start = 6.dp, top = 8.dp)) {
                    Icon(Icons.Default.Public, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(R.string.catalogs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ShelfHeader(name: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Bookmarks, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        TextButton(onClick = onClose) { Text(tr(R.string.all_books)) }
    }
}

@Composable
private fun StatusChips(selected: StatusFilter, onSelect: (StatusFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(StatusFilter.entries) { f ->
            val on = f == selected
            Surface(
                onClick = { onSelect(f) },
                shape = RoundedCornerShape(10.dp),
                color = if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    f.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BookGrid(
    books: List<Book>,
    sections: Boolean,
    viewMode: ViewMode,
    selection: Set<Long>,
    arranging: Boolean,
    stacks: Map<Long, SeriesStack>,
    onOpenSeries: (Long) -> Unit,
    onToggleAll: (List<Long>) -> Unit,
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
    val withSections = sections && !arranging

    // Your latest book gets the big card; other books you're reading sit in the tinted row under it.
    // Finished books lead the rest of the library (latest first), then everything else in your sort.
    val reading = if (withSections) books.filter { it.lastOpenedAt != null && it.finishedAt == null }.sortedByDescending { it.lastOpenedAt } else emptyList()
    val hero = reading.firstOrNull()
    val alsoReading = reading.drop(1)
    val rest = when {
        arranging -> local
        withSections -> books.filter { it.finishedAt != null }.sortedByDescending { it.finishedAt } +
            books.filter { it.lastOpenedAt == null && it.finishedAt == null }
        else -> books
    }

    // Volumes of a series share one card, at the place of the first of them in your order.
    val grouped: Map<Long, List<Book>> = if (withSections) books.filter { it.seriesId != null && it.seriesId in stacks }.groupBy { it.seriesId!! } else emptyMap()
    val entries: List<Any> = if (grouped.isEmpty()) rest else buildList {
        val seen = HashSet<Long>()
        for (b in rest) {
            val s = b.seriesId?.let { stacks[it] }
            if (s == null) add(b) else if (seen.add(s.series.id)) add(s)
        }
        // A series whose books are all being read right now still gets its card.
        addAll(0, grouped.keys.filter { it !in seen }.map { stacks.getValue(it) })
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
        ViewMode.GRID -> Triple(GridCells.Adaptive(100.dp), 12.dp, 16.dp)
        ViewMode.COMPACT -> Triple(GridCells.Adaptive(70.dp), 8.dp, 12.dp)
        ViewMode.LIST -> Triple(GridCells.Fixed(1), 0.dp, 2.dp)
    }

    LazyVerticalGrid(
        state = gridState,
        columns = columns,
        contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 100.dp),
        horizontalArrangement = Arrangement.spacedBy(hGap),
        verticalArrangement = Arrangement.spacedBy(vGap),
    ) {
        hero?.let { book ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "hero") {
                HeroCard(book, book.seriesId?.let { stacks[it] }, book.id in selection, { click(book) }, { longClick(book) })
            }
        }
        if (alsoReading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "reading-section") {
                ReadingRow(alsoReading, viewMode, selection, selecting, click, longClick)
            }
        }
        if (hero != null && entries.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "rest-header") {
                SectionHeader(tr(R.string.library), entries.size)
            }
        }
        items(entries, key = { if (it is SeriesStack) "s${it.series.id}" else (it as Book).id }) { entry ->
            if (entry is SeriesStack) {
                val ids = grouped[entry.series.id].orEmpty().sortedBy { it.seriesPosition }.map { it.id }
                SeriesCard(
                    entry, viewMode, selected = ids.isNotEmpty() && selection.containsAll(ids), selecting = selecting,
                    onClick = { if (selecting) onToggleAll(ids) else onOpenSeries(entry.series.id) },
                    onLongClick = { onToggleAll(ids) },
                )
                return@items
            }
            val book = entry as Book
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
    Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text("  $count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Big "Continue reading" card for the book you read last. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroCard(book: Book, stack: SeriesStack?, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer.copy(alpha = 0.7f))))
            .then(if (selected) Modifier.border(3.dp, c.primary, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(88.dp)
                    .aspectRatio(2f / 3f)
                    .shadow(6.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceVariant),
            ) { Cover(book, compact = false) }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(tr(R.string.continue_reading), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.primary, letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp))
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                book.author?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                stack?.let {
                    Text(
                        it.series.name + " · " + tr(R.string.book_n_of, it.number(book), it.volumes.size),
                        style = MaterialTheme.typography.labelMedium, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Badge(book.format.uppercase())
                    Text(
                        "  ·  " + tr(if (book.sourceUri != null) R.string.from_folder else R.string.imported),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(tr(R.string.percent_read, (book.progression * 100).roundToInt()), style = MaterialTheme.typography.labelMedium, color = c.onPrimaryContainer)
                LinearProgressIndicator(
                    progress = { book.progression.toFloat() },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(5.dp),
                )
            }
        }
    }
}

/** Tinted row with the other books you're reading, most recent first. */
@Composable
private fun ReadingRow(
    books: List<Book>,
    viewMode: ViewMode,
    selection: Set<Long>,
    selecting: Boolean,
    onClick: (Book) -> Unit,
    onLongClick: (Book) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.also_reading), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
                val width = if (viewMode == ViewMode.COMPACT) 70.dp else 92.dp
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

@Composable
private fun Badge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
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
    val shape = RoundedCornerShape(if (compact) 8.dp else 12.dp)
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
            if (book.finishedAt != null) FinishedBadge(Modifier.align(Alignment.TopEnd).padding(5.dp))
            if (!compact) {
                if (book.finishedAt == null && book.progression > 0) {
                    Badge("${(book.progression * 100).roundToInt()}%", Modifier.align(Alignment.BottomStart).padding(5.dp))
                }
                if (book.format != "epub") Badge(book.format.uppercase(), Modifier.align(Alignment.BottomEnd).padding(5.dp))
            } else if (book.finishedAt == null && book.progression > 0) {
                LinearProgressIndicator(
                    progress = { book.progression.toFloat() },
                    trackColor = Color.Black.copy(alpha = 0.35f),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
            if (arranging) DragHandleBadge(handle, Modifier.align(Alignment.Center))
        }
        Text(
            book.title,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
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
                        if (book.finishedAt != null) "  " + tr(R.string.finished) + " · ${book.format.uppercase()}"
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
internal fun Cover(book: Book, compact: Boolean) {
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
internal fun SelectionMark(selected: Boolean, modifier: Modifier, small: Boolean = false) {
    Icon(
        if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
        contentDescription = if (selected) tr(R.string.selected) else tr(R.string.not_selected),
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
        Icon(Icons.Default.Check, tr(R.string.finished), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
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
        Icon(Icons.Default.DragHandle, tr(R.string.drag_to_move), tint = MaterialTheme.colorScheme.onPrimaryContainer)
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
