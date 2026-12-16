package app.asura.reader.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.asura.reader.BuildConfig
import app.asura.reader.data.Graph
import app.asura.reader.data.update.ReleaseInfo
import app.asura.reader.data.update.Updates
import kotlinx.coroutines.launch

/**
 * Compact banner shown above the bottom bar whenever a newer signed release is available.
 */
@Composable
fun UpdateBanner(
    info: ReleaseInfo,
    downloadProgress: Float?,
    readyToInstall: Boolean = false,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Asura Reader ${info.versionName} is available",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when {
                        downloadProgress != null -> "Downloading in background… ${(downloadProgress * 100).toInt()}%"
                        readyToInstall -> "Downloaded & verified · Tap Install"
                        info.notes.isNotEmpty() -> info.notes.first()
                        else -> "Tap Update to install"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onUpdate,
                    enabled = downloadProgress == null,
                ) {
                    Text(
                        when {
                            downloadProgress != null -> "Downloading"
                            readyToInstall -> "Install"
                            else -> "Update"
                        },
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = downloadProgress == null,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Skip this version",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                )
            }
        }
    }
}

/**
 * Manual "Updates" dialog opened from the Library top bar. Shows the installed version,
 * checks GitHub on demand (re-offering a previously skipped release), and triggers install.
 */
@Composable
fun UpdatesDialog(
    currentOffer: ReleaseInfo?,
    downloadProgress: Float?,
    readyToInstall: Boolean = false,
    onOfferFound: (ReleaseInfo) -> Unit,
    onInstall: (ReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var available by remember(currentOffer) { mutableStateOf(currentOffer) }

    val versionLabel = buildString {
        append("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        if (BuildConfig.DEBUG) append(" · debug")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App updates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = versionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (BuildConfig.DEBUG) {
                    Text(
                        text = "Debug builds don't check automatically; release builds install alongside them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                when {
                    checking -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Checking GitHub…", style = MaterialTheme.typography.bodyMedium)
                    }

                    available != null -> {
                        val info = available!!
                        Text(
                            text = "${info.versionName} is available",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (info.notes.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                info.notes.take(4).forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (downloadProgress != null) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Downloading in background… ${(downloadProgress * 100).toInt()}% (safe to switch apps)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Button(
                                onClick = { onInstall(info) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (readyToInstall) "Install ${info.versionName}" else "Update to ${info.versionName}")
                            }
                        }
                    }

                    status != null -> Text(
                        text = status!!,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !checking && downloadProgress == null,
                onClick = {
                    checking = true
                    status = null
                    scope.launch {
                        when (val result = Updates.checkNow(context, Graph.updateHttp)) {
                            is Updates.ManualResult.Available -> {
                                available = result.info
                                onOfferFound(result.info)
                            }
                            is Updates.ManualResult.UpToDate -> {
                                available = null
                                status = "Up to date (${result.latest.versionName})."
                            }
                            Updates.ManualResult.Failed -> {
                                status = "Couldn't reach GitHub."
                            }
                        }
                        checking = false
                    }
                },
            ) {
                Text("Check now")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { Updates.openReleasesPage(context) }) {
                    Text("Releases")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}
