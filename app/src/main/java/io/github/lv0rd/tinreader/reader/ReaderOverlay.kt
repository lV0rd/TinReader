package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lv0rd.tinreader.data.Bookmark
import io.github.lv0rd.tinreader.data.Highlight
import kotlinx.coroutines.delay
import org.readium.r2.shared.publication.Locator
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt

private const val MAX_TOOLBAR = 6

fun ReaderTool.icon(bookmarked: Boolean = false, scroll: Boolean = false): ImageVector = when (this) {
    ReaderTool.CONTENTS -> Icons.AutoMirrored.Filled.List
    ReaderTool.SEARCH -> Icons.Default.Search
    ReaderTool.TEXT -> Icons.Default.TextFields
    ReaderTool.THEMES -> Icons.Default.Palette
    ReaderTool.BOOKMARK -> if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder
    ReaderTool.HIGHLIGHTS -> Icons.Default.BorderColor
    ReaderTool.AUTO_SCROLL -> Icons.Default.SlowMotionVideo
    ReaderTool.READ_ALOUD -> Icons.Default.RecordVoiceOver
    ReaderTool.SCROLL_MODE -> if (scroll) Icons.Default.AutoStories else Icons.Default.SwapVert
    ReaderTool.IMAGES -> Icons.Default.PhotoLibrary
    ReaderTool.CHARACTERS -> Icons.Default.People
    ReaderTool.MARKER -> Icons.Default.BorderColor
}

@Composable
fun ReaderOverlay(
    vm: ReaderViewModel,
    onBack: () -> Unit,
    onGoTo: (Locator) -> Unit,
    onGoToProgression: (Double) -> Unit,
    onShareNotes: () -> Unit,
    onSaveNotes: () -> Unit,
    onSaveImage: (org.readium.r2.shared.publication.Link) -> Unit,
    onOpenNext: () -> Unit,
    onChapter: (Int) -> Unit,
    onReadAloud: () -> Unit,
    onSearchResult: (Locator) -> Unit,
) {
    val bars by vm.barsVisible.collectAsStateWithLifecycle()
    val info by vm.progress.collectAsStateWithLifecycle()
    val pull by vm.chapterPull.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val sheet by vm.sheet.collectAsStateWithLifecycle()
    val bookmark by vm.currentBookmark.collectAsStateWithLifecycle()
    val editor by vm.highlightEditor.collectAsStateWithLifecycle()
    val autoScroll by vm.autoScroll.collectAsStateWithLifecycle()
    val ttsActive by vm.ttsActive.collectAsStateWithLifecycle()

    var bottomBarHeight by remember { mutableIntStateOf(0) }
    val available = ReaderTool.entries.filter { it.availableFor(vm) }
    val onTool: (ReaderTool) -> Unit = { tool ->
        when (tool) {
            ReaderTool.CONTENTS -> vm.sheet.value = ReaderSheet.Navigation
            ReaderTool.SEARCH -> vm.sheet.value = ReaderSheet.Search
            ReaderTool.TEXT -> vm.sheet.value = ReaderSheet.Settings
            ReaderTool.THEMES -> vm.sheet.value = ReaderSheet.Themes
            ReaderTool.BOOKMARK -> vm.toggleBookmark()
            ReaderTool.HIGHLIGHTS -> vm.sheet.value = ReaderSheet.Highlights
            ReaderTool.AUTO_SCROLL -> vm.toggleAutoScroll()
            ReaderTool.SCROLL_MODE -> vm.updateSettings(s.copy(scroll = !s.scroll))
            ReaderTool.READ_ALOUD -> if (ttsActive) vm.toggleTtsPlay() else onReadAloud()
            ReaderTool.IMAGES -> vm.sheet.value = ReaderSheet.Images
            ReaderTool.CHARACTERS -> vm.sheet.value = ReaderSheet.Characters
            ReaderTool.MARKER -> { vm.marking.value = true; vm.barsVisible.value = false }
        }
    }

    val marking by vm.marking.collectAsStateWithLifecycle()
    val brightness by vm.brightnessShown.collectAsStateWithLifecycle()
    val peek by vm.characterPeek.collectAsStateWithLifecycle()
    val next by vm.nextVolume.collectAsStateWithLifecycle()
    val nextDismissed by vm.nextDismissed.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        if (s.footer && !bars) {
            ReadingFooter(info, colors, s.clock, Modifier.align(Alignment.BottomCenter))
        }
        if (pull != 0f) {
            ChapterPullIndicator(pull, info, Modifier.align(if (pull > 0) Alignment.BottomCenter else Alignment.TopCenter))
        }
        if (ttsActive) {
            ReadAloudControl(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (bars) 190.dp else 36.dp))
        }
        if (autoScroll && !bars && !ttsActive) {
            AutoScrollControl(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 36.dp))
        }

        AnimatedVisibility(
            visible = bars,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(Modifier.onSizeChanged { vm.topBarPx = it.height }) {
                TopBar(vm, s, available, bookmark != null, onBack, onTool, onShareNotes, onSaveNotes)
            }
        }

        // Stacked above the menus, the read-aloud controls or the footer, whichever is showing.
        val bottomBar = with(androidx.compose.ui.platform.LocalDensity.current) { bottomBarHeight.toDp() }
        Column(
            // The menu's height already includes the navigation bar.
            Modifier.align(Alignment.BottomCenter).then(if (bars) Modifier else Modifier.navigationBarsPadding())
                .padding(bottom = (if (bars) maxOf(bottomBar + 10.dp, 160.dp) else 36.dp) + if (ttsActive || (autoScroll && !bars)) 58.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!marking) JumpBackPill(vm, onGo = {
                vm.jumpOrigin.value?.let { onGoTo(it) }
                vm.jumpOrigin.value = null
            })
            next?.takeIf { !nextDismissed && ((info?.bookFraction ?: 0.0) >= 0.99 || (!vm.isEpub && info?.let { it.page == it.totalPages && it.page != 1 } == true)) }?.let { NextVolumeCard(vm, it, onOpenNext) }
        }
        if (marking && !bars) MarkerBar(vm, Modifier.align(Alignment.BottomCenter))
        peek?.let {
            val top by vm.peekAtTop.collectAsStateWithLifecycle()
            CharacterPeek(it, Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).safeDrawingPadding())
        }
        brightness?.let { BrightnessPill(it, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 48.dp)) }

        AnimatedVisibility(
            visible = bars,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), modifier = Modifier.onSizeChanged { vm.bottomBarPx = it.height; bottomBarHeight = it.height }) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 10.dp, bottom = 4.dp)) {
                    ProgressSection(info, onGoToProgression, onChapter)
                    // PDFs have few tools, so the marker is always at hand there.
                    val tools = s.toolbar.filter { it in available } + listOf(ReaderTool.MARKER).filter { it in available && it !in s.toolbar }
                    if (tools.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            tools.forEach { tool ->
                                val active = (tool == ReaderTool.BOOKMARK && bookmark != null) || (tool == ReaderTool.AUTO_SCROLL && autoScroll) || (tool == ReaderTool.READ_ALOUD && ttsActive)
                                IconButton(onClick = { onTool(tool) }) {
                                    Icon(
                                        tool.icon(bookmark != null, s.scroll),
                                        tool.label,
                                        tint = if (active) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        ReaderSheet.Navigation -> NavigationSheet(vm, onGoTo, onShareNotes, initialTab = 0)
        ReaderSheet.Highlights -> NavigationSheet(vm, onGoTo, onShareNotes, initialTab = 2)
        ReaderSheet.Settings -> TextSheet(vm)
        ReaderSheet.Themes -> ThemesSheet(vm)
        ReaderSheet.Search -> SearchSheet(vm, onSearchResult)
        ReaderSheet.Toolbar -> ToolbarSheet(vm, available)
        ReaderSheet.ReadAloud -> ReadAloudSheet(vm)
        ReaderSheet.Images -> ImagesSheet(vm)
        ReaderSheet.Characters -> CharactersSheet(vm)
        ReaderSheet.None -> Unit
    }
    val openImage by vm.openImage.collectAsStateWithLifecycle()
    openImage?.let { ImageViewer(vm, it, onSaveImage) }
    val character by vm.characterEditor.collectAsStateWithLifecycle()
    character?.let { CharacterDialog(vm, it) }

    editor?.let { HighlightDialog(vm, it) }
    val lookup by vm.lookup.collectAsStateWithLifecycle()
    lookup?.let { DictionarySheet(it, onDismiss = { vm.lookup.value = null }) }
}

/** Long-press a word, then "Define": its meanings, plus shortcuts to translate it or search the web. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DictionarySheet(lookup: Lookup, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(lookup.word, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) }
            when (lookup) {
                is Lookup.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(tr(R.string.looking_up))
                    }
                }
                is Lookup.NotFound -> item { Text(tr(R.string.no_definition), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                is Lookup.Offline -> item { Text(tr(R.string.definition_offline), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                is Lookup.Found -> items(lookup.senses) { sense ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            listOf(sense.partOfSpeech, sense.language).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        sense.definitions.forEachIndexed { i, d ->
                            Text("${i + 1}. $d", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (lookup is Lookup.Found) item {
                Text(tr(R.string.definitions_source), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val intent = android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT)
                            .setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT, lookup.word)
                            .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT_READONLY, true)
                        runCatching { context.startActivity(android.content.Intent.createChooser(intent, tr(R.string.translate))) }
                    }) {
                        Icon(Icons.Default.Translate, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(R.string.translate))
                    }
                    OutlinedButton(onClick = {
                        val intent = android.content.Intent(android.content.Intent.ACTION_WEB_SEARCH)
                            .putExtra(android.app.SearchManager.QUERY, lookup.word)
                        runCatching { context.startActivity(intent) }.onFailure {
                            runCatching {
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://duckduckgo.com/?q=" + android.net.Uri.encode(lookup.word))))
                            }
                        }
                    }) {
                        Icon(Icons.Default.TravelExplore, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(R.string.search_web))
                    }
                }
            }
        }
    }
}

private fun ReaderTool.availableFor(vm: ReaderViewModel) = when (this) {
    ReaderTool.SEARCH -> vm.searchable
    ReaderTool.TEXT, ReaderTool.THEMES, ReaderTool.SCROLL_MODE, ReaderTool.AUTO_SCROLL, ReaderTool.READ_ALOUD, ReaderTool.IMAGES -> vm.isEpub
    ReaderTool.MARKER -> vm.book.format == "pdf"
    else -> true
}

@Composable
private fun TopBar(
    vm: ReaderViewModel,
    s: ReaderSettings,
    available: List<ReaderTool>,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onTool: (ReaderTool) -> Unit,
    onShareNotes: () -> Unit,
    onSaveNotes: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(vm.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                vm.book.author?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (vm.isEpub && ReaderTool.THEMES !in s.toolbar) {
                IconButton(onClick = { onTool(ReaderTool.THEMES) }) { Icon(Icons.Default.Palette, tr(R.string.tool_themes)) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, tr(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    // Tools that aren't on your toolbar
                    available.filter { it !in s.toolbar }.forEach { tool ->
                        DropdownMenuItem(
                            text = { Text(tool.label) },
                            leadingIcon = { Icon(tool.icon(bookmarked, s.scroll), null) },
                            onClick = { menu = false; onTool(tool) },
                        )
                    }
                    if (available.any { it !in s.toolbar }) HorizontalDivider()
                    if (vm.isEpub) {
                        CheckItem(tr(R.string.tap_edges), s.tapToTurn) { vm.updateSettings(s.copy(tapToTurn = it)) }
                    }
                    CheckItem(tr(R.string.volume_keys), s.volumeKeys) { vm.updateSettings(s.copy(volumeKeys = it)) }
                    CheckItem(tr(R.string.page_animation), s.pageAnimation) { vm.updateSettings(s.copy(pageAnimation = it)) }
                    CheckItem(tr(R.string.brightness_swipe), s.brightnessSwipe) { vm.updateSettings(s.copy(brightnessSwipe = it, brightness = if (it) s.brightness else -1f)) }
                    CheckItem(tr(R.string.keep_screen_on), s.keepScreenOn) { vm.updateSettings(s.copy(keepScreenOn = it)) }
                    CheckItem(tr(R.string.reading_footer), s.footer) { vm.updateSettings(s.copy(footer = it)) }
                    if (s.footer) CheckItem(tr(R.string.clock_in_footer), s.clock) { vm.updateSettings(s.copy(clock = it)) }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(tr(R.string.customize_toolbar)) },
                        leadingIcon = { Icon(Icons.Default.Tune, null) },
                        onClick = { menu = false; vm.sheet.value = ReaderSheet.Toolbar },
                    )
                    DropdownMenuItem(
                        text = { Text(tr(R.string.export_highlights)) },
                        leadingIcon = { Icon(Icons.Default.IosShare, null) },
                        onClick = { menu = false; onShareNotes() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr(R.string.save_markdown)) },
                        leadingIcon = { Icon(Icons.Default.Save, null) },
                        onClick = { menu = false; onSaveNotes() },
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckItem(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        trailingIcon = { Checkbox(checked = checked, onCheckedChange = null) },
        onClick = { onChange(!checked) },
    )
}

@Composable
private fun ProgressSection(info: ProgressInfo?, onGoToProgression: (Double) -> Unit, onChapter: (Int) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = info?.bookFraction?.toFloat() ?: 0f
    val shown = dragging ?: fraction
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            Text(info?.chapterTitle ?: "", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val chapterLine = buildList {
                if (info?.pageInChapter != null && info.pagesInChapter != null) {
                    add(tr(R.string.page_in_chapter, info.pageInChapter, info.pagesInChapter))
                    val left = info.pagesLeftInChapter ?: 0
                    add(if (left == 0) tr(R.string.last_page) else tr(R.string.n_left, left))
                }
                info?.minutesLeftChapter?.let { add("~${formatMinutes(it)}") }
            }.joinToString(" · ")
            if (chapterLine.isNotEmpty()) {
                Text(chapterLine, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChapter(-1) }, enabled = info?.hasPrev == true) {
                Icon(Icons.Default.SkipPrevious, tr(R.string.previous_chapter) + (info?.prevChapterTitle?.let { ": $it" } ?: ""))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val tick = MaterialTheme.colorScheme.outline
                Canvas(Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 10.dp)) {
                    info?.chapterStarts?.forEach { p ->
                        val x = size.width * p
                        drawLine(tick, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                    }
                }
                Slider(
                    value = shown,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { onGoToProgression(it.toDouble()) }
                        dragging = null
                    },
                )
            }
            IconButton(onClick = { onChapter(1) }, enabled = info?.hasNext == true) {
                Icon(Icons.Default.SkipNext, tr(R.string.next_chapter) + (info?.nextChapterTitle?.let { ": $it" } ?: ""))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (info?.page != null && info.totalPages != null && dragging == null) tr(R.string.page_n_of, info.page, info.totalPages) else "",
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                modifier = Modifier.weight(1f),
            )
            Text("${(shown * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
            Text(
                info?.minutesLeftBook?.let { tr(R.string.time_left, formatMinutes(it)) } ?: "",
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Slim always-on line under the text: clock, chapter with page in chapter, and overall percent. */
@Composable
private fun ReadingFooter(info: ProgressInfo?, colors: ReaderColors, clock: Boolean, modifier: Modifier) {
    info ?: return
    val color = Color(colors.foreground).copy(alpha = 0.6f)
    val time by produceState(now()) {
        while (true) {
            value = now()
            delay(15_000)
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (colors.texture == null) Color(colors.background) else Color.Transparent)
            .navigationBarsPadding()
            .height(26.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.labelSmall
        Box(Modifier.weight(1f)) {
            if (clock) Text(time, color = color, style = style)
        }
        val inChapter = if (info.pageInChapter != null && info.pagesInChapter != null) " (${info.pageInChapter}/${info.pagesInChapter})" else ""
        Text(
            (info.chapterTitle ?: "") + inChapter,
            color = color,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(3f),
        )
        Text("%.1f%%".format(info.bookFraction * 100), color = color, style = style, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

private fun now(): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())

/** Floating pill while auto scroll runs: pause, speed, stop. */
@Composable
private fun AutoScrollControl(vm: ReaderViewModel, modifier: Modifier) {
    val paused by vm.autoScrollPaused.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    Surface(shape = RoundedCornerShape(50), tonalElevation = 6.dp, shadowElevation = 8.dp, modifier = modifier.alpha(0.92f)) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.autoScrollPaused.value = !paused }) {
                Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (paused) tr(R.string.resume) else tr(R.string.pause))
            }
            IconButton(onClick = { vm.updateSettings(s.copy(autoScrollSpeed = (s.autoScrollSpeed - 1).coerceAtLeast(1))) }) {
                Icon(Icons.Default.Remove, tr(R.string.slower))
            }
            Text(tr(R.string.speed_n, s.autoScrollSpeed), style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = { vm.updateSettings(s.copy(autoScrollSpeed = (s.autoScrollSpeed + 1).coerceAtMost(10))) }) {
                Icon(Icons.Default.Add, tr(R.string.faster))
            }
            IconButton(onClick = vm::toggleAutoScroll) { Icon(Icons.Default.Close, tr(R.string.stop_auto_scroll)) }
        }
    }
}


// ---------------- Reading themes ----------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ThemesSheet(vm: ReaderViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val custom by vm.customThemes.collectAsStateWithLifecycle()
    val bookTheme by vm.bookThemeId.collectAsStateWithLifecycle()
    var thisBook by remember { mutableStateOf(bookTheme != null) }
    var editing by remember { mutableStateOf<ReaderColors?>(null) }
    val auto = s.nightMode != NightMode.OFF && !thisBook
    // Start with the theme that's showing now.
    val night by vm.night.collectAsStateWithLifecycle()
    var nightSlot by remember(night) { mutableStateOf(night) }
    val selectedId = when {
        thisBook -> bookTheme ?: s.themeId
        auto && nightSlot -> s.nightThemeId
        else -> s.themeId
    }
    val pick: (String) -> Unit = { id -> if (auto && nightSlot) vm.pickNightTheme(id) else vm.pickTheme(id, thisBook) }
    var textured by remember { mutableStateOf(vm.colors.value.texture != null) }

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(tr(R.string.tool_themes), style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !thisBook, onClick = { thisBook = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr(R.string.all_books)) }
                SegmentedButton(selected = thisBook, onClick = { thisBook = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr(R.string.this_book)) }
            }
            if (thisBook && bookTheme != null) {
                TextButton(onClick = { vm.pickTheme(s.themeId, thisBookOnly = false); thisBook = false }, contentPadding = PaddingValues(0.dp)) {
                    Text(tr(R.string.use_all_books_theme))
                }
            }

            if (!thisBook) NightSection(vm)
            if (auto) {
                Label(tr(R.string.choose_theme_for))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = !nightSlot, onClick = { nightSlot = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr(R.string.day)) }
                    SegmentedButton(selected = nightSlot, onClick = { nightSlot = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr(R.string.night)) }
                }
            }

            PrimaryTabRow(selectedTabIndex = if (textured) 1 else 0) {
                Tab(!textured, onClick = { textured = false }, text = { Text(tr(R.string.solid_colors)) })
                Tab(textured, onClick = { textured = true }, text = { Text(tr(R.string.textured)) })
            }
            if (textured) {
                SliderSetting(tr(R.string.texture_strength), s.textureStrength.toDouble(), 0.1..1.0, "${(s.textureStrength * 100).roundToInt()}%") {
                    vm.updateSettings(vm.settings.value.copy(textureStrength = it.toFloat()))
                }
            }
            Label(tr(R.string.presets))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                (if (textured) ReaderThemes.textured else ReaderThemes.presets).forEach { t ->
                    ThemeSwatch(t, t.id == selectedId, s.textureStrength, onClick = { pick(t.id) })
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(tr(R.string.my_themes))
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    val base = vm.colors.value
                    editing = ReaderColors("custom-" + UUID.randomUUID(), tr(R.string.my_theme), base.background, base.foreground, base.texture)
                }) { Icon(Icons.Default.Add, tr(R.string.new_theme)) }
            }
            if (custom.isEmpty()) {
                Text(tr(R.string.make_own_theme), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    custom.forEach { t ->
                        ThemeSwatch(t, t.id == selectedId, s.textureStrength, onClick = { pick(t.id) }, onLongClick = { editing = t })
                    }
                }
                Text(tr(R.string.long_press_theme), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    editing?.let { t ->
        ThemeEditorDialog(
            initial = t,
            isNew = custom.none { it.id == t.id },
            onSave = { vm.saveCustomTheme(it); pick(it.id); editing = null },
            onDelete = { vm.deleteCustomTheme(t.id); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThemeSwatch(t: ReaderColors, selected: Boolean, strength: Float, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
        Box(
            Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(Color(t.background))
                .then(if (t.texture != null) Modifier.background(textureBrush(t.texture), alpha = strength) else Modifier)
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape,
                )
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            Text("Aa", color = Color(t.foreground), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Text(
            t.name,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private val PageSwatches = listOf(
    0xFFFFFFFF, 0xFFFBF7EE, 0xFFF4ECD8, 0xFFE9D8BC, 0xFFE3EDDD, 0xFFDDE7F0, 0xFFEDE3F0,
    0xFF383D49, 0xFF2B2B2B, 0xFF1E1E1E, 0xFF14181F, 0xFF1B2A22, 0xFF2A1F1A, 0xFF000000,
)
private val TextSwatches = listOf(
    0xFF000000, 0xFF1A1A1A, 0xFF2B2620, 0xFF5B4636, 0xFF25342A, 0xFF1F2A44, 0xFF4A3A55,
    0xFFFFFFFF, 0xFFE2E4EA, 0xFFDDDDDD, 0xFFC8C8C8, 0xFFE8D9B5, 0xFFB8D8C0, 0xFF9DB7D9,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeEditorDialog(
    initial: ReaderColors,
    isNew: Boolean,
    onSave: (ReaderColors) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var bg by remember { mutableLongStateOf(initial.background) }
    var fg by remember { mutableLongStateOf(initial.foreground) }
    var texture by remember { mutableStateOf(initial.texture) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) tr(R.string.new_theme) else tr(R.string.edit_theme)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Live preview
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(bg))
                    .then(if (texture != null) Modifier.background(textureBrush(texture!!), alpha = 0.6f) else Modifier).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(14.dp)) {
                    Text(tr(R.string.theme_preview_text), color = Color(fg), style = MaterialTheme.typography.bodyLarge)
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ColorPicker(tr(R.string.page_color), bg, PageSwatches) { bg = it }
                ColorPicker(tr(R.string.text_color), fg, TextSwatches) { fg = it }
                Label(tr(R.string.texture))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = texture == null, onClick = { texture = null }, label = { Text(tr(R.string.none)) })
                    PageTexture.entries.forEach { tx ->
                        FilterChip(selected = texture == tx, onClick = { texture = tx }, label = { Text(tx.label) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(name = name.ifBlank { tr(R.string.my_theme) }, background = bg, foreground = fg, texture = texture)) }) { Text(tr(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text(tr(R.string.delete)) }
                TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(title: String, value: Long, swatches: List<Long>, onChange: (Long) -> Unit) {
    var hex by remember(value) { mutableStateOf("%06X".format(value and 0xFFFFFF)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            swatches.forEach { c ->
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .border(if ((c and 0xFFFFFF) == (value and 0xFFFFFF)) 3.dp else 1.dp, if ((c and 0xFFFFFF) == (value and 0xFFFFFF)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable { onChange(c) },
                )
            }
        }
        OutlinedTextField(
            value = hex,
            onValueChange = { v ->
                hex = v.removePrefix("#").take(6).uppercase()
                if (hex.length == 6) hex.toLongOrNull(16)?.let { onChange(0xFF000000 or it) }
            },
            prefix = { Text("#") },
            label = { Text(title) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------- Text & layout ----------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TextSheet(vm: ReaderViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val update = vm::updateSettings

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(tr(R.string.tool_text), style = MaterialTheme.typography.titleLarge)

            Label(tr(R.string.reading_mode))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !s.scroll, onClick = { update(s.copy(scroll = false)) }, shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Default.AutoStories, null, Modifier.size(18.dp)) }) { Text(tr(R.string.pages)) }
                SegmentedButton(selected = s.scroll, onClick = { update(s.copy(scroll = true)) }, shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Default.SwapVert, null, Modifier.size(18.dp)) }) { Text(tr(R.string.scrolling)) }
            }
            if (s.scroll) {
                SwitchSetting(tr(R.string.seamless), tr(R.string.seamless_desc), s.seamless) { update(s.copy(seamless = it)) }
                if (!s.seamless) Text(tr(R.string.keep_scrolling_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Label(tr(R.string.font))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { f ->
                    FilterChip(
                        selected = s.font == f && s.customFont == null,
                        onClick = { update(s.copy(font = f, customFont = null)) },
                        label = { Text(f.label) },
                        leadingIcon = if (s.font == f && s.customFont == null) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                    )
                }
            }

            MyFontsSection(vm)

            SliderSetting(tr(R.string.text_size), s.fontSize, 0.6..2.5, "${(s.fontSize * 100).roundToInt()}%") { update(s.copy(fontSize = it)) }

            SwitchSetting(tr(R.string.original_layout), tr(R.string.original_layout_desc), s.publisherStyles) {
                update(s.copy(publisherStyles = it))
            }
            if (!s.publisherStyles) {
                SliderSetting(tr(R.string.line_spacing), s.lineHeight, 1.0..2.2, "%.1f".format(s.lineHeight)) { update(s.copy(lineHeight = it)) }
                SliderSetting(tr(R.string.margins), s.pageMargins, 0.5..2.5, "%.1f×".format(s.pageMargins)) { update(s.copy(pageMargins = it)) }
                SwitchSetting(tr(R.string.justify_text), null, s.justify) { update(s.copy(justify = it)) }
            }
        }
    }
}

// ---------------- Search ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSheet(vm: ReaderViewModel, onResult: (Locator) -> Unit) {
    val savedQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val busy by vm.searchBusy.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf(savedQuery) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (savedQuery.isEmpty()) focus.requestFocus() }

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(tr(R.string.search_this_book)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (text.isNotEmpty()) IconButton(onClick = { text = ""; vm.search("") }) { Icon(Icons.Default.Close, tr(R.string.clear)) }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search(text.trim()) }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
            )
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                val label = when {
                    savedQuery.isBlank() -> tr(R.string.search_hint)
                    busy -> tr(R.string.searching_n, results.size)
                    results.isEmpty() -> tr(R.string.no_results_for, savedQuery)
                    results.size >= 500 -> tr(R.string.results_500)
                    else -> trp(R.plurals.n_results, results.size)
                }
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn {
                items(results) { loc ->
                    val t = loc.text
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onResult(loc) }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                    ) {
                        loc.title?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            buildAnnotatedString {
                                append("…" + (t.before ?: "").takeLast(60).trimStart())
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = MaterialTheme.colorScheme.primaryContainer)) { append(t.highlight ?: "") }
                                append((t.after ?: "").take(80).trimEnd() + "…")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

// ---------------- Toolbar ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarSheet(vm: ReaderViewModel, available: List<ReaderTool>) {
    val s by vm.settings.collectAsStateWithLifecycle()
    // All tools in one list: the ones on your toolbar first (in your order), then the rest.
    val list = remember { (s.toolbar.filter { it in available } + available.filter { it !in s.toolbar }).toMutableStateList() }
    var onBar by remember { mutableStateOf(s.toolbar.filter { it in available }.toSet()) }
    fun save() = vm.updateSettings(vm.settings.value.copy(toolbar = list.filter { it in onBar }))

    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val fromIdx = from.index - 1
        val toIdx = to.index - 1
        if (fromIdx in list.indices && toIdx in list.indices) list.add(toIdx, list.removeAt(fromIdx))
    }

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(tr(R.string.customize_toolbar), style = MaterialTheme.typography.titleLarge)
                    Text(
                        tr(R.string.toolbar_hint, MAX_TOOLBAR),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            items(list, key = { it.name }) { tool ->
                ReorderableItem(reorder, key = tool.name) { dragging ->
                    Surface(tonalElevation = if (dragging) 6.dp else 0.dp, shadowElevation = if (dragging) 6.dp else 0.dp) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            val checked = tool in onBar
                            Checkbox(
                                checked = checked,
                                enabled = checked || onBar.size < MAX_TOOLBAR,
                                onCheckedChange = { on -> onBar = if (on) onBar + tool else onBar - tool; save() },
                            )
                            Icon(tool.icon(), null, Modifier.padding(horizontal = 8.dp))
                            Text(tool.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(onDragStopped = { save() }),
                            ) { Icon(Icons.Default.DragHandle, tr(R.string.drag_to_reorder)) }
                        }
                    }
                }
            }
        }
    }
}

/** Shown while you pull past the end (or start) of a chapter in scroll mode. */
@Composable
private fun ChapterPullIndicator(pull: Float, info: ProgressInfo?, modifier: Modifier) {
    val next = pull > 0
    val ready = kotlin.math.abs(pull) >= 1f
    val title = if (next) info?.nextChapterTitle else info?.prevChapterTitle
    Surface(
        shape = RoundedCornerShape(50),
        color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier.padding(24.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                progress = { kotlin.math.abs(pull) },
                strokeWidth = 3.dp,
                color = if (ready) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    when {
                        ready && next -> tr(R.string.release_next)
                        ready -> tr(R.string.release_prev)
                        next -> tr(R.string.scroll_next)
                        else -> tr(R.string.scroll_prev)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (ready) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                )
                title?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (ready) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavigationSheet(vm: ReaderViewModel, onGoTo: (Locator) -> Unit, onShareNotes: () -> Unit, initialTab: Int) {
    val highlights by vm.highlights.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(initialTab) }

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(tab == 0, onClick = { tab = 0 }, text = { Text(tr(R.string.tool_contents)) })
            Tab(tab == 1, onClick = { tab = 1 }, text = { Text(tr(R.string.bookmarks_n, bookmarks.size)) })
            Tab(tab == 2, onClick = { tab = 2 }, text = { Text(tr(R.string.highlights_n, highlights.size)) })
        }
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.75f)) {
            when (tab) {
                0 -> TocList(vm, onGoTo)
                1 -> BookmarkList(bookmarks, onGoTo, vm::deleteBookmark)
                2 -> HighlightList(highlights, onGoTo, onEdit = { vm.editHighlight(it.id) }, onShare = onShareNotes)
            }
        }
    }
}

@Composable
private fun TocList(vm: ReaderViewModel, onGoTo: (Locator) -> Unit) {
    if (vm.toc.isEmpty()) return EmptyHint(tr(R.string.no_toc))
    val loc = vm.locator.collectAsStateWithLifecycle().value
    val current = remember(loc?.href) { vm.tocIndexOf(loc) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0))
    LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        itemsIndexed(vm.toc) { i, entry ->
            val isCurrent = i == current
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .then(if (isCurrent) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                    .clickable { vm.publication.locatorFromLink(entry.link)?.let(onGoTo) }
                    .padding(start = (16 + entry.depth * 16).dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun BookmarkList(bookmarks: List<Bookmark>, onGoTo: (Locator) -> Unit, onDelete: (Bookmark) -> Unit) {
    if (bookmarks.isEmpty()) return EmptyHint(tr(R.string.no_bookmarks))
    LazyColumn {
        items(bookmarks, key = { it.id }) { b ->
            Row(
                Modifier.fillMaxWidth().clickable { b.locatorJson.toLocator()?.let(onGoTo) }.padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(b.chapter ?: tr(R.string.bookmark), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${(b.progression * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDelete(b) }) { Icon(Icons.Default.Delete, tr(R.string.delete_bookmark)) }
            }
        }
    }
}

@Composable
private fun HighlightList(highlights: List<Highlight>, onGoTo: (Locator) -> Unit, onEdit: (Highlight) -> Unit, onShare: () -> Unit) {
    if (highlights.isEmpty()) return EmptyHint(tr(R.string.no_highlights))
    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onShare) {
                    Icon(Icons.Default.IosShare, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr(R.string.export_markdown))
                }
            }
        }
        items(highlights, key = { it.id }) { h ->
            Row(
                Modifier.fillMaxWidth().clickable { h.locatorJson.toLocator()?.let(onGoTo) }.padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                Box(Modifier.width(4.dp).height(48.dp).clip(RoundedCornerShape(2.dp)).background(Color(h.color)))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(h.text, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    h.note?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    }
                    Text(
                        listOfNotNull(h.chapter, "${(h.progression * 100).roundToInt()}%").joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                TextButton(onClick = { onEdit(h) }) { Text(tr(R.string.edit)) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp))
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge)

/** A slider that applies its value when released, so the book doesn't re-layout on every tiny drag. */
@Composable
private fun SliderSetting(title: String, value: Double, range: ClosedFloatingPointRange<Double>, valueLabel: String, onChange: (Double) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Row {
            Label(title)
            Spacer(Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = dragging ?: current,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { current = it; onChange(((it * 20).roundToInt() / 20.0)) }
                dragging = null
            },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
        )
    }
}

@Composable
private fun SwitchSetting(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HighlightDialog(vm: ReaderViewModel, editor: HighlightEditor) {
    var color by remember(editor) { mutableIntStateOf(editor.existing?.color ?: HighlightColors.first()) }
    var note by remember(editor) { mutableStateOf(editor.existing?.note.orEmpty()) }
    val close = { vm.highlightEditor.value = null }

    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (editor.existing == null) tr(R.string.new_note) else tr(R.string.highlight)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "“${editor.text.trim()}”",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighlightColors.forEach { c ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(if (c == color) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { color = c },
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(tr(R.string.note)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val existing = editor.existing
                if (existing == null) vm.addHighlight(editor.locator, color, note)
                else vm.updateHighlight(existing.copy(color = color, note = note.takeIf { it.isNotBlank() }))
                close()
            }) { Text(tr(R.string.save)) }
        },
        dismissButton = {
            Row {
                editor.existing?.let { h ->
                    TextButton(onClick = { vm.deleteHighlight(h); close() }) { Text(tr(R.string.delete)) }
                }
                TextButton(onClick = close) { Text(tr(R.string.cancel)) }
            }
        },
    )
}

// ---------------- Textures and read aloud ----------------

@Composable
private fun textureBrush(texture: PageTexture): ShaderBrush {
    val img = remember(texture) { TextureFactory.tile(texture).asImageBitmap() }
    return remember(img) { ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated)) }
}

/** Floating controls while reading aloud. */
@Composable
private fun ReadAloudControl(vm: ReaderViewModel, modifier: Modifier) {
    val playing by vm.ttsPlaying.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    Surface(shape = RoundedCornerShape(50), tonalElevation = 6.dp, shadowElevation = 8.dp, modifier = modifier) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.ttsSkip(-1) }) { Icon(Icons.Default.FastRewind, tr(R.string.prev_sentence)) }
            FilledIconButton(onClick = vm::toggleTtsPlay) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) tr(R.string.pause) else tr(R.string.play))
            }
            IconButton(onClick = { vm.ttsSkip(1) }) { Icon(Icons.Default.FastForward, tr(R.string.next_sentence)) }
            TextButton(onClick = { vm.sheet.value = ReaderSheet.ReadAloud }) { Text("%.2gx".format(s.ttsSpeed).replace(Regex("[.,]0x$"), "x")) }
            sleepLabel(vm)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = vm::stopTts) { Icon(Icons.Default.Close, tr(R.string.stop_reading_aloud)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadAloudSheet(vm: ReaderViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val voices by vm.ttsVoices.collectAsStateWithLifecycle()
    val bookLang = vm.publication.metadata.languages.firstOrNull()?.substringBefore('-')?.lowercase()
    var showAll by remember { mutableStateOf(false) }
    val shown = if (showAll || bookLang == null) voices else voices.filter { it.language.code.substringBefore('-').lowercase() == bookLang }.ifEmpty { voices }

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(tr(R.string.tool_read_aloud), style = MaterialTheme.typography.titleLarge)
                    SliderSetting(tr(R.string.speed), s.ttsSpeed, 0.5..2.5, "%.2fx".format(s.ttsSpeed)) { vm.updateSettings(vm.settings.value.copy(ttsSpeed = it)) }
                    SliderSetting(tr(R.string.pitch), s.ttsPitch, 0.5..1.5, "%.2f".format(s.ttsPitch)) { vm.updateSettings(vm.settings.value.copy(ttsPitch = it)) }
                    SleepTimerSection(vm)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(tr(R.string.voice))
                        Spacer(Modifier.weight(1f))
                        if (bookLang != null) TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) tr(R.string.book_language_only) else tr(R.string.all_languages)) }
                    }
                }
            }
            item {
                VoiceRow(tr(R.string.system_default), null, s.ttsVoice == null) { vm.updateSettings(vm.settings.value.copy(ttsVoice = null)) }
            }
            items(shown, key = { it.id.value }) { v ->
                val key = "${v.language.code}|${v.id.value}"
                val detail = listOfNotNull(
                    java.util.Locale.forLanguageTag(v.language.code).displayName,
                    tr(R.string.voice_quality, qualityLabel(v.quality.name)),
                    if (v.requiresNetwork) tr(R.string.needs_internet) else null,
                ).joinToString(" · ")
                VoiceRow(v.id.value, detail, s.ttsVoice == key) { vm.updateSettings(vm.settings.value.copy(ttsVoice = key)) }
            }
            item {
                Text(
                    tr(R.string.voices_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp, 12.dp),
                )
            }
        }
    }
}

@Composable
private fun VoiceRow(name: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 4.dp)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private fun qualityLabel(name: String): String = when (name.lowercase()) {
    "lowest", "very_low" -> tr(R.string.quality_very_low)
    "low" -> tr(R.string.quality_low)
    "high" -> tr(R.string.quality_high)
    "highest", "very_high" -> tr(R.string.quality_very_high)
    else -> tr(R.string.quality_normal)
}
