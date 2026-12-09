package io.github.emochuddam.debloater

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun UpdateUi(model: DebloaterModel) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(UPDATES_PREFS, 0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.updateStatus.update?.let { showUpdateNotification(context, it) }
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("permission_requested", false)) {
            prefs.edit().putBoolean("permission_requested", true).apply()
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val scope = rememberCoroutineScope()
    var installing by rememberSaveable { mutableStateOf(false) }
    var installMessage by rememberSaveable { mutableStateOf("") }
    val installEvent by installUpdateEvents.collectAsState()
    LaunchedEffect(installEvent) {
        val event = installEvent ?: return@LaunchedEffect
        installUpdateEvents.compareAndSet(event, null)
        when (event) {
            is InstallUpdateEvent.Confirm -> runCatching { context.startActivity(event.intent) }.onFailure {
                installing = false
                installMessage = "Android could not show its installation confirmation."
            }.let { Unit }
            is InstallUpdateEvent.Finished -> {
                installing = false
                installMessage = event.message
            }
        }
    }
    fun openInstaller() {
        val ready = model.downloadState as? UpdateDownload.Ready ?: return
        if (installing) return
        installing = true
        scope.launch {
            try {
                installDownloadedUpdate(context.applicationContext, ready.file)
            } catch (cancelled: CancellationException) {
                installing = false
                throw cancelled
            } catch (_: Exception) {
                installing = false
                installMessage = "Moji could not start the Android install session."
            }
        }
    }
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) openInstaller()
        else installMessage = "Android needs permission to install updates from Moji."
    }

    if (!model.updateSheet) return
    val update = model.updateStatus.update
    val state = model.downloadState
    AlertDialog(
        onDismissRequest = { model.updateSheet = false },
        title = { Text(update?.let { "Moji ${it.version} update" } ?: "App updates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (state) {
                    UpdateDownload.Idle -> Text(if (update != null) "An update is available." else
                        if (model.checkingRelease || model.updateStatus.message.isBlank()) "Checking for updates…"
                        else model.updateStatus.message)
                    is UpdateDownload.Downloading -> {
                        val fraction = (state.copied.toDouble() / state.total).toFloat().coerceIn(0f, 1f)
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        Text(if (state.copied == state.total) "Verifying APK…" else "Downloading… ${(fraction * 100).toInt()}%")
                    }
                    is UpdateDownload.Ready -> Text(if (installing) "Waiting for Android to confirm the installation…"
                        else "Download verified. Install this update from Moji.")
                    is UpdateDownload.Failed -> Text(state.message)
                }
                if (update != null && update.notes.isNotBlank() &&
                    (state is UpdateDownload.Idle || state is UpdateDownload.Failed)) {
                    Text("What’s new", style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                    Text(update.notes, Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()))
                }
                if (installMessage.isNotBlank()) Text(installMessage)
            }
        },
        confirmButton = {
            when (state) {
                is UpdateDownload.Downloading -> TextButton(onClick = model::cancelUpdateDownload) { Text("Cancel download") }
                is UpdateDownload.Ready -> TextButton(enabled = !installing, onClick = {
                    installMessage = ""
                    if (context.packageManager.canRequestPackageInstalls()) openInstaller()
                    else runCatching {
                        installPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")))
                    }.onFailure { installMessage = "Android could not open the install permission screen." }
                }) { Text("Install update") }
                else -> if (update != null) TextButton(onClick = model::startUpdateDownload) {
                    Text(if (state is UpdateDownload.Failed) "Retry download" else "Download update")
                }
            }
        },
        dismissButton = { TextButton(onClick = { model.updateSheet = false }) { Text("Close") } }
    )
}
