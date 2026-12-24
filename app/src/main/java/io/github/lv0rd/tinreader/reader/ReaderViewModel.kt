package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.data.Bookmark
import io.github.lv0rd.tinreader.data.CharacterNote
import io.github.lv0rd.tinreader.data.Highlight
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.readium.navigator.media.common.MediaNavigator
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.navigator.media.tts.TtsNavigatorFactory
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import org.readium.navigator.media.tts.android.AndroidTtsPreferences
import org.readium.navigator.media.tts.android.AndroidTtsSettings
import org.readium.r2.shared.util.Language
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.publication.services.search.isSearchable
import org.readium.r2.shared.publication.services.search.search
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import kotlin.math.abs

val HighlightColors = listOf(0xFFFFE066, 0xFF8BE28B, 0xFF7CC4FF, 0xFFFF8FB8, 0xFFFFB86B).map { it.toInt() }

sealed interface ReaderSheet {
    data object None : ReaderSheet
    data object Navigation : ReaderSheet
    data object Settings : ReaderSheet
    data object Themes : ReaderSheet
    data object Search : ReaderSheet
    data object Toolbar : ReaderSheet
    data object Highlights : ReaderSheet
    data object ReadAloud : ReaderSheet
    data object Images : ReaderSheet
    data object Characters : ReaderSheet
}

/** A highlight being created (from a text selection) or edited (tapped in the text). */
data class HighlightEditor(val existing: Highlight?, val locator: Locator, val text: String)

/** A character note being written ([existing] = null: a new one). */
data class CharacterEditor(val existing: CharacterNote?, val name: String)

/** When read-aloud stops by itself. */
data class SleepTimer(val minutes: Int?, val endsAt: Long?) { val endOfChapter get() = minutes == null }

data class TocEntry(val link: Link, val title: String, val depth: Int)

/** Everything the progress bar and footer show. Page counts are Readium "positions" (about one screen of text each). */
data class ProgressInfo(
    val chapterTitle: String?,
    val pageInChapter: Int?,
    val pagesInChapter: Int?,
    val page: Int?,
    val totalPages: Int?,
    val bookFraction: Double,
    val minutesLeftChapter: Int?,
    val minutesLeftBook: Int?,
    /** Where each chapter starts, 0..1, for the marks on the slider. */
    val chapterStarts: List<Float>,
    val prevChapterTitle: String?,
    val nextChapterTitle: String?,
    val hasPrev: Boolean,
    val hasNext: Boolean,
) {
    val pagesLeftInChapter: Int? get() = if (pageInChapter != null && pagesInChapter != null) pagesInChapter - pageInChapter else null
}

fun formatMinutes(min: Int): String = when {
    min < 1 -> tr(R.string.less_than_minute)
    min < 60 -> tr(R.string.n_min, min)
    else -> tr(R.string.n_h_n_min, min / 60, min % 60)
}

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

    /** Pages (positions) of each file in the book, in reading order. Loaded once in the background. */
    private val positionsByResource = MutableStateFlow<List<List<Locator>>>(emptyList())

    /** -1..1 while you pull past the top (-) or bottom (+) of a chapter in scroll mode; 1 = release to continue. */
    val chapterPull = MutableStateFlow(0f)
    private val secondsPerPage = MutableStateFlow(container.readerPrefs.secondsPerPage)
    private var lastPage: Int? = null
    private var lastPageTime = 0L
    val barsVisible = MutableStateFlow(false)
    val sheet = MutableStateFlow<ReaderSheet>(ReaderSheet.None)
    val highlightEditor = MutableStateFlow<HighlightEditor?>(null)

    // ---- Reading themes ----
    private val prefs = container.readerPrefs
    val customThemes: StateFlow<List<ReaderColors>> = prefs.customThemes
    /** A theme picked for this book only (null = the theme for all books). */
    val bookThemeId = MutableStateFlow(prefs.bookTheme(book.id))
    /** The phone is in dark mode (set by the screen, which restarts when that changes). */
    val phoneDark = MutableStateFlow(false)
    private val minuteOfDay = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(java.time.LocalTime.now().let { it.hour * 60 + it.minute })
            kotlinx.coroutines.delay(20_000)
        }
    }
    val night: StateFlow<Boolean> = combine(settings, phoneDark, minuteOfDay) { s, dark, minute -> s.isNight(dark, minute) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settings.value.isNight(false))
    val colors: StateFlow<ReaderColors> = combine(settings, customThemes, bookThemeId, night) { s, _, bookTheme, isNight ->
        prefs.active(bookTheme, isNight, s)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, prefs.active(prefs.bookTheme(book.id), settings.value.isNight(false)))

    fun pickNightTheme(id: String) {
        bookThemeId.value = null
        prefs.setBookTheme(book.id, null)
        updateSettings(settings.value.copy(nightThemeId = id))
    }

    fun pickTheme(id: String, thisBookOnly: Boolean) {
        if (thisBookOnly) {
            bookThemeId.value = id
            prefs.setBookTheme(book.id, id)
        } else {
            bookThemeId.value = null
            prefs.setBookTheme(book.id, null)
            updateSettings(settings.value.copy(themeId = id))
        }
    }

    fun saveCustomTheme(theme: ReaderColors) = prefs.saveCustomTheme(theme)

    fun deleteCustomTheme(id: String) {
        prefs.deleteCustomTheme(id)
        if (bookThemeId.value == id) { bookThemeId.value = null; prefs.setBookTheme(book.id, null) }
        if (settings.value.themeId == id) updateSettings(settings.value.copy(themeId = "LIGHT"))
        if (settings.value.nightThemeId == id) updateSettings(settings.value.copy(nightThemeId = "DARK"))
    }

    // ---- Auto scroll ----
    val autoScroll = MutableStateFlow(false)
    val autoScrollPaused = MutableStateFlow(false)

    fun toggleAutoScroll() {
        autoScroll.value = !autoScroll.value
        autoScrollPaused.value = false
        if (autoScroll.value) { barsVisible.value = false; sheet.value = ReaderSheet.None }
    }

    // ---- Read aloud ----
    // Readium's TTS navigator reads the book sentence by sentence with Android's text-to-speech voices.
    // The sentence being read is highlighted, and the page follows along.

    val ttsActive = MutableStateFlow(false)
    val ttsPlaying = MutableStateFlow(false)
    /** The sentence being read, for highlighting. */
    val ttsUtterance = MutableStateFlow<Locator?>(null)
    /** Where the page should move to keep up with the voice. */
    val ttsFollow = MutableSharedFlow<Locator>(extraBufferCapacity = 1)
    val ttsVoices = MutableStateFlow<List<AndroidTtsEngine.Voice>>(emptyList())
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    val sleepTimer = MutableStateFlow<SleepTimer?>(null)
    private var sleepJob: Job? = null

    /** Stops reading aloud after [minutes], or at the end of the chapter if null. */
    fun setSleepTimer(minutes: Int?) {
        clearSleepTimer()
        val endsAt = minutes?.let { android.os.SystemClock.elapsedRealtime() + it * 60_000L }
        sleepTimer.value = SleepTimer(minutes, endsAt)
        sleepJob = viewModelScope.launch {
            if (endsAt != null) {
                while (android.os.SystemClock.elapsedRealtime() < endsAt) kotlinx.coroutines.delay(1_000)
            } else {
                val from = tocIndexOf(ttsUtterance.value ?: locator.value)
                ttsUtterance.filterNotNull().first { tocIndexOf(it) != from }
            }
            stopTts()
        }
    }

    fun clearSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        sleepTimer.value = null
    }

    private var tts: TtsNavigator<AndroidTtsSettings, AndroidTtsPreferences, AndroidTtsEngine.Error, AndroidTtsEngine.Voice>? = null
    private var ttsJobs = emptyList<Job>()
    private val ttsFactory by lazy { runCatching { TtsNavigatorFactory(container.app, publication) }.getOrNull() }

    private fun ttsPreferences(s: ReaderSettings): AndroidTtsPreferences {
        val voice = s.ttsVoice?.split('|', limit = 2)?.takeIf { it.size == 2 }
        return AndroidTtsPreferences(
            pitch = s.ttsPitch,
            speed = s.ttsSpeed,
            voices = voice?.let { mapOf(Language(it[0]) to AndroidTtsEngine.Voice.Id(it[1])) } ?: emptyMap(),
        )
    }

    /** Starts reading aloud from [from] (the first sentence on screen). */
    fun startTts(from: Locator?) {
        if (tts != null) { tts?.play(); return }
        viewModelScope.launch {
            val factory = ttsFactory
            if (factory == null) { messages.tryEmit(tr(R.string.tts_unavailable)); return@launch }
            val result = factory.createNavigator(
                object : TtsNavigator.Listener { override fun onStopRequested() { stopTts() } },
                from ?: locator.value,
                ttsPreferences(settings.value),
            )
            val nav = when (result) {
                is Try.Success -> result.value
                is Try.Failure -> { messages.tryEmit(tr(R.string.tts_failed)); return@launch }
            }
            tts = nav
            ttsActive.value = true
            // Keeps reading with the screen off, with controls on the lock screen.
            TtsPlayback.start(container.app, nav.asMedia3Player(), book.id) { stopTts() }
            ttsVoices.value = nav.voices.sortedWith(compareBy({ it.requiresNetwork }, { it.language.code }, { it.id.value }))
            ttsJobs = listOf(
                launch {
                    nav.location.collect { loc ->
                        ttsUtterance.value = loc.utteranceLocator
                        if (ttsPlaying.value) noteActivity(pageTurned = false)
                    }
                },
                launch {
                    nav.location.distinctUntilChanged { a, b -> a.utteranceLocator == b.utteranceLocator }.collect { loc ->
                        ttsFollow.tryEmit(loc.utteranceLocator)
                    }
                },
                launch {
                    nav.playback.collect { p ->
                        ttsPlaying.value = p.playWhenReady
                        if (p.state is MediaNavigator.State.Ended) stopTts()
                    }
                },
                launch {
                    // Speed, pitch and voice changes apply while reading.
                    settings.collect { s -> nav.submitPreferences(ttsPreferences(s)) }
                },
            )
            barsVisible.value = false
            nav.play()
        }
    }

    fun toggleTtsPlay() {
        val nav = tts ?: return
        if (ttsPlaying.value) nav.pause() else nav.play()
    }

    fun ttsSkip(dir: Int) {
        val nav = tts ?: return
        if (dir > 0) nav.skipToNextUtterance() else nav.skipToPreviousUtterance()
    }

    /** Jump the voice to a place you navigated to (contents, search, bookmarks). */
    fun ttsGo(locator: Locator) { tts?.go(locator) }

    fun stopTts() {
        sleepTimer.value = null
        TtsPlayback.stop()
        ttsJobs.forEach { it.cancel() }
        ttsJobs = emptyList()
        tts?.close()
        tts = null
        ttsActive.value = false
        ttsPlaying.value = false
        ttsUtterance.value = null
        // Last, because the timer itself may be what's stopping the voice.
        sleepJob?.cancel()
        sleepJob = null
        if (sheet.value == ReaderSheet.ReadAloud) sheet.value = ReaderSheet.None
    }

    override fun onCleared() {
        stopTts()
        flushStats()
        super.onCleared()
    }

    // ---- Reading stats ----
    // Time between page turns counts as reading (at most 3 minutes per page, so a break doesn't count).

    private var lastActivity = 0L
    private var pendingSeconds = 0.0
    private var pendingPages = 0

    fun noteActivity(pageTurned: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastActivity != 0L) pendingSeconds += (now - lastActivity).coerceIn(0L, 180_000L) / 1000.0
        lastActivity = now
        if (pageTurned) pendingPages++
    }

    /** The reader went to the background: stop the clock (read-aloud keeps counting on its own). */
    fun pauseStats() {
        if (!ttsPlaying.value) {
            noteActivity(pageTurned = false)
            lastActivity = 0L
        }
        flushStats()
    }

    fun resumeStats() { if (lastActivity == 0L) lastActivity = android.os.SystemClock.elapsedRealtime() }

    private fun flushStats() {
        val seconds = pendingSeconds.toLong()
        val pages = pendingPages
        if (seconds <= 0 && pages <= 0) return
        pendingSeconds -= seconds
        pendingPages = 0
        val day = java.time.LocalDate.now().toEpochDay()
        container.appScope.launch { container.db.statsDao().add(day, book.id, seconds, pages) }
    }

    // ---- Dictionary ----
    val lookup = MutableStateFlow<Lookup?>(null)
    private var lookupJob: Job? = null

    fun define(selection: String) {
        val word = Dictionary.clean(selection)
        if (word.isBlank()) return
        lookupJob?.cancel()
        lookup.value = Lookup.Loading(word)
        lookupJob = viewModelScope.launch {
            lookup.value = Dictionary.lookup(word, publication.metadata.languages.firstOrNull())
        }
    }

    // ---- Search in the book ----
    val searchable = publication.isSearchable
    val searchQuery = MutableStateFlow("")
    val searchResults = MutableStateFlow<List<Locator>>(emptyList())
    val searchBusy = MutableStateFlow(false)
    val searchHit = MutableStateFlow<Locator?>(null)
    private var searchJob: Job? = null

    fun search(query: String) {
        searchJob?.cancel()
        searchQuery.value = query
        searchResults.value = emptyList()
        searchHit.value = null
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            searchBusy.value = true
            try {
                val iterator = publication.search(query) ?: return@launch
                try {
                    val found = mutableListOf<Locator>()
                    while (found.size < 500) {
                        val page = iterator.next().getOrNull() ?: break
                        found += page.locators
                        searchResults.value = found.toList()
                    }
                } finally {
                    iterator.close()
                }
            } finally {
                searchBusy.value = false
            }
        }
    }

    val toc: List<TocEntry> = buildList {
        fun walk(links: List<Link>, depth: Int) {
            links.forEach { link ->
                add(TocEntry(link, link.title ?: tr(R.string.untitled), depth))
                walk(link.children, depth + 1)
            }
        }
        walk(publication.tableOfContents, 0)
    }

    private fun Link.key() = url().removeFragment().toString()
    private fun Locator.key() = href.removeFragment().toString()

    /** Chapter names from the table of contents, by file; falls back to the file's own title. */
    private val chapterTitles: Map<String, String> = buildMap {
        toc.forEach { e -> putIfAbsent(e.link.key(), e.title) }
    }

    /** On the last page of a comic or PDF. Their progress is that of the page's top, so short ones never get to 99%. */
    fun onLastPage(): Boolean {
        val total = positionsByResource.value.sumOf { it.size }
        return !isEpub && total > 1 && locator.value?.locations?.position == total
    }

    /** Reading-order position of the file a page address points to, or -1. */
    fun resourceIndexOfUrl(url: String?): Int {
        val path = url?.substringAfter("readium/publication/", "")?.substringBefore('#')?.substringBefore('?').orEmpty()
        if (path.isEmpty()) return -1
        return resourceIndexByPath.getOrPut(path) {
            val plain = android.net.Uri.decode(path)
            publication.readingOrder.indexOfFirst { android.net.Uri.decode(it.key()).trimStart('/') == plain }
        }
    }
    private val resourceIndexByPath = HashMap<String, Int>()

    private fun resourceIndex(loc: Locator?): Int {
        val key = loc?.key() ?: return -1
        return publication.readingOrder.indexOfFirst { it.key() == key }
    }

    /**
     * Chapter name for each file in reading order. Many books split a chapter over several files and
     * list only the first in the table of contents, so a file without its own entry takes the name of
     * the chapter it continues.
     */
    private val resourceTitles: List<String?>

    /** For each file in reading order, the index of the file its chapter starts in. */
    private val chapterStartOf: List<Int>

    init {
        var last: String? = null
        var lastStart = -1
        val titles = ArrayList<String?>()
        val starts = ArrayList<Int>()
        publication.readingOrder.forEachIndexed { i, link ->
            val own = chapterTitles[link.key()]?.takeIf { it.isNotBlank() }
            if (own != null || lastStart < 0) { last = own; lastStart = i }
            titles += own ?: last ?: link.title?.takeIf { it.isNotBlank() }
            starts += lastStart
        }
        resourceTitles = titles
        chapterStartOf = starts
    }

    private fun chapterStart(i: Int) = chapterStartOf.getOrElse(i) { i }

    /** Files of the chapter that file [i] belongs to. */
    private fun chapterFiles(i: Int): IntRange {
        if (i !in chapterStartOf.indices) return i..i
        val start = chapterStart(i)
        var end = i
        while (end + 1 < chapterStartOf.size && chapterStartOf[end + 1] == start) end++
        return start..end
    }

    private fun titleOfResource(i: Int): String? = resourceTitles.getOrNull(i)

    /** Index in [toc] of the chapter that contains [loc], or -1 (e.g. before the first chapter). */
    fun tocIndexOf(loc: Locator?): Int {
        val idx = resourceIndex(loc)
        if (idx < 0) return -1
        val key = publication.readingOrder.getOrNull(chapterStart(idx))?.key() ?: return -1
        return toc.indexOfFirst { it.link.key() == key }
    }

    /** Start of the next chapter (dir = 1) or end of the previous one (dir = -1). */
    fun adjacentChapter(dir: Int, atStart: Boolean = false): Locator? {
        val idx = resourceIndex(locator.value)
        val before = chapterStart(idx) - 1
        val target = if (dir > 0) chapterFiles(idx).last + 1 else if (atStart && before >= 0) chapterStart(before) else before
        val link = publication.readingOrder.getOrNull(target) ?: return null
        val start = publication.locatorFromLink(link) ?: return null
        return start.copyWithLocations(progression = if (dir < 0 && !atStart) 1.0 else 0.0)
    }

    val progress: StateFlow<ProgressInfo?> = combine(locator, positionsByResource, secondsPerPage) { loc, pbr, spp ->
        loc ?: return@combine null
        val idx = resourceIndex(loc)
        val page = loc.locations.position
        val total = pbr.sumOf { it.size }.takeIf { it > 0 }
        val files = chapterFiles(idx)
        val chapterPages = if (isEpub && idx >= 0) files.flatMap { pbr.getOrNull(it).orEmpty() } else null
        val first = chapterPages?.firstOrNull()?.locations?.position
        val pageInChapter = if (page != null && first != null) (page - first + 1).coerceIn(1, chapterPages.size) else null
        val pagesInChapter = chapterPages?.size?.takeIf { it > 0 }
        val starts = chapterStartOf.indices.filter { chapterStartOf[it] == it }
        fun minutes(pages: Int?) = pages?.let { ((it * spp) / 60.0).toInt() }
        ProgressInfo(
            chapterTitle = if (isEpub) titleOfResource(idx) ?: loc.title else loc.title,
            pageInChapter = pageInChapter,
            pagesInChapter = pagesInChapter,
            page = page,
            totalPages = total,
            bookFraction = loc.locations.totalProgression ?: 0.0,
            minutesLeftChapter = minutes(if (pageInChapter != null && pagesInChapter != null) pagesInChapter - pageInChapter + 1 else null),
            minutesLeftBook = minutes(if (page != null && total != null) total - page + 1 else null),
            chapterStarts = if (isEpub && starts.size in 2..120) {
                starts.drop(1).mapNotNull { pbr.getOrNull(it)?.firstOrNull()?.locations?.totalProgression?.toFloat() }
            } else emptyList(),
            prevChapterTitle = if (isEpub) titleOfResource(chapterStart(idx) - 1) else null,
            nextChapterTitle = if (isEpub) titleOfResource(files.last + 1) else null,
            hasPrev = isEpub && idx >= 0 && chapterStart(idx) > 0,
            hasNext = isEpub && idx >= 0 && files.last < publication.readingOrder.size - 1,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Called on every page change: updates the position and learns how fast you read. */
    fun onLocator(loc: Locator) {
        locator.value = loc
        val page = loc.locations.position ?: return
        val now = System.currentTimeMillis()
        val prev = lastPage
        if (prev != null && page > prev && page - prev <= 3) {
            // Only count normal page turns: ignore jumps, skimming (<4 s) and breaks (>10 min).
            val perPage = (now - lastPageTime) / 1000.0 / (page - prev)
            if (perPage in 4.0..600.0) {
                val updated = secondsPerPage.value * 0.85 + perPage * 0.15
                secondsPerPage.value = updated
                container.readerPrefs.secondsPerPage = updated
            }
        }
        val turned = prev != null && page > prev && page - prev <= 3
        // Once you're reading on from the new place, the way back is no longer needed.
        if (turned && jumpOrigin.value != null && ++turnsSinceJump >= 3) jumpOrigin.value = null
        noteActivity(pageTurned = prev != null && page > prev && page - prev <= 3)
        lastPage = page
        lastPageTime = now
    }

    // ---- Back to where you were ----

    /** Where you were before jumping around the book; null = no jump to undo. */
    val jumpOrigin = MutableStateFlow<Locator?>(null)
    private var turnsSinceJump = 0

    fun rememberPlace() {
        turnsSinceJump = 0
        if (jumpOrigin.value == null) jumpOrigin.value = locator.value
    }

    // ---- Pictures ----
    val images by lazy { BookImages(publication) }
    /** The picture shown full screen (its place in [BookImages.links]); null = none. */
    val openImage = MutableStateFlow<Int?>(null)

    // ---- Characters ----
    private val characterDao = container.db.characterDao()
    val characters = characterDao.observe(book.id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val characterEditor = MutableStateFlow<CharacterEditor?>(null)
    /** The note shown when you select a name you've written about. */
    val characterPeek = MutableStateFlow<CharacterNote?>(null)
    /** The selected name is low on the page, so its note goes to the top. */
    val peekAtTop = MutableStateFlow(false)

    private fun cleanName(s: String) = s.trim().trim { !it.isLetterOrDigit() }.replace(Regex("['’]s$"), "").replace(Regex("\\s+"), " ")

    fun findCharacter(selection: String): CharacterNote? {
        val name = cleanName(selection)
        if (name.isEmpty()) return null
        val list = characters.value
        return list.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: name.takeIf { it.length >= 3 }?.let { n -> list.firstOrNull { c -> c.name.split(' ', '-', '·', '・').any { it.equals(n, ignoreCase = true) } } }
    }

    fun openCharacter(selection: String) {
        val name = cleanName(selection)
        if (name.isEmpty()) return
        characterPeek.value = null
        characterEditor.value = CharacterEditor(findCharacter(name), name.take(80))
    }

    fun saveCharacter(existing: CharacterNote?, name: String, note: String) = viewModelScope.launch {
        val clean = name.trim().ifBlank { return@launch }
        if (existing == null) characterDao.insert(CharacterNote(bookId = book.id, name = clean, note = note.trim()))
        else characterDao.update(existing.copy(name = clean, note = note.trim(), updatedAt = System.currentTimeMillis()))
    }

    fun deleteCharacter(c: CharacterNote) = viewModelScope.launch { characterDao.delete(c) }

    // ---- Series ----
    /** The volume after this one, if you put the book in a series. */
    val nextVolume = MutableStateFlow<Book?>(null)
    val nextDismissed = MutableStateFlow(false)

    // ---- Fonts ----
    val fonts: StateFlow<List<String>> = container.fonts.names

    fun addFont(uri: android.net.Uri) = viewModelScope.launch {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { container.fonts.import(uri) }
            .onSuccess { updateSettings(settings.value.copy(customFont = it)) }
            .onFailure { messages.tryEmit(it.message ?: tr(R.string.import_failed)) }
    }

    fun deleteFont(name: String) {
        if (settings.value.customFont == name) updateSettings(settings.value.copy(customFont = null))
        container.fonts.delete(name)
    }

    // ---- Shared with the screen ----
    /** Shown while you slide the brightness (-1 = the phone's own). */
    val brightnessShown = MutableStateFlow<Float?>(null)
    /** Heights of the menus and the marking bar, so touches on them aren't taken for scrolling. */
    var topBarPx = 0
    var bottomBarPx = 0
    var markBarPx = 0

    // ---- Marking PDFs ----
    val marking = MutableStateFlow(false)
    val markColor = MutableStateFlow(HighlightColors.first())

    fun addPdfHighlight(mark: PdfMark) = viewModelScope.launch {
        val base = positionsByResource.value.flatten().getOrNull(mark.page) ?: return@launch
        val loc = base.withRects(mark.rects)
        highlightDao.insert(
            Highlight(
                bookId = book.id,
                locatorJson = loc.toJsonString(),
                text = mark.text.ifBlank { tr(R.string.marked_area, mark.page + 1) },
                color = markColor.value,
                note = null,
                chapter = base.title,
                progression = base.locations.totalProgression ?: 0.0,
            )
        )
    }

    /** The bookmark at the current page, if any. */
    val currentBookmark: StateFlow<Bookmark?> = combine(locator, bookmarks) { loc, bms ->
        val p = loc?.locations?.totalProgression ?: return@combine null
        bms.firstOrNull { abs(it.progression - p) < 0.002 }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            nextVolume.value = book.seriesId?.let { sid ->
                val volumes = container.db.seriesDao().volumes(sid)
                volumes.getOrNull(volumes.indexOfFirst { it.id == book.id } + 1)?.takeIf { volumes.any { v -> v.id == book.id } }
            }
        }
        // Save reading time every half minute.
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                flushStats()
            }
        }
        viewModelScope.launch {
            positionsByResource.value = runCatching { publication.positionsByReadingOrder() }.getOrDefault(emptyList())
        }
        // Save reading position, debounced so page flips don't hammer the database.
        viewModelScope.launch {
            locator.filterNotNull().debounce(400).collect { loc ->
                val progression = loc.locations.totalProgression ?: 0.0
                container.db.bookDao().updateProgress(
                    id = book.id,
                    progression = progression,
                    locatorJson = loc.toJsonString(),
                )
                // Reaching 99% counts as finished (you can undo it in the library).
                if (progression >= 0.99 || onLastPage()) container.db.bookDao().markFinishedIfUnset(book.id)
                io.github.lv0rd.tinreader.widget.ContinueReadingWidget.refresh(container.app)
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
        if (characters.value.isNotEmpty()) {
            appendLine("## ${tr(R.string.tool_characters)}")
            appendLine()
            characters.value.forEach { c -> appendLine("- **${c.name}**: ${c.note.replace("\n", "\n  ")}") }
        }
    }
}
