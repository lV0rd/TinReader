package io.github.lv0rd.tinreader.update

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

/** Release notes from GitHub are Markdown; show them as clean plain text. */
private fun plainNotes(md: String): String = md.lines()
    .filterNot { it.startsWith("### Install") }
    .joinToString("\n") { line ->
        line.replace(Regex("^#+\\s*"), "").replace("**", "").replace(Regex("^- "), "• ")
    }
    .substringBefore("\nInstall\n")
    .trim()

/** "TinReader x.y.z is available" with notes, then download progress, then install. */
@Composable
fun UpdateDialog(updater: Updater, onDismiss: () -> Unit) {
    val state by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val release = when (val s = state) {
        is UpdateState.Available -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.ReadyToInstall -> s.release
        else -> null
    }

    AlertDialog(
        onDismissRequest = { if (state !is UpdateState.Downloading) onDismiss() },
        icon = { Icon(Icons.Default.SystemUpdate, null) },
        title = {
            Text(
                when (state) {
                    is UpdateState.Downloading -> tr(R.string.downloading_update)
                    is UpdateState.ReadyToInstall -> tr(R.string.ready_to_install)
                    is UpdateState.Failed -> tr(R.string.update_failed)
                    else -> release?.let { tr(R.string.version_available_title, it.version) } ?: tr(R.string.updates)
                }
            )
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val s = state) {
                    is UpdateState.Available -> {
                        Text(tr(R.string.you_have_version, updater.currentVersion), style = MaterialTheme.typography.bodyMedium)
                        if (s.release.notes.isNotBlank()) {
                            Text(plainNotes(s.release.notes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    is UpdateState.Downloading -> {
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                        val mb = s.release.apkSize / 1_048_576f
                        Text(
                            "${(s.progress * 100).roundToInt()} %" + if (mb > 0) tr(R.string.of_mb, mb.roundToInt()) else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    is UpdateState.ReadyToInstall -> {
                        if (updater.canInstall()) {
                            Text(tr(R.string.android_will_confirm), style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text(
                                tr(R.string.allow_install_hint),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    is UpdateState.Failed -> Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    else -> Text(tr(R.string.no_update), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            when (val s = state) {
                is UpdateState.Available -> TextButton(onClick = { updater.download(s.release) }) { Text(tr(R.string.update)) }
                is UpdateState.Downloading -> TextButton(onClick = { updater.cancel(); onDismiss() }) { Text(tr(R.string.cancel)) }
                is UpdateState.ReadyToInstall -> {
                    if (updater.canInstall()) TextButton(onClick = { updater.install(s.file) }) { Text(tr(R.string.install)) }
                    else TextButton(onClick = { context.startActivity(updater.installPermissionIntent()) }) { Text(tr(R.string.allow)) }
                }
                is UpdateState.Failed -> TextButton(onClick = { updater.check() }) { Text(tr(R.string.try_again)) }
                else -> TextButton(onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = {
            when (val s = state) {
                is UpdateState.Available -> Row {
                    TextButton(onClick = { updater.skip(s.release); onDismiss() }) { Text(tr(R.string.skip_version)) }
                    TextButton(onClick = onDismiss) { Text(tr(R.string.later)) }
                }
                is UpdateState.Downloading -> Unit
                else -> TextButton(onClick = onDismiss) { Text(tr(R.string.close)) }
            }
        },
    )
}

/** About TinReader: version, update checks, source and license. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(updater: Updater, onShowUpdate: () -> Unit, onDismiss: () -> Unit) {
    val state by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var auto by remember { mutableStateOf(updater.autoCheck) }
    fun openUrl(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(52.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("TinReader", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(tr(R.string.version_n, updater.currentVersion), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(R.string.updates), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        when (state) {
                            is UpdateState.Checking -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else -> Unit
                        }
                    }
                    Text(
                        when (val s = state) {
                            is UpdateState.Checking -> tr(R.string.checking_github)
                            is UpdateState.UpToDate -> tr(R.string.latest_version)
                            is UpdateState.Available -> tr(R.string.version_is_available, s.release.version)
                            is UpdateState.Downloading -> tr(R.string.downloading_version, s.release.version, (s.progress * 100).roundToInt())
                            is UpdateState.ReadyToInstall -> tr(R.string.version_downloaded, s.release.version)
                            is UpdateState.Failed -> s.message
                            UpdateState.Idle -> tr(R.string.updates_source)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (state) {
                            is UpdateState.Available, is UpdateState.Downloading, is UpdateState.ReadyToInstall ->
                                Button(onClick = onShowUpdate) { Text(tr(R.string.update)) }
                            else -> FilledTonalButton(onClick = { updater.check() }, enabled = state !is UpdateState.Checking) {
                                Text(tr(R.string.check_for_updates))
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(R.string.check_automatically), style = MaterialTheme.typography.bodyLarge)
                            Text(tr(R.string.check_auto_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = auto, onCheckedChange = { auto = it; updater.autoCheck = it })
                    }
                }
            }

            ListItem(
                headlineContent = { Text(tr(R.string.whats_new)) },
                supportingContent = { Text(tr(R.string.release_notes_desc)) },
                leadingContent = { Icon(Icons.Default.NewReleases, null) },
                modifier = Modifier.clip(MaterialTheme.shapes.medium),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                trailingContent = { IconButton(onClick = { openUrl(Updater.RELEASES_PAGE) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, tr(R.string.open)) } },
            )
            ListItem(
                headlineContent = { Text(tr(R.string.source_code)) },
                supportingContent = { Text(tr(R.string.free_open_source)) },
                leadingContent = { Icon(Icons.Default.Code, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                trailingContent = { IconButton(onClick = { openUrl("https://github.com/${Updater.REPO}") }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, tr(R.string.open)) } },
            )
        }
    }
}
