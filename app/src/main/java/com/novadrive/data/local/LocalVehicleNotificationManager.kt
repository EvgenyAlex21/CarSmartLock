package com.novadrive.data.local

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object LocalVehicleNotificationManager {

    fun notify(
        context: Context,
        store: LocalVehicleFeaturesStore,
        category: LocalNotificationCategory,
        notificationId: Int,
        title: String,
        message: String
    ): Boolean {
        if (!store.notificationEnabled(category)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false

        return runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Use one Android notification channel per category so users can also
            // mute a category in Android system settings, not only in NovaDrive.
            val channelId = "novadrive_vehicle_${category.key}"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, category.title, NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Уведомления NovaDrive: ${category.title.lowercase()}"
                    }
                )
            }
            NotificationManagerCompat.from(context).notify(
                notificationId,
                NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(com.novadrive.R.drawable.ic_notification_novadrive)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
            )
            true
        }.getOrDefault(false)
    }
}
