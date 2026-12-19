package io.github.lv0rd.tinreader.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
                    is UpdateState.Downloading -> "Downloading update"
                    is UpdateState.ReadyToInstall -> "Ready to install"
                    is UpdateState.Failed -> "Update failed"
                    else -> release?.let { "TinReader ${it.version} is available" } ?: "Updates"
                }
            )
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val s = state) {
                    is UpdateState.Available -> {
                        Text("You have ${updater.currentVersion}. Your library, shelves and settings are kept.", style = MaterialTheme.typography.bodyMedium)
                        if (s.release.notes.isNotBlank()) {
                            Text(plainNotes(s.release.notes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    is UpdateState.Downloading -> {
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                        val mb = s.release.apkSize / 1_048_576f
                        Text(
                            "${(s.progress * 100).roundToInt()}%" + if (mb > 0) " of %.0f MB".format(mb) else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    is UpdateState.ReadyToInstall -> {
                        if (updater.canInstall()) {
                            Text("Android will ask you to confirm the update.", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text(
                                "First, allow TinReader to install updates: tap Allow, switch it on, then come back and tap Install. You only need to do this once.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    is UpdateState.Failed -> Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    else -> Text("No update right now.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            when (val s = state) {
                is UpdateState.Available -> TextButton(onClick = { updater.download(s.release) }) { Text("Update") }
                is UpdateState.Downloading -> TextButton(onClick = { updater.cancel(); onDismiss() }) { Text("Cancel") }
                is UpdateState.ReadyToInstall -> {
                    if (updater.canInstall()) TextButton(onClick = { updater.install(s.file) }) { Text("Install") }
                    else TextButton(onClick = { context.startActivity(updater.installPermissionIntent()) }) { Text("Allow") }
                }
                is UpdateState.Failed -> TextButton(onClick = { updater.check() }) { Text("Try again") }
                else -> TextButton(onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = {
            when (val s = state) {
                is UpdateState.Available -> Row {
                    TextButton(onClick = { updater.skip(s.release); onDismiss() }) { Text("Skip version") }
                    TextButton(onClick = onDismiss) { Text("Later") }
                }
                is UpdateState.Downloading -> Unit
                else -> TextButton(onClick = onDismiss) { Text("Close") }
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
                Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
                    Text("本", color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("TinReader", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Version ${updater.currentVersion}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Updates", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        when (state) {
                            is UpdateState.Checking -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else -> Unit
                        }
                    }
                    Text(
                        when (val s = state) {
                            is UpdateState.Checking -> "Checking GitHub…"
                            is UpdateState.UpToDate -> "You have the latest version."
                            is UpdateState.Available -> "Version ${s.release.version} is available."
                            is UpdateState.Downloading -> "Downloading ${s.release.version}… ${(s.progress * 100).roundToInt()}%"
                            is UpdateState.ReadyToInstall -> "Version ${s.release.version} is downloaded."
                            is UpdateState.Failed -> s.message
                            UpdateState.Idle -> "Updates come from TinReader's GitHub Releases."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (state) {
                            is UpdateState.Available, is UpdateState.Downloading, is UpdateState.ReadyToInstall ->
                                Button(onClick = onShowUpdate) { Text("Update") }
                            else -> FilledTonalButton(onClick = { updater.check() }, enabled = state !is UpdateState.Checking) {
                                Text("Check for updates")
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Check automatically", style = MaterialTheme.typography.bodyLarge)
                            Text("Once a day when you open the app. Only contacts GitHub.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = auto, onCheckedChange = { auto = it; updater.autoCheck = it })
                    }
                }
            }

            ListItem(
                headlineContent = { Text("What's new") },
                supportingContent = { Text("Release notes for every version") },
                leadingContent = { Icon(Icons.Default.NewReleases, null) },
                modifier = Modifier.clip(MaterialTheme.shapes.medium),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                trailingContent = { IconButton(onClick = { openUrl(Updater.RELEASES_PAGE) }) { Icon(Icons.Default.OpenInNew, "Open") } },
            )
            ListItem(
                headlineContent = { Text("Source code") },
                supportingContent = { Text("Free and open source, GPL-3.0") },
                leadingContent = { Icon(Icons.Default.Code, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                trailingContent = { IconButton(onClick = { openUrl("https://github.com/${Updater.REPO}") }) { Icon(Icons.Default.OpenInNew, "Open") } },
            )
        }
    }
}
