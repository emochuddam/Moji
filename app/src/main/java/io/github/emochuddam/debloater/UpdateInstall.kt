package io.github.emochuddam.debloater

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File

private const val INSTALL_STATUS = "io.github.emochuddam.debloater.INSTALL_STATUS"

internal sealed interface InstallUpdateEvent {
    data class Confirm(val intent: Intent) : InstallUpdateEvent
    data class Finished(val message: String) : InstallUpdateEvent
}

internal val installUpdateEvents = MutableStateFlow<InstallUpdateEvent?>(null)

class UpdateInstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        installUpdateEvents.value = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirmation != null) InstallUpdateEvent.Confirm(confirmation)
                else InstallUpdateEvent.Finished("Android did not provide an installation confirmation.")
            }
            PackageInstaller.STATUS_SUCCESS -> InstallUpdateEvent.Finished("Update installed.")
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallUpdateEvent.Finished("Installation was canceled.")
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallUpdateEvent.Finished("Android blocked this installation. Check Moji’s install permission.")
            else -> InstallUpdateEvent.Finished("Android could not install the update.")
        }
    }
}

internal suspend fun installDownloadedUpdate(context: Context, apk: File) = withContext(Dispatchers.IO) {
    check(context.packageManager.canRequestPackageInstalls())
    val installer = context.packageManager.packageInstaller
    val parameters = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(context.packageName)
        setSize(apk.length())
        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
    }
    val sessionId = installer.createSession(parameters)
    try {
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val callback = PendingIntent.getBroadcast(
                context, sessionId, Intent(context, UpdateInstallReceiver::class.java).setAction(INSTALL_STATUS),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(callback.intentSender)
        }
    } catch (error: Exception) {
        runCatching { installer.abandonSession(sessionId) }
        throw error
    }
}
