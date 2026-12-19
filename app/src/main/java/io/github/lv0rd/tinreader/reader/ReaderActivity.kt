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

        /** [locatorJson]: open at this place instead of where you left off (from search across books). */
        fun intent(context: Context, bookId: Long, locatorJson: String? = null) =
            Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId).putExtra(EXTRA_LOCATOR, locatorJson)
    }

    private val container get() = (application as TinReaderApp).container
    private var bookId = -1L
    private lateinit var navigator: VisualNavigator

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
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            if (item.itemId != MENU_HIGHLIGHT && item.itemId != MENU_NOTE && item.itemId != MENU_DEFINE) return false
            val selectable = navigator as? SelectableNavigator ?: return false
            lifecycleScope.launch {
                val selection = selectable.currentSelection()
                if (selection != null) {
                    if (item.itemId == MENU_DEFINE) {
                        vm.define(selection.locator.text.highlight.orEmpty())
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

        override fun onDestroyActionMode(mode: ActionMode) {}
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
        val initialLocator = intent.getStringExtra(EXTRA_LOCATOR)?.toLocator() ?: opened.book.locatorJson?.toLocator()
        val navigatorClass: Class<out Fragment>
        if (opened.book.format == "epub") {
            supportFragmentManager.fragmentFactory = EpubNavigatorFactory(opened.publication).createFragmentFactory(
                initialLocator = initialLocator,
                initialPreferences = container.readerPrefs.let { prefs ->
                    prefs.settings.value.toEpubPreferences(
                        prefs.resolve(prefs.bookTheme(opened.book.id)) ?: prefs.resolve(prefs.settings.value.themeId) ?: ReaderThemes.presets.first()
                    )
                },
                configuration = EpubNavigatorFragment.Configuration(
                    // The book's default page color is transparent: solid themes set their own color, and
                    // textured themes leave it unset so the texture we draw behind the page shows through.
                    // (Readium's color type only takes #RRGGBB, so the raw CSS override is used.)
                    readiumCssRsProperties = org.readium.r2.navigator.epub.css.RsProperties(
                        overrides = mapOf("--RS__backgroundColor" to "transparent"),
                    ),
                    selectionActionModeCallback = selectionCallback,
                ),
            )
            navigatorClass = EpubNavigatorFragment::class.java
        } else if (opened.book.format == "cbz") {
            supportFragmentManager.fragmentFactory = org.readium.r2.navigator.image.ImageNavigatorFragment.createFactory(
                opened.publication, initialLocator, null,
            )
            navigatorClass = org.readium.r2.navigator.image.ImageNavigatorFragment::class.java
        } else {
            supportFragmentManager.fragmentFactory = PdfNavigatorFactory(opened.publication, PdfiumEngineProvider())
                .createFragmentFactory(initialLocator = initialLocator)
            navigatorClass = PdfNavigatorFragment::class.java
        }

        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val root = FrameLayout(this).also { pageRoot = it }
        root.addView(FragmentContainerView(this).apply { id = R.id.reader_container }, MATCH_PARENT, MATCH_PARENT)
        root.addView(ComposeView(this).apply { setContent { Overlay() } }, MATCH_PARENT, MATCH_PARENT)
        setContentView(root)

        if (savedInstanceState == null) {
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
                onChapter = ::goToAdjacentChapter,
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
                val width = window.decorView.width.toFloat()
                if (width <= 0f) return false
                val x = event.point.x / width
                // With "tap edges to turn pages" off (or while auto scrolling), any tap shows the menus.
                if (!vm.settings.value.tapToTurn || vm.autoScroll.value || x in 0.3f..0.7f) {
                    vm.toggleBars()
                    return true
                }
                return false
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
                        (navigator as? EpubNavigatorFragment)?.submitPreferences(s.toEpubPreferences(colors))
                        // Leave room under the text for the reading footer so it never covers a line.
                        val footerPx = if (s.footer) (26 * resources.displayMetrics.density).toInt() else 0
                        findViewById<View>(R.id.reader_container).setPadding(0, 0, 0, footerPx)
                        pageRoot.background = pageBackground(colors, s.textureStrength)
                        if (s.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                launch { runAutoScroll() }
                launch { vm.ttsFollow.collect { loc -> navigator.go(loc, animated = false) } }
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
        navigator.go(locator, animated = false)
        vm.ttsGo(locator)
        vm.sheet.value = ReaderSheet.None
        vm.barsVisible.value = false
    }

    private fun goToAdjacentChapter(dir: Int) {
        vm.adjacentChapter(dir)?.let { navigator.go(it, animated = false) }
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
        if (::navigator.isInitialized && vm.isEpub && vm.settings.value.scroll && vm.sheet.value == ReaderSheet.None) {
            trackChapterPull(ev)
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
            if (s.scroll) {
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
        if (isFinishing) {
            container.readerRepository.close(bookId)
            // Share your new position and highlights with your other phones, if sync is on.
            container.appScope.launch { container.sync.syncIfAuto() }
        }
    }
}
