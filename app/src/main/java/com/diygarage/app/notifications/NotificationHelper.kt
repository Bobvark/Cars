package com.diygarage.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.diygarage.app.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannels() {
        val maintenanceChannel = NotificationChannel(
            CHANNEL_MAINTENANCE,
            "Maintenance Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Scheduled 9:00 AM reminders for upcoming/overdue maintenance and low parts inventory"
        }

        val urgentChannel = NotificationChannel(
            CHANNEL_URGENT,
            "Urgent Vehicle Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority alerts for new OBD2 trouble codes, overheating coolant, or failing battery/alternator voltage"
            enableVibration(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), null)
        }

        manager.createNotificationChannel(maintenanceChannel)
        manager.createNotificationChannel(urgentChannel)
    }

    fun showMaintenanceReminder(
        notificationId: Int,
        taskId: Long,
        vehicleId: Long,
        title: String,
        body: String
    ) {
        ensureChannels()
        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_VEHICLE_ID, vehicleId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 10_000,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_SNOOZE_WEEK
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 20_000,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_MARK_DONE
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MAINTENANCE)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .addAction(0, "Snooze 1 Week", snoozeIntent)
            .addAction(0, "Mark Done", doneIntent)
            .build()

        manager.notify(notificationId, notification)
    }

    fun showLowInventoryAlert(partNumber: String, name: String, quantity: Int) {
        ensureChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_MAINTENANCE)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Low Parts Shelf Stock: $name")
            .setContentText("Part $partNumber has $quantity remaining. Restock soon.")
            .setAutoCancel(true)
            .build()
        manager.notify(partNumber.hashCode(), notification)
    }

    fun showUrgentAlert(vehicleId: Long, title: String, message: String) {
        ensureChannels()
        val openIntent = PendingIntent.getActivity(
            context,
            vehicleId.toInt() + 50_000,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_VEHICLE_ID, vehicleId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_URGENT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        manager.notify((vehicleId.toInt() + 90_000), notification)
    }

    fun cancel(notificationId: Int) {
        manager.cancel(notificationId)
    }

    companion object {
        const val CHANNEL_MAINTENANCE = "maintenance_reminders"
        const val CHANNEL_URGENT = "urgent_vehicle_alerts"
        const val ACTION_SNOOZE_WEEK = "com.diygarage.app.ACTION_SNOOZE_WEEK"
        const val ACTION_MARK_DONE = "com.diygarage.app.ACTION_MARK_DONE"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_VEHICLE_ID = "extra_vehicle_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
    }
}
