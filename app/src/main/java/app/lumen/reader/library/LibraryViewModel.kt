package app.lumen.reader.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lumen.reader.AppContainer
import app.lumen.reader.data.Book
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortMode(val label: String) { RECENT("Recently read"), TITLE("Title"), AUTHOR("Author"), PROGRESS("Progress") }

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    val query = MutableStateFlow("")
    val sort = MutableStateFlow(SortMode.RECENT)
    val busy = MutableStateFlow<String?>(null)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val books: StateFlow<List<Book>> = combine(container.db.bookDao().observeAll(), query, sort) { all, q, s ->
        val filtered = if (q.isBlank()) all else all.filter {
            it.title.contains(q, ignoreCase = true) || (it.author?.contains(q, ignoreCase = true) == true)
        }
        when (s) {
            SortMode.RECENT -> filtered
            SortMode.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortMode.AUTHOR -> filtered.sortedBy { it.author?.lowercase() ?: "\uFFFF" }
            SortMode.PROGRESS -> filtered.sortedByDescending { it.progression }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            uris.forEachIndexed { i, uri ->
                busy.value = "Importing ${i + 1} of ${uris.size}…"
                container.importer.import(uri)
                    .onSuccess { ok++ }
                    .onFailure { _messages.send(it.message ?: "Import failed") }
            }
            busy.value = null
            if (ok > 0) _messages.send(if (ok == 1) "Added 1 book" else "Added $ok books")
        }
    }

    fun delete(book: Book) {
        viewModelScope.launch {
            container.importer.delete(book)
            _messages.send("Removed \"${book.title}\"")
        }
    }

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
