package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.data.CharacterNote
import io.github.lv0rd.tinreader.ui.tr

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import org.readium.r2.shared.publication.Link
import java.io.File
import kotlin.math.roundToInt

// ---------------- Pictures ----------------

@Composable
private fun rememberPicture(images: BookImages, link: Link, max: Int) =
    produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, link, max) { value = images.bitmap(link, max)?.asImageBitmap() }

/** Every picture in the book. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagesSheet(vm: ReaderViewModel) {
    val images = vm.images
    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Text(tr(R.string.tool_images) + "  ${images.links.size}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (images.links.isEmpty()) {
                Text(tr(R.string.no_images), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            LazyVerticalGrid(
                GridCells.Adaptive(104.dp),
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(images.links.size) { i ->
                    val bmp by rememberPicture(images, images.links[i], 320)
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { vm.sheet.value = ReaderSheet.None; vm.barsVisible.value = false; vm.openImage.value = i },
                    ) {
                        bmp?.let { Image(it, tr(R.string.image_n, i + 1), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }
}

/** One picture full screen. Pinch or double-tap to zoom, swipe for the next one. */
@Composable
fun ImageViewer(vm: ReaderViewModel, first: Int, onSave: (Link) -> Unit) {
    val images = vm.images
    val close = { vm.openImage.value = null }
    BackHandler(onBack = close)
    val pager = rememberPagerState(first.coerceIn(0, (images.links.size - 1).coerceAtLeast(0))) { images.links.size }
    var zoomed by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize(), key = { images.links[it].url().toString() }) { page ->
            val bmp by rememberPicture(images, images.links[page], 3000)
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            fun move(to: Offset) {
                val x = size.width * (scale - 1f) / 2f
                val y = size.height * (scale - 1f) / 2f
                offset = Offset(to.x.coerceIn(-x, x), to.y.coerceIn(-y, y))
                if (page == pager.currentPage) zoomed = scale > 1.01f
            }
            LaunchedEffect(pager.settledPage) { if (pager.settledPage != page) { scale = 1f; offset = Offset.Zero } else zoomed = scale > 1.01f }
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { size = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { controls = !controls },
                            onDoubleTap = { at ->
                                if (scale > 1.01f) { scale = 1f; move(Offset.Zero) }
                                else { scale = 2.5f; move((Offset(size.width / 2f, size.height / 2f) - at) * 1.5f) }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val e = awaitPointerEvent()
                                if (e.changes.count { it.pressed } > 1 || scale > 1.01f) {
                                    scale = (scale * e.calculateZoom()).coerceIn(1f, 6f)
                                    move(offset + e.calculatePan())
                                    e.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (e.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val shown = bmp
                if (shown == null) CircularProgressIndicator(color = Color.White)
                else Image(
                    shown, tr(R.string.image_n, page + 1), contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                )
            }
        }
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = close) { Icon(Icons.Default.Close, tr(R.string.close), tint = Color.White) }
                Text("${pager.currentPage + 1} / ${images.links.size}", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconButton(onClick = { images.links.getOrNull(pager.currentPage)?.let(onSave) }) { Icon(Icons.Default.Download, tr(R.string.save_image), tint = Color.White) }
            }
        }
    }
}

// ---------------- Characters ----------------

/** Your who's who, shared by all volumes of a series. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharactersSheet(vm: ReaderViewModel) {
    val list by vm.characters.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = { vm.sheet.value = ReaderSheet.None }) {
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item {
                Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.tool_characters), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.characterEditor.value = CharacterEditor(null, "") }) { Icon(Icons.Default.Add, tr(R.string.new_character)) }
                }
                Text(
                    tr(if (vm.book.seriesId != null) R.string.characters_hint_series else R.string.characters_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp, 4.dp, 24.dp, 12.dp),
                )
            }
            items(list, key = { it.id }) { c ->
                Column(Modifier.fillMaxWidth().clickable { vm.characterEditor.value = CharacterEditor(c, c.name) }.padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                    if (c.note.isNotBlank()) Text(c.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun CharacterDialog(vm: ReaderViewModel, editor: CharacterEditor) {
    var name by remember(editor) { mutableStateOf(editor.existing?.name ?: editor.name) }
    var note by remember(editor) { mutableStateOf(editor.existing?.note.orEmpty()) }
    val close = { vm.characterEditor.value = null }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(tr(if (editor.existing == null) R.string.new_character else R.string.character)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(tr(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text(tr(R.string.who_are_they)) }, minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.saveCharacter(editor.existing, name, note); close() }) { Text(tr(R.string.save)) } },
        dismissButton = {
            Row {
                editor.existing?.let { c -> TextButton(onClick = { vm.deleteCharacter(c); close() }) { Text(tr(R.string.delete)) } }
                TextButton(onClick = close) { Text(tr(R.string.cancel)) }
            }
        },
    )
}

@Composable
fun CharacterPeek(note: CharacterNote, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer, shadowElevation = 8.dp, modifier = modifier.padding(20.dp).widthIn(max = 480.dp)) {
        Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(note.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (note.note.isNotBlank()) Text(note.note, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------- Small floating things ----------------

@Composable
fun JumpBackPill(vm: ReaderViewModel, onGo: () -> Unit, modifier: Modifier = Modifier) {
    val origin by vm.jumpOrigin.collectAsStateWithLifecycle()
    val here by vm.locator.collectAsStateWithLifecycle()
    val from = origin ?: return
    // Hidden while you're still (or again) at the place it leads to.
    val a = from.locations.totalProgression ?: 0.0
    val b = here?.locations?.totalProgression ?: 0.0
    if (from.href == here?.href && kotlin.math.abs(a - b) < 0.002) return
    val page = from.locations.position
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clickable(onClick = onGo).padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (page != null) tr(R.string.back_to_page, page) else tr(R.string.back_to_place), style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = { vm.jumpOrigin.value = null }, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Close, tr(R.string.dismiss), Modifier.size(16.dp)) }
        }
    }
}

/** At the end of a volume: the next one in your series. */
@Composable
fun NextVolumeCard(vm: ReaderViewModel, next: Book, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer, shadowElevation = 8.dp, modifier = modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            next.coverPath?.let { AsyncImage(File(it), null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(6.dp))) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(tr(R.string.next_in_series), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(next.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = onOpen) { Text(tr(R.string.read)) }
            IconButton(onClick = { vm.nextDismissed.value = true }) { Icon(Icons.Default.Close, tr(R.string.dismiss)) }
        }
    }
}

@Composable
fun BrightnessPill(level: Float, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(50), tonalElevation = 6.dp, shadowElevation = 6.dp, modifier = modifier) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (level < 0) Icons.Default.BrightnessAuto else Icons.Default.Brightness6, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (level < 0) tr(R.string.brightness_phone) else "${(level * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Shown while marking a PDF: pick a color, then drag over the text. */
@Composable
fun MarkerBar(vm: ReaderViewModel, modifier: Modifier) {
    val color by vm.markColor.collectAsStateWithLifecycle()
    BackHandler { vm.marking.value = false }
    DisposableEffect(Unit) { onDispose { vm.markBarPx = 0 } }
    Box(modifier.fillMaxWidth().onSizeChanged { vm.markBarPx = it.height }, contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, shadowElevation = 8.dp, modifier = Modifier.navigationBarsPadding().padding(bottom = 32.dp, top = 8.dp)) {
            Column(Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HighlightColors.forEach { c ->
                        Box(
                            Modifier.padding(end = 10.dp).size(30.dp).clip(CircleShape).background(Color(c))
                                .border(if (c == color) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable { vm.markColor.value = c },
                        )
                    }
                    IconButton(onClick = { vm.marking.value = false }) { Icon(Icons.Default.Check, tr(R.string.done)) }
                }
                Text(tr(R.string.marker_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------- Sections of the settings sheets ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSection(vm: ReaderViewModel) {
    val timer by vm.sleepTimer.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr(R.string.sleep_timer), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = timer == null, onClick = vm::clearSleepTimer, label = { Text(tr(R.string.night_off)) })
            listOf(10, 15, 30, 45, 60).forEach { m ->
                FilterChip(selected = timer?.minutes == m, onClick = { vm.setSleepTimer(m) }, label = { Text(tr(R.string.n_min, m)) })
            }
            FilterChip(selected = timer?.endOfChapter == true, onClick = { vm.setSleepTimer(null) }, label = { Text(tr(R.string.end_of_chapter)) })
        }
    }
}

/** Minutes left on the sleep timer, for the read-aloud controls. */
@Composable
fun sleepLabel(vm: ReaderViewModel): String? {
    val timer by vm.sleepTimer.collectAsStateWithLifecycle()
    val t = timer ?: return null
    val end = t.endsAt ?: return tr(R.string.end_of_chapter_short)
    val left by produceState(0L, end) {
        while (true) { value = (end - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0); kotlinx.coroutines.delay(1000) }
    }
    val s = (left + 999) / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyFontsSection(vm: ReaderViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val fonts by vm.fonts.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.addFont(it) } }
    Column {
        Text(tr(R.string.my_fonts), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fonts.forEach { name ->
                val family = remember(name) {
                    runCatching {
                        val f = File(File(context.filesDir, "fonts"), name)
                        FontFamily(android.graphics.Typeface.Builder(f).build()!!)
                    }.getOrNull()
                }
                val on = s.customFont == name
                FilterChip(
                    selected = on,
                    onClick = { vm.updateSettings(s.copy(customFont = if (on) null else name)) },
                    label = { Text(FontStore.label(name), fontFamily = family) },
                    trailingIcon = { Icon(Icons.Default.Close, tr(R.string.delete), Modifier.size(16.dp).clickable { deleting = name }) },
                )
            }
            AssistChip(onClick = { picker.launch(arrayOf("*/*")) }, label = { Text(tr(R.string.add_font)) }, leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) })
        }
    }
    deleting?.let { name ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr(R.string.delete_font, FontStore.label(name))) },
            confirmButton = { TextButton(onClick = { vm.deleteFont(name); deleting = null }) { Text(tr(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr(R.string.cancel)) } },
        )
    }
}

/** A time of day the way the phone shows it (12 or 24 hours). */
@Composable
private fun clockLabel(minutes: Int): String {
    val at = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, minutes / 60 % 24)
        set(java.util.Calendar.MINUTE, minutes % 60)
    }
    return android.text.format.DateFormat.getTimeFormat(androidx.compose.ui.platform.LocalContext.current).format(at.time)
}

/** Switching between a day and a night theme by itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightSection(vm: ReaderViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    /** 0 = none, 1 = start, 2 = end. */
    var picking by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(R.string.auto_night), style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            NightMode.entries.forEachIndexed { i, m ->
                SegmentedButton(selected = s.nightMode == m, onClick = { vm.updateSettings(s.copy(nightMode = m)) }, shape = SegmentedButtonDefaults.itemShape(i, 3), icon = {}) {
                    Text(m.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (s.nightMode == NightMode.SCHEDULE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picking = 1 }) { Text(tr(R.string.night_from, clockLabel(s.nightStart))) }
                OutlinedButton(onClick = { picking = 2 }) { Text(tr(R.string.night_to, clockLabel(s.nightEnd))) }
            }
        }
    }
    if (picking != 0) {
        val at = if (picking == 1) s.nightStart else s.nightEnd
        val state = rememberTimePickerState(at / 60, at % 60)
        AlertDialog(
            onDismissRequest = { picking = 0 },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    val m = state.hour * 60 + state.minute
                    vm.updateSettings(if (picking == 1) s.copy(nightStart = m) else s.copy(nightEnd = m))
                    picking = 0
                }) { Text(tr(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { picking = 0 }) { Text(tr(R.string.cancel)) } },
        )
    }
}
