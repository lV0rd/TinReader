package io.github.lv0rd.tinreader.library

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.data.BookShelf
import io.github.lv0rd.tinreader.data.LibraryFolder
import io.github.lv0rd.tinreader.data.ScanResult
import io.github.lv0rd.tinreader.data.Shelf
import io.github.lv0rd.tinreader.data.ShelfWithCount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StatusFilter(val label: String) { ALL("All"), READING("Reading"), FINISHED("Finished"), UNREAD("Not started") }

enum class ViewMode(val label: String) { GRID("Grid"), COMPACT("Compact grid"), LIST("List") }

enum class SortMode(val label: String) { RECENT("Recently read"), TITLE("Title"), AUTHOR("Author"), PROGRESS("Progress"), CUSTOM("My order") }

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(private val container: AppContainer, context: Context) : ViewModel() {

    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val bookDao = container.db.bookDao()
    private val shelfDao = container.db.shelfDao()

    val query = MutableStateFlow("")
    val sort = MutableStateFlow(
        runCatching { SortMode.valueOf(prefs.getString("sort", null)!!) }.getOrDefault(SortMode.RECENT)
    )

    val statusFilter = MutableStateFlow(StatusFilter.ALL)

    val viewMode = MutableStateFlow(
        runCatching { ViewMode.valueOf(prefs.getString("view", null)!!) }.getOrDefault(ViewMode.GRID)
    )

    fun setViewMode(mode: ViewMode) {
        viewMode.value = mode
        prefs.edit().putString("view", mode.name).apply()
    }

    /** Arrange mode: drag books into your own order. */
    val arranging = MutableStateFlow(false)
    val busy = MutableStateFlow<String?>(null)

    /** null = all books. */
    val currentShelfId = MutableStateFlow<Long?>(null)
    val selection = MutableStateFlow<Set<Long>>(emptySet())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val shelves: StateFlow<List<ShelfWithCount>> =
        shelfDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val folders: StateFlow<List<LibraryFolder>> =
        container.db.folderDao().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val totalBooks: StateFlow<Int> =
        bookDao.observeAll().map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val currentShelf: StateFlow<Shelf?> = combine(currentShelfId, shelves) { id, list ->
        list.firstOrNull { it.shelf.id == id }?.shelf
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val books: StateFlow<List<Book>> = combine(
        currentShelfId.flatMapLatest { id -> if (id == null) bookDao.observeAll() else bookDao.observeOnShelf(id) },
        query,
        sort,
    ) { all, q, s ->
        val filtered = if (q.isBlank()) all else all.filter {
            it.title.contains(q, ignoreCase = true) || (it.author?.contains(q, ignoreCase = true) == true)
        }
        when (s) {
            SortMode.RECENT -> filtered.sortedByDescending { it.lastOpenedAt ?: it.addedAt }
            SortMode.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortMode.AUTHOR -> filtered.sortedBy { it.author?.lowercase() ?: "\uFFFF" }
            SortMode.PROGRESS -> filtered.sortedByDescending { it.progression }
            // On a shelf the query already returns your order; for all books use each book's own order.
            SortMode.CUSTOM -> if (currentShelfId.value != null) filtered else filtered.sortedBy { it.sortOrder }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** For the selected books: shelfId -> how many of them are on that shelf. */
    val selectionMembership: StateFlow<Map<Long, Int>> = selection.flatMapLatest { ids ->
        if (ids.isEmpty()) flowOf(emptyList()) else shelfDao.observeMembership(ids.toList())
    }.map { list -> list.associate { it.shelfId to it.n } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        // Pick up books added to your folders since last time.
        rescanFolders(silent = true)
    }

    // ---- Importing ----

    /** Imports picked files; if you chose a shelf, they go on it. */
    fun import(uris: List<Uri>, shelfId: Long? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            uris.forEachIndexed { i, uri ->
                busy.value = "Importing ${i + 1} of ${uris.size}…"
                container.importer.import(uri)
                    .onSuccess { book -> ok++; shelfId?.let { addToShelf(it, listOf(book.id)) } }
                    .onFailure { _messages.send(it.message ?: "Import failed") }
            }
            busy.value = null
            if (ok > 0) _messages.send(if (ok == 1) "Added 1 book" else "Added $ok books")
        }
    }

    /** Scans a folder; if you chose a shelf, the books found go on it. */
    fun addFolder(treeUri: Uri, shelfId: Long? = null) {
        viewModelScope.launch {
            val result = runCatching { container.folderScanner.addFolder(treeUri) { busy.value = it } }
            busy.value = null
            result
                .onSuccess { r ->
                    if (shelfId != null && r.addedIds.isNotEmpty()) addToShelf(shelfId, r.addedIds)
                    report(r, newFolder = true)
                }
                .onFailure { _messages.send("Couldn't scan that folder: ${it.message}") }
        }
    }

    fun rescanFolders(silent: Boolean = false) {
        viewModelScope.launch {
            if (container.db.folderDao().getAll().isEmpty()) {
                if (!silent) _messages.send("No folders yet. Add one from \"Add books\".")
                return@launch
            }
            val result = runCatching {
                container.folderScanner.rescanAll { msg -> if (!silent || msg.startsWith("Adding")) busy.value = msg }
            }
            busy.value = null
            result.onSuccess { if (!silent || it.added > 0) report(it, newFolder = false) }
        }
    }

    fun removeFolder(folder: LibraryFolder) {
        viewModelScope.launch {
            container.folderScanner.removeFolder(folder)
            _messages.send("Removed folder \"${folder.name}\". Your files weren't touched.")
        }
    }

    private suspend fun report(r: ScanResult, newFolder: Boolean) {
        val msg = when {
            r.found == 0 && newFolder -> "No EPUB or PDF files found in that folder"
            r.added == 0 && r.failed == 0 -> "Library is up to date"
            r.failed == 0 -> "Added ${r.added} book${if (r.added == 1) "" else "s"}"
            else -> "Added ${r.added} book${if (r.added == 1) "" else "s"}, ${r.failed} couldn't be opened"
        }
        _messages.send(msg)
    }

    // ---- Selection ----

    fun toggleSelected(id: Long) {
        selection.value = selection.value.let { if (id in it) it - id else it + id }
    }

    fun selectAll() { selection.value = books.value.map { it.id }.toSet() }
    fun clearSelection() { selection.value = emptySet() }

    fun deleteSelected() {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch {
            bookDao.getAll(ids).forEach { container.importer.delete(it) }
            _messages.send(if (ids.size == 1) "Removed 1 book" else "Removed ${ids.size} books")
        }
    }

    // ---- Sorting and arranging ----

    fun setSort(mode: SortMode) {
        sort.value = mode
        prefs.edit().putString("sort", mode.name).apply()
        if (mode != SortMode.CUSTOM) arranging.value = false
    }

    fun startArranging() {
        setSort(SortMode.CUSTOM)
        query.value = ""
        clearSelection()
        arranging.value = true
    }

    /** Saves the order you dragged books into, for the shelf you're on (or all books). */
    fun saveBookOrder(ids: List<Long>) {
        val shelfId = currentShelfId.value
        viewModelScope.launch {
            container.db.withTransaction {
                ids.forEachIndexed { i, id ->
                    if (shelfId != null) shelfDao.setBookPosition(shelfId, id, i.toLong())
                    else bookDao.setSortOrder(id, i.toLong())
                }
            }
        }
    }

    fun saveShelfOrder(ids: List<Long>) {
        viewModelScope.launch {
            container.db.withTransaction { ids.forEachIndexed { i, id -> shelfDao.setPosition(id, i.toLong()) } }
        }
    }

    /** Marks the selected books finished, or not finished if they all already are. */
    fun toggleSelectionFinished() {
        val ids = selection.value.toList()
        if (ids.isEmpty()) return
        val allFinished = books.value.filter { it.id in selection.value }.all { it.finishedAt != null }
        clearSelection()
        viewModelScope.launch {
            bookDao.setFinished(ids, if (allFinished) null else System.currentTimeMillis())
            _messages.send(
                if (allFinished) "Marked as not finished"
                else if (ids.size == 1) "Marked as finished" else "Marked ${ids.size} books as finished"
            )
        }
    }

    // ---- Shelves ----

    fun openShelf(id: Long?) {
        currentShelfId.value = id
        clearSelection()
        arranging.value = false
    }

    fun createShelf(name: String, withSelection: Boolean) {
        val clean = name.trim().ifBlank { return }
        viewModelScope.launch {
            val id = shelfDao.insert(Shelf(name = clean))
            if (withSelection && selection.value.isNotEmpty()) addToShelf(id, selection.value.toList())
        }
    }

    fun renameShelf(id: Long, name: String) {
        val clean = name.trim().ifBlank { return }
        viewModelScope.launch { shelfDao.rename(id, clean) }
    }

    fun deleteShelf(id: Long) {
        if (currentShelfId.value == id) currentShelfId.value = null
        viewModelScope.launch { shelfDao.delete(id) }
    }

    /** Puts all selected books on the shelf, or takes them all off. */
    fun setSelectionOnShelf(shelfId: Long, onShelf: Boolean) {
        val ids = selection.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            if (onShelf) addToShelf(shelfId, ids) else shelfDao.removeBooks(shelfId, ids)
        }
    }

    fun removeSelectionFromCurrentShelf() {
        val shelfId = currentShelfId.value ?: return
        setSelectionOnShelf(shelfId, onShelf = false)
        clearSelection()
    }

    private suspend fun addToShelf(shelfId: Long, bookIds: List<Long>) =
        shelfDao.addBooks(bookIds.map { BookShelf(bookId = it, shelfId = shelfId) })

    // ---- Opening ----

    fun open(book: Book, onReady: (Long) -> Unit) {
        viewModelScope.launch {
            busy.value = "Opening…"
            val result = container.readerRepository.open(book.id)
            busy.value = null
            result
                .onSuccess { onReady(book.id) }
                .onFailure { _messages.send(it.message ?: "Couldn't open this book") }
        }
    }
}
