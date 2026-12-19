package io.github.lv0rd.tinreader.screens

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr
import io.github.lv0rd.tinreader.ui.trp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.reader.toJsonString
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.search.search

private class BookHits(val book: Book, val hits: List<Locator>, val more: Boolean)

/** Finds a word or phrase inside every book in your library (EPUB and converted books). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSearchScreen(container: AppContainer, onBack: () -> Unit, onOpen: (Book, String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<BookHits>>(emptyList()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var searched by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun run() {
        val q = query.trim()
        if (q.length < 2) return
        keyboard?.hide()
        job?.cancel()
        results = emptyList()
        searched = true
        job = scope.launch {
            val books = container.db.bookDao().all().filter { it.format == "epub" }
                .sortedByDescending { it.lastOpenedAt ?: it.addedAt }
            val found = mutableListOf<BookHits>()
            books.forEachIndexed { i, book ->
                progress = i + 1 to books.size
                val pub = runCatching { container.openPublication(book) }.getOrNull() ?: return@forEachIndexed
                try {
                    val iterator = pub.search(q) ?: return@forEachIndexed
                    try {
                        val hits = mutableListOf<Locator>()
                        while (hits.size < 21) {
                            val page = iterator.next().getOrNull() ?: break
                            hits += page.locators
                        }
                        if (hits.isNotEmpty()) {
                            found += BookHits(book, hits.take(20), hits.size > 20)
                            results = found.toList()
                        }
                    } finally {
                        iterator.close()
                    }
                } finally {
                    pub.close()
                }
            }
            progress = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
                title = {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(tr(R.string.search_all_books_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { run() }),
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = ""; job?.cancel(); results = emptyList(); searched = false; progress = null }) {
                                Icon(Icons.Default.Close, tr(R.string.clear_search))
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            progress?.let { (done, total) ->
                LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                Text(tr(R.string.searching_n_of, done, total), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(16.dp, 4.dp))
            }
            if (!searched) {
                Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.AutoMirrored.Filled.ManageSearch, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text(tr(R.string.search_all_books_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (results.isEmpty() && progress == null) {
                Text(tr(R.string.empty_search), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                results.forEach { group ->
                    item(key = "h${group.book.id}") {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
                            Text(group.book.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (group.more) tr(R.string.n_plus_results, group.hits.size) else trp(R.plurals.n_results, group.hits.size),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    itemsIndexed(group.hits, key = { i, _ -> "r${group.book.id}-$i" }) { _, loc ->
                        val text = buildAnnotatedString {
                            append("…" + loc.text.before.orEmpty().takeLast(60).trimStart())
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)) { append(loc.text.highlight.orEmpty()) }
                            append(loc.text.after.orEmpty().take(80).trimEnd() + "…")
                        }
                        Column(
                            Modifier.fillMaxWidth().clickable { onOpen(group.book, loc.toJsonString()) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            loc.title?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
