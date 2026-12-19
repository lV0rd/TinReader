package io.github.lv0rd.tinreader.screens

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.catalog.Catalog
import io.github.lv0rd.tinreader.catalog.OpdsClient
import io.github.lv0rd.tinreader.catalog.OpdsEntry
import io.github.lv0rd.tinreader.catalog.OpdsFeed
import io.github.lv0rd.tinreader.catalog.OpdsLink
import kotlinx.coroutines.launch

/** Browse free online libraries (and your own server) and download books straight into your library. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(container: AppContainer, onBack: () -> Unit) {
    val client = remember { OpdsClient(container.app) }
    var catalogs by remember { mutableStateOf(client.catalogs()) }
    /** Pages you went through, newest last. Empty = the list of catalogs. */
    val stack = remember { mutableStateListOf<OpdsFeed>() }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun open(url: String, replaceLast: Boolean = false) {
        loading = true; error = null
        scope.launch {
            runCatching { client.load(url) }
                .onSuccess { feed -> if (replaceLast && stack.isNotEmpty()) stack[stack.lastIndex] = feed else stack += feed }
                .onFailure { error = tr(R.string.catalog_load_failed, it.message ?: "") }
            loading = false
        }
    }

    fun loadMore() {
        val feed = stack.lastOrNull() ?: return
        val next = feed.next ?: return
        loading = true
        scope.launch {
            runCatching { client.load(next) }
                .onSuccess { more -> stack[stack.lastIndex] = feed.copy(entries = feed.entries + more.entries, next = more.next) }
                .onFailure { error = tr(R.string.catalog_load_failed, it.message ?: "") }
            loading = false
        }
    }

    fun download(entry: OpdsEntry, link: OpdsLink) {
        downloading = entry.title
        scope.launch {
            val dir = java.io.File(container.app.cacheDir, "downloads").apply { mkdirs() }
            val result = runCatching { client.download(link, dir, entry.title) }
            val file = result.getOrNull()
            if (file == null) {
                snackbar.showSnackbar(tr(R.string.download_failed, result.exceptionOrNull()?.message ?: ""))
            } else {
                container.importer.import(Uri.fromFile(file))
                    .onSuccess { snackbar.showSnackbar(tr(R.string.added_to_library, it.title)) }
                    .onFailure { snackbar.showSnackbar(it.message ?: tr(R.string.import_failed)) }
                file.delete()
            }
            downloading = null
        }
    }

    BackHandler(stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); error = null; searchOpen = false }

    val feed = stack.lastOrNull()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searchOpen && feed?.searchTemplate != null) {
                        TextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            placeholder = { Text(tr(R.string.search_catalog)) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (query.isNotBlank()) { open(client.searchUrl(feed.searchTemplate, query.trim())); searchOpen = false }
                            }),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(feed?.title?.ifBlank { null } ?: tr(R.string.catalogs), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); error = null; searchOpen = false } else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back))
                    }
                },
                actions = {
                    if (feed?.searchTemplate != null && !searchOpen) IconButton(onClick = { searchOpen = true }) { Icon(Icons.Default.Search, tr(R.string.search_catalog)) }
                    if (feed == null) IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, tr(R.string.add_catalog)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (loading || downloading != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            downloading?.let { Text(tr(R.string.downloading, it), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(16.dp, 4.dp)) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
            if (feed == null) {
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    item {
                        Text(
                            tr(R.string.catalogs_intro),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    items(catalogs, key = { it.url }) { c ->
                        ListItem(
                            headlineContent = { Text(c.title) },
                            supportingContent = { Text(Uri.parse(c.url).host ?: c.url, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Icon(Icons.Default.Public, null) },
                            trailingContent = {
                                IconButton(onClick = { catalogs = catalogs - c; client.saveCatalogs(catalogs) }) {
                                    Icon(Icons.Default.Delete, tr(R.string.remove))
                                }
                            },
                            modifier = Modifier.clickable { open(c.url) },
                        )
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (feed.entries.isEmpty() && !loading) item { Text(tr(R.string.catalog_empty), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(feed.entries) { e ->
                        if (e.downloads.isEmpty()) {
                            ListItem(
                                headlineContent = { Text(e.title) },
                                supportingContent = e.summary?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                                modifier = Modifier.clickable { e.navigation?.let { open(it.href) } },
                            )
                        } else {
                            CatalogBook(e, enabled = downloading == null, onDownload = { download(e, it) })
                        }
                    }
                    if (feed.next != null) item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            OutlinedButton(onClick = ::loadMore, enabled = !loading) { Text(tr(R.string.load_more)) }
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(tr(R.string.add_catalog)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr(R.string.add_catalog_hint), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(name, { name = it }, label = { Text(tr(R.string.name)) }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text(tr(R.string.address)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = url.startsWith("http") && url.length > 10,
                    onClick = {
                        catalogs = catalogs + Catalog(name.ifBlank { Uri.parse(url).host ?: url }, url.trim())
                        client.saveCatalogs(catalogs)
                        adding = false
                    },
                ) { Text(tr(R.string.add)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(tr(R.string.cancel)) } },
        )
    }
}

@Composable
private fun CatalogBook(e: OpdsEntry, enabled: Boolean, onDownload: (OpdsLink) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Box(Modifier.size(56.dp, 82.dp).clip(RoundedCornerShape(6.dp))) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxSize()) {}
            e.thumbnail?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            e.author?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            e.summary?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                e.downloads.distinctBy { OpdsClient.formatLabel(it.type) }.take(3).forEach { link ->
                    AssistChip(
                        onClick = { onDownload(link) },
                        enabled = enabled,
                        label = { Text(OpdsClient.formatLabel(link.type)) },
                        leadingIcon = { Icon(Icons.Default.Download, null, Modifier.size(16.dp)) },
                    )
                }
            }
        }
    }
}
