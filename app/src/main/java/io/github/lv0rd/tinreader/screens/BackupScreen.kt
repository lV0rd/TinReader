package io.github.lv0rd.tinreader.screens

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.backup.SyncSettings
import io.github.lv0rd.tinreader.backup.SyncState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** Back up your library to a file, restore it, or keep phones in sync through a WebDAV server. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(container: AppContainer, onBack: () -> Unit) {
    val context = container.app
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var includeFiles by rememberSaveable { mutableStateOf(false) }
    var restoreSettings by rememberSaveable { mutableStateOf(true) }
    var working by remember { mutableStateOf<String?>(null) }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        working = tr(R.string.backup_working)
        scope.launch {
            val r = runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { container.backup.export(it, includeFiles) }
            }
            working = null
            snackbar.showSnackbar(if (r.isSuccess) tr(R.string.backup_saved) else tr(R.string.backup_failed, r.exceptionOrNull()?.message ?: ""))
        }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        working = tr(R.string.restore_working)
        scope.launch {
            val r = runCatching { container.backup.restore(uri, restoreSettings) }
            working = null
            r.onSuccess { res ->
                snackbar.showSnackbar(tr(R.string.restore_done, res.booksMatched + res.booksAdded, res.highlights, res.bookmarks) +
                    if (res.booksMissing > 0) " " + tr(R.string.restore_missing, res.booksMissing) else "")
            }.onFailure { snackbar.showSnackbar(tr(R.string.restore_failed, it.message ?: "")) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.backup_sync)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            working?.let {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(it, style = MaterialTheme.typography.labelMedium)
            }

            Section(tr(R.string.backup_file), tr(R.string.backup_file_desc)) {
                CheckRow(tr(R.string.backup_include_files), tr(R.string.backup_include_files_desc), includeFiles) { includeFiles = it }
                Button(
                    onClick = { createDoc.launch("TinReader-backup-${LocalDate.now()}.zip") },
                    enabled = working == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.SaveAlt, null); Spacer(Modifier.width(8.dp)); Text(tr(R.string.backup_create))
                }
            }

            Section(tr(R.string.restore), tr(R.string.restore_desc)) {
                CheckRow(tr(R.string.restore_settings), null, restoreSettings) { restoreSettings = it }
                OutlinedButton(
                    onClick = { openDoc.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                    enabled = working == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Restore, null); Spacer(Modifier.width(8.dp)); Text(tr(R.string.restore_pick))
                }
            }

            SyncSection(container, snackbar)
        }
    }
}

@Composable
private fun SyncSection(container: AppContainer, snackbar: SnackbarHostState) {
    val sync = container.sync
    val saved by sync.settings.collectAsStateWithLifecycle()
    val state by sync.state.collectAsStateWithLifecycle()
    var url by rememberSaveable { mutableStateOf(saved.url) }
    var user by rememberSaveable { mutableStateOf(saved.user) }
    var password by rememberSaveable { mutableStateOf(saved.password) }
    var show by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val current = SyncSettings(url.trim(), user.trim(), password, saved.auto)
    val dirty = current.copy(auto = saved.auto) != saved

    Section(tr(R.string.sync_title), tr(R.string.sync_desc)) {
        OutlinedTextField(
            url, { url = it }, label = { Text(tr(R.string.sync_url)) }, placeholder = { Text("https://cloud.example.com/remote.php/dav/files/me/") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(user, { user = it }, label = { Text(tr(R.string.sync_user)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            password, { password = it }, label = { Text(tr(R.string.sync_password)) }, singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(tr(R.string.sync_password_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    testing = true
                    scope.launch {
                        val err = sync.test(current)
                        testing = false
                        snackbar.showSnackbar(err ?: tr(R.string.sync_test_ok))
                    }
                },
                enabled = url.startsWith("http") && !testing,
            ) { Text(tr(R.string.sync_test)) }
            Button(onClick = { sync.save(current) }, enabled = dirty && url.startsWith("http")) { Text(tr(R.string.save)) }
        }
        CheckRow(tr(R.string.sync_auto), tr(R.string.sync_auto_desc), saved.auto) { sync.save(saved.copy(auto = it)) }
        Button(
            onClick = { scope.launch { sync.save(current); sync.sync() } },
            enabled = url.startsWith("http") && state !is SyncState.Running,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state is SyncState.Running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Icon(Icons.Default.CloudSync, null)
            Spacer(Modifier.width(8.dp)); Text(tr(R.string.sync_now))
        }
        when (val s = state) {
            is SyncState.Done -> Text(
                s.message + " · " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.at)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is SyncState.Failed -> Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            else -> Unit
        }
    }
}

@Composable
private fun Section(title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun CheckRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked, onChange)
    }
}
