package io.github.lv0rd.tinreader.library

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt

private fun SeriesStack.summary(): String {
    val done = volumes.count { it.finishedAt != null }
    return trp(R.plurals.n_books, volumes.size) + if (done > 0) " · " + tr(R.string.n_finished, done) else ""
}

/** A series in the library: the cover you're at, on top of a small pile. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SeriesCard(stack: SeriesStack, viewMode: ViewMode, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    if (viewMode == ViewMode.LIST) {
        Surface(shape = RoundedCornerShape(10.dp), color = if (selected) c.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent) {
            Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(44.dp)) { Pile(stack, compact = true, selected, selecting) }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(stack.series.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stack.summary(), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Icon(Icons.Default.AutoAwesomeMotion, null, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        return
    }
    val compact = viewMode == ViewMode.COMPACT
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Pile(stack, compact, selected, selecting)
        Text(
            stack.series.name,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
        )
        if (!compact) Text(stack.summary(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Pile(stack: SeriesStack, compact: Boolean, selected: Boolean, selecting: Boolean) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (compact) 8.dp else 12.dp)
    val step = if (compact) 3.dp else 5.dp
    // Same outer size as a single book, so rows stay level.
    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
        Box(Modifier.fillMaxSize().padding(start = step * 2, bottom = step * 2).clip(shape).background(c.outlineVariant))
        Box(Modifier.fillMaxSize().padding(start = step, bottom = step, top = step, end = step).clip(shape).background(c.outline))
        Box(
            Modifier.fillMaxSize().padding(top = step * 2, end = step * 2).shadow(3.dp, shape).clip(shape).background(c.surfaceVariant)
                .then(if (selected) Modifier.border(3.dp, c.primary, shape) else Modifier),
        ) {
            Cover(stack.current, compact)
            if (selecting) SelectionMark(selected, Modifier.align(Alignment.TopStart), small = compact)
            Surface(shape = RoundedCornerShape(50), color = c.primary, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)) {
                Text("${stack.volumes.size}", color = c.onPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
            }
        }
    }
}

/** The volumes of a series: open one, drag them into order, take one out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesSheet(
    stack: SeriesStack,
    onOpen: (Book) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onTakeOut: (Book) -> Unit,
    onRename: (String) -> Unit,
    onUngroup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val local = remember(stack.volumes) { stack.volumes.toMutableStateList() }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val a = from.index - 1
        val b = to.index - 1
        if (a in local.indices && b in local.indices) local.add(b, local.removeAt(a))
    }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "header") {
                Column(Modifier.padding(start = 24.dp, end = 12.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stack.series.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, tr(R.string.more)) }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(tr(R.string.rename)) }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; renaming = true })
                                DropdownMenuItem(text = { Text(tr(R.string.ungroup_series)) }, leadingIcon = { Icon(Icons.Default.LayersClear, null) }, onClick = { menu = false; onUngroup() })
                            }
                        }
                    }
                    Text(stack.summary() + " · " + tr(R.string.drag_to_order), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(local, key = { it.id }) { book ->
                ReorderableItem(reorder, key = book.id) { dragging ->
                    Surface(tonalElevation = if (dragging) 6.dp else 0.dp, shadowElevation = if (dragging) 6.dp else 0.dp, color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.Transparent) {
                        Row(Modifier.fillMaxWidth().clickable { onOpen(book) }.padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${local.indexOfFirst { it.id == book.id } + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(30.dp))
                            Box(Modifier.width(40.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) { Cover(book, compact = true) }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(book.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        book.finishedAt != null -> tr(R.string.finished)
                                        book.lastOpenedAt != null -> tr(R.string.percent_read, (book.progression * 100).roundToInt())
                                        else -> tr(R.string.filter_unread)
                                    },
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onTakeOut(book) }) { Icon(Icons.Default.RemoveCircleOutline, tr(R.string.take_out_of_series)) }
                            IconButton(onClick = {}, modifier = Modifier.draggableHandle(onDragStopped = { onReorder(local.map { it.id }) })) { Icon(Icons.Default.DragHandle, tr(R.string.drag_to_reorder)) }
                        }
                    }
                }
            }
        }
    }
    if (renaming) NameDialog(tr(R.string.rename), stack.series.name, tr(R.string.save), onConfirm = { onRename(it); renaming = false }, onDismiss = { renaming = false })
}

@Composable
fun SeriesPickerDialog(stacks: List<SeriesStack>, onPick: (Long?, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.put_in_series)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(R.string.series_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, { name = it }, label = { Text(tr(R.string.new_series)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (stacks.isNotEmpty()) LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(stacks, key = { it.series.id }) { s ->
                        ListItem(
                            headlineContent = { Text(s.series.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(trp(R.plurals.n_books, s.volumes.size)) },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable { onPick(s.series.id, "") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onPick(null, name) }) { Text(tr(R.string.create)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.cancel)) } },
    )
}
