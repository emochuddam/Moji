package io.github.emochuddam.debloater

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

internal fun showUpdateNotification(context: Context, update: ReleaseUpdate) {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return

    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return
    val channel = "moji_updates"
    manager.createNotificationChannel(NotificationChannel(channel, "Moji updates", NotificationManager.IMPORTANCE_DEFAULT))
    val link = PendingIntent.getActivity(
        context, 0, Intent(Intent.ACTION_VIEW, Uri.parse(update.url)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    manager.notify(1, Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.dragon_icon)
        .setContentTitle("Moji update available")
        .setContentText("Version ${update.version} is ready to download on GitHub.")
        .setContentIntent(link)
        .setAutoCancel(true)
        .build())
}
