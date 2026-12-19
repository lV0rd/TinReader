package io.github.lv0rd.tinreader.screens

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.reader.formatMinutes
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Your reading at a glance: time per day, streaks, finished books and the books you spent most time with. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(container: AppContainer, onBack: () -> Unit) {
    val days by container.db.statsDao().observeDays().collectAsStateWithLifecycle(emptyList())
    val perBook by container.db.statsDao().observeBooks().collectAsStateWithLifecycle(emptyList())
    val books by container.db.bookDao().observeAll().collectAsStateWithLifecycle(emptyList())
    var range by rememberSaveable { mutableIntStateOf(7) }

    val today = LocalDate.now().toEpochDay()
    val byDay = remember(days) { days.associate { it.day to it.seconds } }
    val todaySec = byDay[today] ?: 0L
    val weekSec = (0..6).sumOf { byDay[today - it] ?: 0L }
    val streak = remember(byDay, today) {
        var d = if ((byDay[today] ?: 0L) >= 60) today else today - 1
        var n = 0
        while ((byDay[d] ?: 0L) >= 60) { n++; d-- }
        n
    }
    val totalSec = days.sumOf { it.seconds }
    val totalPages = days.sumOf { it.pages }
    val zone = ZoneId.systemDefault()
    val finishedDates = books.mapNotNull { b -> b.finishedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } }
    val year = LocalDate.now().year
    val finishedThisYear = finishedDates.count { it.year == year }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.reading_stats)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(tr(R.string.stat_today), minutes(todaySec), Modifier.weight(1f))
                    StatTile(tr(R.string.stat_this_week), minutes(weekSec), Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(tr(R.string.stat_streak), trp(R.plurals.n_days, streak), Modifier.weight(1f))
                    StatTile(tr(R.string.stat_finished_year, year), "$finishedThisYear", Modifier.weight(1f))
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(R.string.stat_time_per_day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            SingleChoiceSegmentedButtonRow {
                                listOf(7, 30).forEachIndexed { i, r ->
                                    SegmentedButton(selected = range == r, onClick = { range = r }, shape = SegmentedButtonDefaults.itemShape(i, 2)) {
                                        Text(tr(if (r == 7) R.string.stat_week_short else R.string.stat_month_short))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val values = (range - 1 downTo 0).map { (byDay[today - it] ?: 0L).toFloat() }
                        val labels = (range - 1 downTo 0).map { back ->
                            val d = LocalDate.ofEpochDay(today - back)
                            if (range == 7) d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                            else if (back % 7 == 0) d.dayOfMonth.toString() else ""
                        }
                        BarChart(values, labels, Modifier.fillMaxWidth().height(150.dp))
                        Spacer(Modifier.height(6.dp))
                        val avg = values.sum() / range
                        Text(tr(R.string.stat_daily_average, minutes(avg.toLong())), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(tr(R.string.stat_finished_per_month), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        val now = LocalDate.now().withDayOfMonth(1)
                        val months = (11 downTo 0).map { now.minusMonths(it.toLong()) }
                        val values = months.map { m -> finishedDates.count { it.year == m.year && it.month == m.month }.toFloat() }
                        val labels = months.map { it.month.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
                        BarChart(values, labels, Modifier.fillMaxWidth().height(120.dp), showValues = true)
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr(R.string.stat_all_time), style = MaterialTheme.typography.titleMedium)
                        StatLine(tr(R.string.stat_total_time), minutes(totalSec))
                        StatLine(tr(R.string.stat_pages_turned), "$totalPages")
                        StatLine(tr(R.string.stat_books_finished), "${finishedDates.size}")
                        if (totalSec >= 600 && totalPages > 0) {
                            StatLine(tr(R.string.stat_pace), tr(R.string.stat_pages_per_hour, (totalPages * 3600.0 / totalSec).toInt()))
                        }
                        StatLine(tr(R.string.stat_days_read), "${days.count { it.seconds >= 60 }}")
                    }
                }
            }
            val bookById = books.associateBy { it.id }
            val top = perBook.filter { it.bookId in bookById && it.seconds >= 60 }.take(10)
            if (top.isNotEmpty()) {
                item { Text(tr(R.string.stat_most_read), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp)) }
                items(top, key = { it.bookId }) { t ->
                    val b = bookById.getValue(t.bookId)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp, 58.dp).clip(RoundedCornerShape(6.dp))) {
                            if (b.coverPath != null) AsyncImage(File(b.coverPath), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            else Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize()) {}
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                minutes(t.seconds) + " · " + trp(R.plurals.n_pages, t.pages),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (days.isEmpty()) {
                item {
                    Text(tr(R.string.stat_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                }
            }
            item {
                Text(tr(R.string.stat_privacy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
    }
}

private fun minutes(seconds: Long) = formatMinutes((seconds / 60).toInt())

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1)
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BarChart(values: List<Float>, labels: List<String>, modifier: Modifier, showValues: Boolean = false) {
    val color = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val n = values.size
            val slot = size.width / n
            val barW = (slot * 0.62f).coerceAtMost(28.dp.toPx())
            values.forEachIndexed { i, v ->
                val idx = if (rtl) n - 1 - i else i
                val h = if (v <= 0f) 3.dp.toPx() else (v / max) * size.height
                val x = idx * slot + (slot - barW) / 2
                drawRoundRect(
                    color = if (v <= 0f) empty else color,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEachIndexed { i, l ->
                Text(
                    if (showValues && values[i] > 0f) "$l\n${values[i].toInt()}" else l,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
