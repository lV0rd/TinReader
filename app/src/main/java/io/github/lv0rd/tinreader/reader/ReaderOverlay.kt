package io.github.lv0rd.tinreader.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lv0rd.tinreader.data.Bookmark
import io.github.lv0rd.tinreader.data.Highlight
import org.readium.r2.shared.publication.Locator
import kotlin.math.roundToInt

@Composable
fun ReaderOverlay(
    vm: ReaderViewModel,
    onBack: () -> Unit,
    onGoTo: (Locator) -> Unit,
    onGoToProgression: (Double) -> Unit,
    onShareNotes: () -> Unit,
    onChapter: (Int) -> Unit,
) {
    val bars by vm.barsVisible.collectAsStateWithLifecycle()
    val info by vm.progress.collectAsStateWithLifecycle()
    val pull by vm.chapterPull.collectAsStateWithLifecycle()
    val readerSettings by vm.settings.collectAsStateWithLifecycle()
    val sheet by vm.sheet.collectAsStateWithLifecycle()
    val locator by vm.locator.collectAsStateWithLifecycle()
    val bookmark by vm.currentBookmark.collectAsStateWithLifecycle()
    val editor by vm.highlightEditor.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        if (readerSettings.footer && !bars) {
            ReadingFooter(info, readerSettings.theme, Modifier.align(Alignment.BottomCenter))
        }
        if (pull != 0f) {
            ChapterPullIndicator(pull, info, Modifier.align(if (pull > 0) Alignment.BottomCenter else Alignment.TopCenter))
        }
        AnimatedVisibility(
            visible = bars,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(vm.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        vm.book.author?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    IconButton(onClick = vm::toggleBookmark) {
                        Icon(if (bookmark != null) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Bookmark")
                    }
                    IconButton(onClick = { vm.sheet.value = ReaderSheet.Navigation }) {
                        Icon(Icons.AutoMirrored.Filled.List, "Contents, bookmarks and highlights")
                    }
                    if (vm.isEpub) {
                        IconButton(onClick = { vm.sheet.value = ReaderSheet.Settings }) {
                            Icon(Icons.Default.TextFields, "Reading settings")
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = bars,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            BottomBar(info, onGoToProgression, onChapter)
        }
    }

    when (sheet) {
        ReaderSheet.Navigation -> NavigationSheet(vm, onGoTo, onShareNotes)
        ReaderSheet.Settings -> SettingsSheet(vm)
        ReaderSheet.None -> Unit
    }

    editor?.let { HighlightDialog(vm, it) }
}

@Composable
private fun BottomBar(info: ProgressInfo?, onGoToProgression: (Double) -> Unit, onChapter: (Int) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = info?.bookFraction?.toFloat() ?: 0f
    val shown = dragging ?: fraction
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Chapter name and where you are in it
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text(
                    info?.chapterTitle ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val chapterLine = buildList {
                    if (info?.pageInChapter != null && info.pagesInChapter != null) {
                        add("Page ${info.pageInChapter} of ${info.pagesInChapter} in chapter")
                        val left = info.pagesLeftInChapter ?: 0
                        add(if (left == 0) "last page" else "$left left")
                    }
                    info?.minutesLeftChapter?.let { add("~${formatMinutes(it)}") }
                }.joinToString(" · ")
                if (chapterLine.isNotEmpty()) {
                    Text(chapterLine, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onChapter(-1) }, enabled = info?.hasPrev == true) {
                    Icon(Icons.Default.SkipPrevious, "Previous chapter${info?.prevChapterTitle?.let { ": $it" } ?: ""}")
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // Chapter marks behind the slider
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
                    Icon(Icons.Default.SkipNext, "Next chapter${info?.nextChapterTitle?.let { ": $it" } ?: ""}")
                }
            }

            // Whole-book numbers
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (info?.page != null && info.totalPages != null && dragging == null) "Page ${info.page} of ${info.totalPages}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
                Text("${(shown * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Text(
                    info?.minutesLeftBook?.let { "~${formatMinutes(it)} left" } ?: "",
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Slim always-on line under the text: chapter, pages left in it, and overall percent. */
@Composable
private fun ReadingFooter(info: ProgressInfo?, theme: ReaderTheme, modifier: Modifier) {
    info ?: return
    val color = Color(theme.foreground).copy(alpha = 0.6f)
    Row(
        modifier
            .fillMaxWidth()
            .background(Color(theme.background))
            .navigationBarsPadding()
            .height(26.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            info.chapterTitle ?: "",
            color = color,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val middle = info.pagesLeftInChapter?.let { if (it == 0) "Last page of chapter" else "$it page${if (it == 1) "" else "s"} left in chapter" }
            ?: info.page?.let { p -> info.totalPages?.let { "Page $p of $it" } }
        middle?.let {
            Text(it, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp))
        }
        Text("${(info.bookFraction * 100).roundToInt()}%", color = color, style = MaterialTheme.typography.labelSmall)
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
                        ready && next -> "Release for next chapter"
                        ready -> "Release for previous chapter"
                        next -> "Keep scrolling for next chapter"
                        else -> "Keep scrolling for previous chapter"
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
private fun NavigationSheet(vm: ReaderViewModel, onGoTo: (Locator) -> Unit, onShareNotes: () -> Unit) {
    val highlights by vm.highlights.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Contents") })
            Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Bookmarks (${bookmarks.size})") })
            Tab(tab == 2, onClick = { tab = 2 }, text = { Text("Highlights (${highlights.size})") })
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
    if (vm.toc.isEmpty()) return EmptyHint("This book has no table of contents.")
    val current = vm.locator.collectAsStateWithLifecycle().value?.href?.toString()?.substringBefore('#')
    LazyColumn {
        items(vm.toc) { entry ->
            val isCurrent = current != null && entry.link.href.toString().substringBefore('#') == current
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.publication.locatorFromLink(entry.link)?.let(onGoTo) }
                    .padding(start = (24 + entry.depth * 16).dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun BookmarkList(bookmarks: List<Bookmark>, onGoTo: (Locator) -> Unit, onDelete: (Bookmark) -> Unit) {
    if (bookmarks.isEmpty()) return EmptyHint("No bookmarks yet. Tap the bookmark icon on any page.")
    LazyColumn {
        items(bookmarks, key = { it.id }) { b ->
            Row(
                Modifier.fillMaxWidth().clickable { b.locatorJson.toLocator()?.let(onGoTo) }.padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(b.chapter ?: "Bookmark", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${(b.progression * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDelete(b) }) { Icon(Icons.Default.Delete, "Delete bookmark") }
            }
        }
    }
}

@Composable
private fun HighlightList(highlights: List<Highlight>, onGoTo: (Locator) -> Unit, onEdit: (Highlight) -> Unit, onShare: () -> Unit) {
    if (highlights.isEmpty()) return EmptyHint("No highlights yet. Select text and choose Highlight or Note.")
    LazyColumn {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onShare) {
                    Icon(Icons.Default.IosShare, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export as Markdown")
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
                TextButton(onClick = { onEdit(h) }) { Text("Edit") }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsSheet(vm: ReaderViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val update = vm::updateSettings

    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Reading settings", style = MaterialTheme.typography.titleLarge)

            Label("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ReaderTheme.entries.forEach { t ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color(t.background))
                                .border(
                                    if (s.theme == t) 3.dp else 1.dp,
                                    if (s.theme == t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    CircleShape,
                                )
                                .clickable { update(s.copy(theme = t)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Aa", color = Color(t.foreground), style = MaterialTheme.typography.titleMedium)
                        }
                        Text(t.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }

            Label("Font")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { f ->
                    FilterChip(
                        selected = s.font == f,
                        onClick = { update(s.copy(font = f)) },
                        label = { Text(f.label) },
                        leadingIcon = if (s.font == f) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                    )
                }
            }

            SliderSetting("Text size", s.fontSize, 0.6..2.5, "${(s.fontSize * 100).roundToInt()}%") {
                update(s.copy(fontSize = it))
            }

            SwitchSetting(
                "Book's original layout",
                "Turn off to control line spacing and margins yourself",
                s.publisherStyles,
            ) { update(s.copy(publisherStyles = it)) }

            if (!s.publisherStyles) {
                SliderSetting("Line spacing", s.lineHeight, 1.0..2.2, "%.1f".format(s.lineHeight)) {
                    update(s.copy(lineHeight = it))
                }
                SliderSetting("Margins", s.pageMargins, 0.5..2.5, "%.1f×".format(s.pageMargins)) {
                    update(s.copy(pageMargins = it))
                }
                SwitchSetting("Justify text", null, s.justify) { update(s.copy(justify = it)) }
            }

            HorizontalDivider()
            SwitchSetting("Continuous scrolling", "Scroll instead of turning pages. Keep scrolling at the end of a chapter to go on to the next", s.scroll) { update(s.copy(scroll = it)) }
            SwitchSetting("Volume keys turn pages", null, s.volumeKeys) { update(s.copy(volumeKeys = it)) }
            SwitchSetting("Keep screen on while reading", null, s.keepScreenOn) { update(s.copy(keepScreenOn = it)) }
            SwitchSetting("Reading footer", "Chapter, pages left and progress under the text", s.footer) { update(s.copy(footer = it)) }
        }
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
        title = { Text(if (editor.existing == null) "New note" else "Highlight") },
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
                    label = { Text("Note") },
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
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                editor.existing?.let { h ->
                    TextButton(onClick = { vm.deleteHighlight(h); close() }) { Text("Delete") }
                }
                TextButton(onClick = close) { Text("Cancel") }
            }
        },
    )
}
