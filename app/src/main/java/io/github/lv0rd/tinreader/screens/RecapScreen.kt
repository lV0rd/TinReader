package io.github.lv0rd.tinreader.screens

import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.reader.formatMinutes
import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** A year of reading. Worked out on the phone from your reading stats; nothing leaves it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecapScreen(container: AppContainer, onBack: () -> Unit) {
    val all by remember { container.db.statsDao().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val books by remember { container.db.bookDao().observeAll() }.collectAsStateWithLifecycle(emptyList())
    val thisYear = LocalDate.now().year
    var year by rememberSaveable { mutableIntStateOf(thisYear) }
    val zone = ZoneId.systemDefault()

    val rows = remember(all, year) { all.filter { LocalDate.ofEpochDay(it.day).year == year } }
    val firstYear = remember(all) { all.minOfOrNull { LocalDate.ofEpochDay(it.day).year } ?: thisYear }
    val byDay = remember(rows) { rows.groupBy { it.day }.mapValues { (_, r) -> r.sumOf { it.seconds } } }
    val total = byDay.values.sum()
    val finished = remember(books, year) {
        books.filter { b -> b.finishedAt?.let { Instant.ofEpochMilli(it).atZone(zone).year == year } == true }.sortedBy { it.finishedAt }
    }
    val streak = remember(byDay) {
        var best = 0; var run = 0; var last = Long.MIN_VALUE
        byDay.filter { it.value >= 60 }.keys.sorted().forEach { d -> run = if (d == last + 1) run + 1 else 1; last = d; best = maxOf(best, run) }
        best
    }
    val top = remember(rows, books) {
        rows.groupBy { it.bookId }.mapValues { (_, r) -> r.sumOf { it.seconds } }.entries.sortedByDescending { it.value }
            .firstNotNullOfOrNull { e -> books.firstOrNull { it.id == e.key }?.let { it to e.value } }
    }
    val author = remember(rows, books) {
        val byId = books.associateBy { it.id }
        rows.mapNotNull { r -> byId[r.bookId]?.author?.substringBefore(',')?.let { it to r.seconds } }.groupBy({ it.first }, { it.second }).maxByOrNull { it.value.sum() }?.key
    }
    fun time(seconds: Long) = formatMinutes((seconds / 60).toInt())

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(tr(R.string.recap_title, year)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            actions = {
                IconButton(onClick = { year-- }, enabled = year > firstYear) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "${year - 1}") }
                IconButton(onClick = { year++ }, enabled = year < thisYear) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "${year + 1}") }
            },
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (total < 60 && finished.isEmpty()) {
                item { Text(tr(R.string.recap_empty, year), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                return@LazyColumn
            }
            item {
                val c = MaterialTheme.colorScheme
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer))).padding(24.dp),
                ) {
                    Text(tr(R.string.recap_you_read), style = MaterialTheme.typography.titleMedium, color = c.onPrimaryContainer)
                    Text(time(total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                    Text(
                        trp(R.plurals.n_pages, rows.sumOf { it.pages }) + " · " + trp(R.plurals.n_days, byDay.count { it.value >= 60 }),
                        style = MaterialTheme.typography.bodyLarge, color = c.onPrimaryContainer,
                    )
                }
            }
            top?.let { (book, seconds) ->
                item {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            book.coverPath?.let { AsyncImage(File(it), null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp, 108.dp).clip(RoundedCornerShape(8.dp))) }
                            Column(Modifier.padding(start = 16.dp)) {
                                Text(tr(R.string.recap_top_book), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Text(time(seconds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        author?.let { Fact(tr(R.string.recap_author), it) }
                        Fact(tr(R.string.recap_streak), trp(R.plurals.n_days, streak))
                        byDay.maxByOrNull { it.value }?.takeIf { it.value >= 60 }?.let { (day, s) ->
                            Fact(tr(R.string.recap_best_day), LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) + " · " + time(s))
                        }
                        Fact(tr(R.string.stat_books_finished), "${finished.size}")
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(tr(R.string.recap_months), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        val months = (1..12).map { m -> byDay.filter { LocalDate.ofEpochDay(it.key).monthValue == m }.values.sum().toFloat() }
                        val labels = (1..12).map { java.time.Month.of(it).getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
                        BarChart(months, labels, Modifier.fillMaxWidth().height(130.dp))
                    }
                }
            }
            if (finished.isNotEmpty()) item {
                Text(tr(R.string.recap_finished), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    finished.forEach { b ->
                        Box(Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                            if (b.coverPath != null) AsyncImage(File(b.coverPath), b.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            else Text(b.title, style = MaterialTheme.typography.labelSmall, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
    }
}
