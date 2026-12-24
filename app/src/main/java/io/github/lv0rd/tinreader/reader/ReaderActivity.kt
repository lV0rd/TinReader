package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import android.graphics.Rect
import kotlin.math.abs
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lv0rd.tinreader.TinReaderApp
import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.TinReaderTheme
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.SelectableNavigator
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.pdf.PdfNavigatorFactory
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.locateProgression

class ReaderActivity : AppCompatActivity() {

    companion object {
        internal const val EXTRA_BOOK_ID = "bookId"
        private const val EXTRA_LOCATOR = "locator"
        private const val NAVIGATOR_TAG = "navigator"
        private const val HIGHLIGHTS_GROUP = "highlights"
        private const val SEARCH_GROUP = "search"
        private const val TTS_GROUP = "tts"
        private const val MENU_HIGHLIGHT = 1001
        private const val MENU_NOTE = 1002
        private const val MENU_DEFINE = 1003
        private const val MENU_CHARACTER = 1004

        /** Set right before reloading with brand new pages: the book, and where you are in it. */
        private var freshPages: Pair<Long, Locator?>? = null

        /** [locatorJson]: open at this place instead of where you left off (from search across books). */
        fun intent(context: Context, bookId: Long, locatorJson: String? = null) =
            Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId).putExtra(EXTRA_LOCATOR, locatorJson)
    }

    private val container get() = (application as TinReaderApp).container
    private var bookId = -1L
    private lateinit var navigator: VisualNavigator

    /** Text is selected in the page right now. */
    private var selecting = false
    private var marker: PdfMarker? = null
    private var loadedFonts: Set<String> = emptySet()
    private val seamless by lazy {
        SeamlessScroller(this, root = { (navigator as? Fragment)?.view }, indexOf = { vm.resourceIndexOfUrl(it.url) }, selecting = { selecting })
    }

    private val notesSaver = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        uri ?: return@registerForActivityResult
        val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(vm.exportMarkdown().toByteArray()) } }.isSuccess
        toast(tr(if (ok) R.string.saved else R.string.save_failed))
    }
    private var imageToSave: org.readium.r2.shared.publication.Link? = null
    private val imageSaver = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("image/*")) { uri ->
        val link = imageToSave ?: return@registerForActivityResult
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val data = vm.images.bytes(link)
            val ok = data != null && runCatching { contentResolver.openOutputStream(uri)!!.use { it.write(data) } }.isSuccess
            toast(tr(if (ok) R.string.saved else R.string.save_failed))
        }
    }

    private fun toast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()

    private val phoneDark get() = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** Links inside the book remember where you came from; links to websites open in your browser. */
    private val epubListener = object : EpubNavigatorFragment.Listener {
        override fun shouldFollowInternalLink(link: org.readium.r2.shared.publication.Link, context: org.readium.r2.navigator.HyperlinkNavigator.LinkContext?): Boolean {
            vm.rememberPlace()
            seamless.reset()
            return true
        }

        override fun onExternalLinkActivated(url: org.readium.r2.shared.util.AbsoluteUrl) {
            if (url.scheme.value == "http" || url.scheme.value == "https") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url.toString()))) }
            }
        }
    }

    private val vm: ReaderViewModel by viewModels {
        viewModelFactory {
            initializer {
                val opened = container.readerRepository.get(bookId)!!
                ReaderViewModel(container, opened.book, opened.publication)
            }
        }
    }

    /** Adds "Highlight" and "Note" next to Copy/Share when text is selected. */
    private val selectionCallback = object : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            menu.add(Menu.NONE, MENU_HIGHLIGHT, 0, tr(R.string.highlight))
            menu.add(Menu.NONE, MENU_NOTE, 1, tr(R.string.note))
            menu.add(Menu.NONE, MENU_DEFINE, 2, tr(R.string.define))
            menu.add(Menu.NONE, MENU_CHARACTER, 3, tr(R.string.character))
            selecting = true
            // Selecting a name you've written about shows your note.
            lifecycleScope.launch {
                kotlinx.coroutines.delay(120)
                val selection = (navigator as? SelectableNavigator)?.currentSelection() ?: return@launch
                val text = selection.locator.text.highlight ?: return@launch
                vm.peekAtTop.value = (selection.rect?.centerY() ?: 0f) > window.decorView.height * 0.55f
                if (text.length <= 80) vm.characterPeek.value = vm.findCharacter(text)
            }
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            if (item.itemId != MENU_HIGHLIGHT && item.itemId != MENU_NOTE && item.itemId != MENU_DEFINE && item.itemId != MENU_CHARACTER) return false
            val selectable = navigator as? SelectableNavigator ?: return false
            lifecycleScope.launch {
                val selection = selectable.currentSelection()
                if (selection != null) {
                    if (item.itemId == MENU_DEFINE) {
                        vm.define(selection.locator.text.highlight.orEmpty())
                    } else if (item.itemId == MENU_CHARACTER) {
                        vm.openCharacter(selection.locator.text.highlight.orEmpty())
                    } else if (item.itemId == MENU_HIGHLIGHT) {
                        vm.addHighlight(selection.locator, HighlightColors.first(), note = null)
                    } else {
                        vm.highlightEditor.value = HighlightEditor(
                            existing = null,
                            locator = selection.locator,
                            text = selection.locator.text.highlight.orEmpty(),
                        )
                    }
                }
                selectable.clearSelection()
                mode.finish()
            }
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            selecting = false
            vm.characterPeek.value = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, -1)
        val opened = container.readerRepository.get(bookId)
        if (opened == null) {
            // The app was killed in the background; the publication is gone. Go back to the library.
            super.onCreate(null)
            finish()
            return
        }

        // Readium's navigator fragment is created through a FragmentFactory, which must be set before super.onCreate.
        val fresh = freshPages?.takeIf { it.first == bookId }
        freshPages = null
        val initialLocator = fresh?.second ?: intent.getStringExtra(EXTRA_LOCATOR)?.toLocator() ?: opened.book.locatorJson?.toLocator()
        val navigatorClass: Class<out Fragment>
        if (opened.book.format == "epub") {
            supportFragmentManager.fragmentFactory = EpubNavigatorFactory(opened.publication).createFragmentFactory(
                initialLocator = initialLocator,
                initialPreferences = container.readerPrefs.let { prefs ->
                    prefs.settings.value.toEpubPreferences(prefs.active(prefs.bookTheme(opened.book.id), prefs.settings.value.isNight(phoneDark)))
                },
                listener = epubListener,
                configuration = EpubNavigatorFragment.Configuration(
                    // The book's default page color is transparent: solid themes set their own color, and
                    // textured themes leave it unset so the texture we draw behind the page shows through.
                    // (Readium's color type only takes #RRGGBB, so the raw CSS override is used.)
                    readiumCssRsProperties = org.readium.r2.navigator.epub.css.RsProperties(
                        overrides = mapOf("--RS__backgroundColor" to "transparent"),
                    ),
                    selectionActionModeCallback = selectionCallback,
                ).apply {
                    loadedFonts = container.fonts.names.value.toSet()
                    loadedFonts.forEach { name ->
                        addFontFamilyDeclaration(org.readium.r2.navigator.preferences.FontFamily(FontStore.family(name))) {
                            addFontFace { addSource(FontStore.url(name)) }
                        }
                    }
                },
            )
            navigatorClass = EpubNavigatorFragment::class.java
        } else if (opened.book.format == "cbz") {
            supportFragmentManager.fragmentFactory = org.readium.r2.navigator.image.ImageNavigatorFragment.createFactory(
                opened.publication, initialLocator, null,
            )
            navigatorClass = org.readium.r2.navigator.image.ImageNavigatorFragment::class.java
        } else {
            supportFragmentManager.fragmentFactory = PdfNavigatorFactory(opened.publication, PdfiumEngineProvider(listener = pdfListener))
                .createFragmentFactory(initialLocator = initialLocator)
            navigatorClass = PdfNavigatorFragment::class.java
        }

        super.onCreate(if (fresh == null) savedInstanceState else null)
        vm.phoneDark.value = phoneDark
        if (opened.book.format == "pdf") {
            marker = PdfMarker(applicationContext, opened.book, lifecycleScope) { (navigator as? Fragment)?.view?.let(com.github.barteksc.pdfviewer.PdfGeometry::find) }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val root = FrameLayout(this).also { pageRoot = it }
        root.addView(FragmentContainerView(this).apply { id = R.id.reader_container }, MATCH_PARENT, MATCH_PARENT)
        root.addView(ComposeView(this).apply { setContent { Overlay() } }, MATCH_PARENT, MATCH_PARENT)
        setContentView(root)

        if (savedInstanceState == null || fresh != null) {
            supportFragmentManager.commitNow {
                add(R.id.reader_container, navigatorClass, Bundle(), NAVIGATOR_TAG)
            }
        }
        navigator = supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) as VisualNavigator

        setUpInput()
        observe()
        if (opened.book.format == "epub") keepPagesTransparent()
    }

    @androidx.compose.runtime.Composable
    private fun Overlay() {
        val appTheme by container.appTheme.settings.collectAsStateWithLifecycle()
        TinReaderTheme(appTheme) {
            ReaderOverlay(
                vm = vm,
                onBack = { finish() },
                onGoTo = ::goTo,
                onGoToProgression = { p ->
                    lifecycleScope.launch { vm.publication.locateProgression(p)?.let(::goTo) }
                },
                onShareNotes = ::shareNotes,
                onSaveNotes = { notesSaver.launch(vm.book.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80) + ".md") },
                onSaveImage = ::saveImage,
                onOpenNext = ::openNextVolume,
                onChapter = { goToAdjacentChapter(it, atStart = true) },
                onReadAloud = {
                    lifecycleScope.launch {
                        val from = runCatching { navigator.firstVisibleElementLocator() }.getOrNull()
                        vm.startTts(from)
                    }
                },
                onSearchResult = { loc ->
                    vm.searchHit.value = loc
                    goTo(loc)
                },
            )
        }
    }

    private fun setUpInput() {
        // Tap the middle of the screen to show/hide the menus; tap the edges to turn pages.
        navigator.addInputListener(object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                if (vm.barsVisible.value) {
                    vm.barsVisible.value = false
                    return true
                }
                marker?.hit(event.point)?.let { vm.editHighlight(it); return true }
                val width = window.decorView.width.toFloat()
                if (width <= 0f) return false
                val x = event.point.x / width
                // With "tap edges to turn pages" off (or while auto scrolling), any tap shows the menus.
                if (!vm.settings.value.tapToTurn || vm.autoScroll.value || x in 0.3f..0.7f) {
                    lifecycleScope.launch {
                        // The top and bottom of the screen always open the menus, even on a full-page picture.
                        val height = (navigator as? Fragment)?.view?.height ?: 0
                        val image = if (event.point.y > height * 0.2f && event.point.y < height * 0.8f) imageAt(event.point) else -1
                        if (image >= 0) vm.openImage.value = image else vm.toggleBars()
                    }
                    return true
                }
                if (seamlessOn) {
                    turnScreen(if (x > 0.5f) 1 else -1)
                    return true
                }
                return false
            }
        })
        // In seamless scrolling a page turn moves one screen, across chapters too.
        navigator.addInputListener(object : InputListener {
            override fun onKey(event: org.readium.r2.navigator.input.KeyEvent): Boolean {
                if (!seamlessOn || event.type != org.readium.r2.navigator.input.KeyEvent.Type.Down) return false
                val dir = when (event.key) {
                    org.readium.r2.navigator.input.Key.ArrowDown, org.readium.r2.navigator.input.Key.ArrowRight, org.readium.r2.navigator.input.Key.Space -> 1
                    org.readium.r2.navigator.input.Key.ArrowUp, org.readium.r2.navigator.input.Key.ArrowLeft -> -1
                    else -> return false
                }
                seamless.page(dir, vm.settings.value.pageAnimation)
                return true
            }
        })
        // Edge taps, arrow keys and volume keys turn pages, with or without a slide (your choice).
        (navigator as? OverflowableNavigator)?.let { nav ->
            val animated = DirectionalNavigationAdapter(nav, animatedTransition = true)
            val instant = DirectionalNavigationAdapter(nav, animatedTransition = false)
            navigator.addInputListener(object : InputListener {
                private fun pick() = if (vm.settings.value.pageAnimation) animated else instant
                override fun onTap(event: TapEvent): Boolean = pick().onTap(event)
                override fun onKey(event: org.readium.r2.navigator.input.KeyEvent): Boolean = pick().onKey(event)
            })
        }

        (navigator as? DecorableNavigator)?.addDecorationListener(HIGHLIGHTS_GROUP, object : DecorableNavigator.Listener {
            override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
                event.decoration.id.toLongOrNull()?.let(vm::editHighlight)
                return true
            }
        })
    }

    /** Seamless scrolling applies to books with flowing text that scroll down (not vertical Japanese, not fixed pages). */
    private val seamlessOn: Boolean
        get() {
            val s = vm.settings.value
            return vm.isEpub && s.scroll && s.seamless && ::navigator.isInitialized &&
                vm.publication.metadata.presentation.layout != org.readium.r2.shared.publication.epub.EpubLayout.FIXED &&
                (navigator as? EpubNavigatorFragment)?.settings?.value?.verticalText == false
        }

    private fun turnScreen(dir: Int) {
        val rtl = (navigator as? EpubNavigatorFragment)?.settings?.value?.readingProgression == org.readium.r2.navigator.preferences.ReadingProgression.RTL
        seamless.page(if (rtl) -dir else dir, vm.settings.value.pageAnimation)
    }

    /** The picture at a point of the page (its place in the book's pictures), or -1. Small ornaments don't count. */
    private suspend fun imageAt(point: android.graphics.PointF): Int {
        val nav = navigator as? EpubNavigatorFragment ?: return -1
        if (vm.images.links.isEmpty()) return -1
        val script = """
            (function() {
              var r = window.devicePixelRatio || 1;
              var e = document.elementFromPoint(${point.x} / r, ${point.y} / r);
              if (!e || e.closest('a')) return '';
              var t = e.tagName.toLowerCase();
              if (t === 'svg' || t === 'image') {
                var svg = e.closest('svg');
                var i = t === 'image' ? e : (svg && svg.querySelector('image'));
                return i ? new URL(i.href.baseVal, document.baseURI).href : '';
              }
              if (t !== 'img') return '';
              var b = e.getBoundingClientRect();
              return (b.width >= 90 && b.height >= 90) ? (e.currentSrc || e.src) : '';
            })();
        """.trimIndent()
        val result = runCatching { kotlinx.coroutines.withTimeoutOrNull(400) { nav.evaluateJavascript(script) } }.getOrNull() ?: return -1
        val src = runCatching { org.json.JSONTokener(result).nextValue() as? String }.getOrNull() ?: result
        return if (src.isBlank()) -1 else vm.images.indexOf(src)
    }

    private val pdfListener = object : PdfiumEngineProvider.Listener {
        override fun onConfigurePdfView(configurator: com.github.barteksc.pdfviewer.PDFView.Configurator) {
            configurator.onDrawAll { canvas, w, h, page -> marker?.draw(canvas, w, h, page) }
        }
    }

    private fun saveImage(link: org.readium.r2.shared.publication.Link) {
        val type = link.mediaType?.toString() ?: "image/jpeg"
        val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: link.url().toString().substringAfterLast('.', "jpg")
        val name = (vm.book.title.take(40) + " " + link.url().toString().substringAfterLast('/').substringBeforeLast('.')).replace(Regex("[^\\p{L}\\p{N} ._-]"), "_") + "." + ext
        if (android.os.Build.VERSION.SDK_INT < 29) {
            imageToSave = link
            imageSaver.launch(name)
            return
        }
        lifecycleScope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val data = vm.images.bytes(link)!!
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, type)
                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/TinReader")
                    }
                    val uri = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                    contentResolver.openOutputStream(uri)!!.use { it.write(data) }
                }.isSuccess
            }
            toast(tr(if (ok) R.string.saved_to_pictures else R.string.save_failed))
        }
    }

    private fun openNextVolume() {
        val next = vm.nextVolume.value ?: return
        lifecycleScope.launch {
            container.readerRepository.open(next.id)
                .onSuccess { startActivity(intent(this@ReaderActivity, next.id)); finish() }
                .onFailure { toast(it.message ?: tr(R.string.couldnt_open_book)) }
        }
    }

    /** Readium keeps a page view's fonts for as long as it lives, even across recreate(), so this starts a new one. */
    private fun reloadPages() {
        seamless.reset()
        freshPages = bookId to vm.locator.value
        recreate()
    }

    private var lastPreferences: org.readium.r2.navigator.epub.EpubPreferences? = null

    private fun observe() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { navigator.currentLocator.collect { vm.onLocator(it) } }

                launch {
                    vm.barsVisible.collect { visible ->
                        val controller = WindowInsetsControllerCompat(window, window.decorView)
                        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        if (visible) controller.show(WindowInsetsCompat.Type.systemBars())
                        else controller.hide(WindowInsetsCompat.Type.systemBars())
                    }
                }

                launch {
                    kotlinx.coroutines.flow.combine(vm.settings, vm.colors) { s, c -> s to c }.collect { (s, colors) ->
                        val preferences = s.toEpubPreferences(colors)
                        if (preferences != lastPreferences) {
                            if (lastPreferences != null) seamless.reset()
                            lastPreferences = preferences
                            (navigator as? EpubNavigatorFragment)?.submitPreferences(preferences)
                        }
                        val level = if (s.brightness < 0f) -1f else s.brightness.coerceIn(0.01f, 1f)
                        if (window.attributes.screenBrightness != level) window.attributes = window.attributes.apply { screenBrightness = level }
                        // Leave room under the text for the reading footer so it never covers a line.
                        val footerPx = if (s.footer) (26 * resources.displayMetrics.density).toInt() else 0
                        findViewById<View>(R.id.reader_container).setPadding(0, 0, 0, footerPx)
                        pageRoot.background = pageBackground(colors, s.textureStrength)
                        if (s.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                launch { runAutoScroll() }
                launch { vm.ttsFollow.collect { loc -> seamless.reset(); navigator.go(loc, animated = false) } }
                // Pages learn about fonts when they're created, so a new font needs new pages.
                if (vm.isEpub) launch { vm.fonts.collect { names -> if (!loadedFonts.containsAll(names)) reloadPages() } }
                marker?.let { m ->
                    launch { vm.highlights.collect(m::show) }
                    launch { vm.markColor.collect { m.color = it } }
                }
                launch { vm.messages.collect { android.widget.Toast.makeText(this@ReaderActivity, it, android.widget.Toast.LENGTH_LONG).show() } }

                (navigator as? DecorableNavigator)?.let { decorable ->
                    launch {
                        vm.ttsUtterance.collect { u ->
                            val list = u?.let { listOf(Decoration("tts", it, Decoration.Style.Highlight(tint = 0xFFFFC94D.toInt()))) } ?: emptyList()
                            decorable.applyDecorations(list, TTS_GROUP)
                        }
                    }
                    launch {
                        vm.searchHit.collect { hit ->
                            val list = hit?.let { listOf(Decoration("search", it, Decoration.Style.Underline(tint = 0xFFFF9800.toInt()))) } ?: emptyList()
                            decorable.applyDecorations(list, SEARCH_GROUP)
                        }
                    }
                    launch {
                        vm.highlights.collect { list ->
                            val decorations = list.mapNotNull { h ->
                                val loc = h.locatorJson.toLocator() ?: return@mapNotNull null
                                Decoration(
                                    id = h.id.toString(),
                                    locator = loc,
                                    style = Decoration.Style.Highlight(tint = h.color),
                                )
                            }
                            decorable.applyDecorations(decorations, HIGHLIGHTS_GROUP)
                        }
                    }
                }
            }
        }
    }

    private fun goTo(locator: Locator) {
        vm.rememberPlace()
        seamless.reset()
        navigator.go(locator, animated = false)
        vm.ttsGo(locator)
        vm.sheet.value = ReaderSheet.None
        vm.barsVisible.value = false
    }

    private fun goToAdjacentChapter(dir: Int, atStart: Boolean = false) {
        vm.rememberPlace()
        seamless.reset()
        vm.adjacentChapter(dir, atStart)?.let { navigator.go(it, animated = false) }
    }

    // ---- Brightness: slide along the left edge ----

    private var edgeTracking = false
    private var edgeActive = false
    private var edgeStartY = 0f
    private var edgeStartX = 0f
    private var edgeStartLevel = 0f

    private fun trackBrightness(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                edgeActive = false
                edgeTracking = vm.settings.value.brightnessSwipe && !vm.barsVisible.value && !vm.marking.value && ev.x < 26 * resources.displayMetrics.density
                edgeStartX = ev.x; edgeStartY = ev.y
            }
            MotionEvent.ACTION_MOVE -> if (edgeTracking) {
                val dy = ev.y - edgeStartY
                if (!edgeActive) {
                    if (abs(ev.x - edgeStartX) > touchSlop || ev.pointerCount > 1) { edgeTracking = false; return false }
                    if (abs(dy) <= touchSlop) return false
                    edgeActive = true
                    edgeStartY = ev.y
                    val s = vm.settings.value.brightness
                    edgeStartLevel = if (s >= 0f) s else runCatching {
                        android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
                    }.getOrDefault(0.5f).coerceIn(0f, 1f)
                    cancelPageTouch(ev)
                    return true
                }
                val level = edgeStartLevel + (edgeStartY - ev.y) / (window.decorView.height * 0.7f)
                // Past the bottom: back to the phone's own brightness.
                val value = if (level < -0.08f) -1f else level.coerceIn(0.01f, 1f)
                vm.brightnessShown.value = value
                window.attributes = window.attributes.apply { screenBrightness = value }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val was = edgeActive
                edgeTracking = false; edgeActive = false
                if (was) {
                    vm.brightnessShown.value?.let { vm.updateSettings(vm.settings.value.copy(brightness = it)) }
                    vm.brightnessShown.value = null
                }
                return was
            }
        }
        return edgeActive
    }

    private fun cancelPageTouch(ev: MotionEvent) {
        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    // ---- Marking PDFs ----

    private var markTouch = false
    private var markMoved = false
    private var markX = 0f
    private var markY = 0f

    /** While marking, one finger draws and two fingers still move and zoom the page. */
    private fun trackMark(ev: MotionEvent): Boolean {
        val m = marker ?: return false
        val pdf = (navigator as? Fragment)?.view?.let(com.github.barteksc.pdfviewer.PdfGeometry::find) ?: return false
        val at = IntArray(2).also(pdf::getLocationInWindow)
        val point = android.graphics.PointF(ev.x - at[0], ev.y - at[1])
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                markTouch = vm.marking.value && !vm.barsVisible.value && ev.y < window.decorView.height - vm.markBarPx
                markX = ev.x; markY = ev.y; markMoved = false
                if (markTouch) m.onTouch(MotionEvent.ACTION_DOWN, point) {}
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (markTouch) { markTouch = false; m.onTouch(MotionEvent.ACTION_CANCEL, point) {}; return false }
            MotionEvent.ACTION_MOVE -> if (markTouch) {
                if (!markMoved && abs(ev.x - markX) + abs(ev.y - markY) > touchSlop) markMoved = true
                if (markMoved) m.onTouch(MotionEvent.ACTION_MOVE, point) {}
                // Hold moves back until it's clear whether a second finger joins.
                return true
            }
            MotionEvent.ACTION_UP -> if (markTouch) {
                markTouch = false
                if (!markMoved) { m.onTouch(MotionEvent.ACTION_CANCEL, point) {}; return false } // a tap: opens an existing highlight
                markMoved = false
                m.onTouch(MotionEvent.ACTION_UP, point) { vm.addPdfHighlight(it) }
                cancelPageTouch(ev)
                return true
            }
            MotionEvent.ACTION_CANCEL -> if (markTouch) { markTouch = false; m.onTouch(MotionEvent.ACTION_CANCEL, point) {} }
        }
        return false
    }

    // ---- Scrolling across chapters ----
    // Readium scrolls one chapter at a time. When you're at the bottom (or top) of a chapter and keep
    // scrolling, we track how far you pull; letting go past the threshold moves to the next (or previous) chapter.

    private var pullStartY = 0f
    private var pullEdge = 0
    private val pullThresholdPx by lazy { 110 * resources.displayMetrics.density }
    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> touching = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touching = false
        }
        if (::navigator.isInitialized && vm.sheet.value == ReaderSheet.None && vm.openImage.value == null) {
            if (trackBrightness(ev)) return true
            if (marker != null && trackMark(ev)) return true
            if (seamlessOn) {
                // The menus sit over the page: touches on them stay theirs.
                val onPage = !vm.barsVisible.value || (ev.y > vm.topBarPx && ev.y < window.decorView.height - vm.bottomBarPx)
                if (seamless.onTouch(ev, onPage) { cancelPageTouch(ev) }) return true
            } else if (vm.isEpub && vm.settings.value.scroll) {
                trackChapterPull(ev)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun trackChapterPull(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pullStartY = ev.rawY
                pullEdge = 0
                vm.chapterPull.value = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1) return
                val dy = ev.rawY - pullStartY
                if (pullEdge == 0) {
                    val web = visibleWebView() ?: return
                    val progress = vm.progress.value
                    if (dy < -touchSlop && !web.canScrollVertically(1) && progress?.hasNext == true) {
                        pullEdge = 1
                        pullStartY = ev.rawY
                    } else if (dy > touchSlop && !web.canScrollVertically(-1) && progress?.hasPrev == true) {
                        pullEdge = -1
                        pullStartY = ev.rawY
                    }
                } else {
                    val pulled = (pullStartY - ev.rawY) * pullEdge
                    vm.chapterPull.value = pullEdge * (pulled / pullThresholdPx).coerceIn(0f, 1f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val pull = vm.chapterPull.value
                if (ev.actionMasked == MotionEvent.ACTION_UP && abs(pull) >= 1f) goToAdjacentChapter(pullEdge)
                vm.chapterPull.value = 0f
                pullEdge = 0
            }
        }
    }

    /** The chapter web view currently on screen (Readium keeps neighbours loaded off screen). */
    private fun visibleWebView(): WebView? {
        val root = (navigator as? Fragment)?.view ?: return null
        var best: WebView? = null
        var bestArea = 0
        val rect = Rect()
        fun walk(v: View) {
            if (v is WebView) {
                if (v.isShown && v.getGlobalVisibleRect(rect)) {
                    val area = rect.width() * rect.height()
                    if (area > bestArea) { best = v; bestArea = area }
                }
                return
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return best
    }

    // ---- Page background (solid color or texture) ----

    private lateinit var pageRoot: FrameLayout

    private fun pageBackground(colors: ReaderColors, strength: Float): android.graphics.drawable.Drawable {
        val base = android.graphics.drawable.ColorDrawable(colors.background.toInt())
        val texture = colors.texture ?: return base
        val tile = android.graphics.drawable.BitmapDrawable(resources, TextureFactory.tile(texture)).apply {
            setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
            alpha = (strength.coerceIn(0f, 1f) * 255).toInt()
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(base, tile))
    }

    /**
     * Readium paints its pager and each chapter's web view; clear those so our page background (solid or
     * textured) shows. Chapters are added as you read and Readium repaints on settings changes, so this
     * runs before every frame.
     */
    private fun keepPagesTransparent() {
        // The container exists from the start; Readium's own views are created inside it a moment later.
        val root = findViewById<ViewGroup>(R.id.reader_container)
        fun clear(v: View) {
            when (v) {
                is WebView -> if (v.getTag(R.id.reader_container) == null) {
                    v.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    v.setTag(R.id.reader_container, true)
                }
                is ViewGroup -> {
                    if (v.background != null) v.background = null
                    for (i in 0 until v.childCount) clear(v.getChildAt(i))
                }
            }
        }
        // Readium repaints the pager whenever settings change, which needs no new layout, so check before
        // each frame. It only does work when something has painted a background again.
        root.viewTreeObserver.addOnPreDrawListener { clear(root); true }
        clear(root)
    }

    // ---- Auto scroll ----
    // Scroll mode: glides the page down smoothly and moves on to the next chapter at the end.
    // Page mode: turns the page at a steady pace. Pauses while you touch the screen or a menu is open.

    @Volatile private var touching = false

    private suspend fun runAutoScroll() {
        val density = resources.displayMetrics.density
        var carry = 0f
        var pageTimer = 0L
        var lastFrame = System.nanoTime()
        while (true) {
            kotlinx.coroutines.delay(16)
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastFrame) / 1_000_000L).coerceAtMost(100L)
            lastFrame = nowNs
            val s = vm.settings.value
            val running = vm.autoScroll.value && !vm.autoScrollPaused.value && !touching &&
                !vm.barsVisible.value && vm.sheet.value == ReaderSheet.None && vm.isEpub
            if (!running) { pageTimer = 0L; carry = 0f; continue }
            if (seamlessOn) {
                carry += s.autoScrollSpeed * 12f * density * dt / 1000f
                val step = carry.toInt()
                if (step > 0) {
                    carry -= step
                    if (!seamless.scrollBy(step) && vm.progress.value?.hasNext != true) vm.autoScroll.value = false
                }
            } else if (s.scroll) {
                val web = visibleWebView() ?: continue
                // speed 1 = 12 dp/s ... 10 = 120 dp/s
                carry += s.autoScrollSpeed * 12f * density * dt / 1000f
                val step = carry.toInt()
                if (step > 0) {
                    carry -= step
                    if (web.canScrollVertically(1)) {
                        web.scrollBy(0, step)
                    } else if (vm.progress.value?.hasNext == true) {
                        goToAdjacentChapter(1)
                        kotlinx.coroutines.delay(900)
                    } else {
                        vm.autoScroll.value = false
                    }
                }
            } else {
                // speed 1 = a page every 60 s ... 10 = every 8 s
                pageTimer += dt
                val interval = (60_000L - (s.autoScrollSpeed - 1) * 5_800L)
                if (pageTimer >= interval) {
                    pageTimer = 0L
                    val moved = (navigator as? OverflowableNavigator)?.goForward() ?: false
                    if (!moved) vm.autoScroll.value = false
                }
            }
        }
    }

    private fun shareNotes() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, tr(R.string.export_subject, vm.book.title))
            .putExtra(Intent.EXTRA_TEXT, vm.exportMarkdown())
        startActivity(Intent.createChooser(send, tr(R.string.export_highlights)))
    }

    /** Volume keys turn pages (can be turned off in reader settings). */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val overflowable = (if (::navigator.isInitialized) navigator else null) as? OverflowableNavigator
        if (seamlessOn && vm.settings.value.volumeKeys && vm.sheet.value == ReaderSheet.None) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> { seamless.page(1, vm.settings.value.pageAnimation); return true }
                KeyEvent.KEYCODE_VOLUME_UP -> { seamless.page(-1, vm.settings.value.pageAnimation); return true }
            }
        }
        if (overflowable != null && vm.settings.value.volumeKeys && vm.sheet.value == ReaderSheet.None) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> { overflowable.goForward(animated = vm.settings.value.pageAnimation); return true }
                KeyEvent.KEYCODE_VOLUME_UP -> { overflowable.goBackward(animated = vm.settings.value.pageAnimation); return true }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onResume() {
        super.onResume()
        if (::navigator.isInitialized) vm.resumeStats()
    }

    override fun onPause() {
        if (::navigator.isInitialized) vm.pauseStats()
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        marker?.close()
        if (isFinishing) {
            container.readerRepository.close(bookId)
            // Share your new position and highlights with your other phones, if sync is on.
            container.appScope.launch { container.sync.syncIfAuto() }
        }
    }
}
