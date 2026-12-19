package app.lumen.reader.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lumen.reader.AppContainer
import app.lumen.reader.data.Book
import app.lumen.reader.data.Bookmark
import app.lumen.reader.data.Highlight
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import kotlin.math.abs

val HighlightColors = listOf(0xFFFFE066, 0xFF8BE28B, 0xFF7CC4FF, 0xFFFF8FB8, 0xFFFFB86B).map { it.toInt() }

sealed interface ReaderSheet {
    data object None : ReaderSheet
    data object Navigation : ReaderSheet
    data object Settings : ReaderSheet
}

/** A highlight being created (from a text selection) or edited (tapped in the text). */
data class HighlightEditor(val existing: Highlight?, val locator: Locator, val text: String)

data class TocEntry(val link: Link, val title: String, val depth: Int)

fun Locator.toJsonString(): String = toJSON().toString()
fun String.toLocator(): Locator? = runCatching { Locator.fromJSON(JSONObject(this)) }.getOrNull()

@OptIn(FlowPreview::class)
class ReaderViewModel(
    private val container: AppContainer,
    val book: Book,
    val publication: Publication,
) : ViewModel() {

    private val highlightDao = container.db.highlightDao()
    private val bookmarkDao = container.db.bookmarkDao()

    val isEpub = book.format == "epub"
    val settings: StateFlow<ReaderSettings> = container.readerPrefs.settings

    val highlights = highlightDao.observe(book.id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val bookmarks = bookmarkDao.observe(book.id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val locator = MutableStateFlow<Locator?>(null)
    val barsVisible = MutableStateFlow(false)
    val sheet = MutableStateFlow<ReaderSheet>(ReaderSheet.None)
    val highlightEditor = MutableStateFlow<HighlightEditor?>(null)

    val toc: List<TocEntry> = buildList {
        fun walk(links: List<Link>, depth: Int) {
            links.forEach { link ->
                add(TocEntry(link, link.title ?: "Untitled", depth))
                walk(link.children, depth + 1)
            }
        }
        walk(publication.tableOfContents, 0)
    }

    /** The bookmark at the current page, if any. */
    val currentBookmark: StateFlow<Bookmark?> = combine(locator, bookmarks) { loc, bms ->
        val p = loc?.locations?.totalProgression ?: return@combine null
        bms.firstOrNull { abs(it.progression - p) < 0.002 }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // Save reading position, debounced so page flips don't hammer the database.
        viewModelScope.launch {
            locator.filterNotNull().debounce(400).collect { loc ->
                container.db.bookDao().updateProgress(
                    id = book.id,
                    progression = loc.locations.totalProgression ?: 0.0,
                    locatorJson = loc.toJsonString(),
                )
            }
        }
    }

    fun updateSettings(s: ReaderSettings) = container.readerPrefs.update(s)

    fun toggleBars() { barsVisible.value = !barsVisible.value }

    fun toggleBookmark() {
        viewModelScope.launch {
            val existing = currentBookmark.value
            if (existing != null) {
                bookmarkDao.delete(existing)
            } else {
                val loc = locator.value ?: return@launch
                bookmarkDao.insert(
                    Bookmark(
                        bookId = book.id,
                        locatorJson = loc.toJsonString(),
                        chapter = loc.title,
                        progression = loc.locations.totalProgression ?: 0.0,
                    )
                )
            }
        }
    }

    fun deleteBookmark(b: Bookmark) = viewModelScope.launch { bookmarkDao.delete(b) }

    fun addHighlight(locator: Locator, color: Int, note: String?) = viewModelScope.launch {
        highlightDao.insert(
            Highlight(
                bookId = book.id,
                locatorJson = locator.toJsonString(),
                text = locator.text.highlight?.trim().orEmpty(),
                color = color,
                note = note?.takeIf { it.isNotBlank() },
                chapter = locator.title,
                progression = locator.locations.totalProgression ?: 0.0,
            )
        )
    }

    fun updateHighlight(h: Highlight) = viewModelScope.launch { highlightDao.update(h) }
    fun deleteHighlight(h: Highlight) = viewModelScope.launch { highlightDao.delete(h) }

    fun editHighlight(id: Long) {
        val h = highlights.value.firstOrNull { it.id == id } ?: return
        val loc = h.locatorJson.toLocator() ?: return
        highlightEditor.value = HighlightEditor(h, loc, h.text)
    }

    /** All highlights and notes as Markdown, for sharing to Notes, Obsidian, Docs, etc. */
    fun exportMarkdown(): String = buildString {
        appendLine("# ${book.title}")
        book.author?.let { appendLine("*$it*") }
        appendLine()
        var lastChapter: String? = null
        highlights.value.forEach { h ->
            if (h.chapter != null && h.chapter != lastChapter) {
                appendLine("## ${h.chapter}")
                appendLine()
                lastChapter = h.chapter
            }
            appendLine("> ${h.text.replace("\n", "\n> ")}")
            h.note?.let { appendLine(); appendLine(it) }
            appendLine()
        }
    }
}
