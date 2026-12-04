package io.github.emochuddam.debloater

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal const val OPEN_UPDATE = "io.github.emochuddam.debloater.OPEN_UPDATE"
internal const val UPDATES_PREFS = "moji_updates"

@Synchronized
internal fun showUpdateNotification(context: Context, update: ReleaseUpdate) {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return
    val prefs = context.getSharedPreferences(UPDATES_PREFS, Context.MODE_PRIVATE)
    if (prefs.getInt("notified_version", 0) >= update.versionCode) return
    val channel = "moji_updates"
    manager.createNotificationChannel(NotificationChannel(channel, "Moji updates", NotificationManager.IMPORTANCE_DEFAULT))
    if (manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return
    val launch = Intent(context, MainActivity::class.java).setAction(OPEN_UPDATE)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val open = PendingIntent.getActivity(context, 0, launch,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    manager.notify(1, Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.dragon_icon)
        .setContentTitle("Moji update available")
        .setContentText("Version ${update.version} is ready to download.")
        .setContentIntent(open)
        .addAction(Notification.Action.Builder(null, "View update", open).build())
        .setAutoCancel(true)
        .build())
    prefs.edit().putInt("notified_version", update.versionCode).apply()
}

class UpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        ReleaseCheck().check().update?.let { showUpdateNotification(applicationContext, it) }
        Result.success()
    }
}

internal fun scheduleUpdateChecks(context: Context) {
    val request = PeriodicWorkRequestBuilder<UpdateWorker>(15, TimeUnit.MINUTES)
        .setInitialDelay(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("moji-update-check", ExistingPeriodicWorkPolicy.KEEP, request)
}
