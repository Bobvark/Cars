package com.diygarage.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.diygarage.app.data.local.SecurePrefs
import com.diygarage.app.data.local.dao.MaintenanceTaskDao
import com.diygarage.app.data.local.dao.PartsInventoryDao
import com.diygarage.app.data.local.dao.ServiceLogDao
import com.diygarage.app.data.local.dao.VehicleDao
import com.diygarage.app.data.local.entity.ServiceLogEntity
import com.diygarage.app.domain.MaintenanceCalculator
import com.diygarage.app.domain.TaskUrgency
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MaintenanceAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val securePrefs: SecurePrefs
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleDailyWork() {
        val settings = securePrefs.current()
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, settings.reminderHour)
            set(Calendar.MINUTE, settings.reminderMinute)
            set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val initialDelayMs = target.timeInMillis - now.timeInMillis

        val work = PeriodicWorkRequestBuilder<DailyMaintenanceWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "daily_maintenance_check",
            ExistingPeriodicWorkPolicy.UPDATE,
            work
        )
    }

    fun scheduleCustomTaskAlarm(
        taskId: Long,
        vehicleId: Long,
        triggerAtMillis: Long,
        title: String,
        body: String
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(NotificationHelper.EXTRA_TASK_ID, taskId)
            putExtra(NotificationHelper.EXTRA_VEHICLE_ID, vehicleId)
            putExtra(NotificationHelper.EXTRA_TITLE, title)
            putExtra(NotificationHelper.EXTRA_BODY, body)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }
}

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var notificationHelper: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)
        val vehicleId = intent.getLongExtra(NotificationHelper.EXTRA_VEHICLE_ID, -1L)
        val title = intent.getStringExtra(NotificationHelper.EXTRA_TITLE) ?: "Maintenance Reminder"
        val body = intent.getStringExtra(NotificationHelper.EXTRA_BODY) ?: "Scheduled DIY maintenance is due."
        notificationHelper.showMaintenanceReminder(
            notificationId = taskId.toInt().coerceAtLeast(1),
            taskId = taskId,
            vehicleId = vehicleId,
            title = title,
            body = body
        )
    }
}

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var taskDao: MaintenanceTaskDao
    @Inject lateinit var vehicleDao: VehicleDao
    @Inject lateinit var serviceLogDao: ServiceLogDao
    @Inject lateinit var partsInventoryDao: PartsInventoryDao
    @Inject lateinit var notificationHelper: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)
        val notificationId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        if (taskId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val task = taskDao.getTaskById(taskId) ?: return@launch
                when (intent.action) {
                    NotificationHelper.ACTION_SNOOZE_WEEK -> {
                        val nextWeek = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(7)
                        taskDao.updateTask(task.copy(snoozedUntilEpochMillis = nextWeek))
                    }
                    NotificationHelper.ACTION_MARK_DONE -> {
                        val vehicle = vehicleDao.getVehicleById(task.vehicleId)
                        val odo = vehicle?.currentOdometer ?: task.lastCompletedOdometer ?: 0
                        val now = System.currentTimeMillis()
                        taskDao.updateTask(
                            task.copy(
                                lastCompletedDate = now,
                                lastCompletedOdometer = odo,
                                snoozedUntilEpochMillis = null
                            )
                        )
                        serviceLogDao.insertLog(
                            ServiceLogEntity(
                                vehicleId = task.vehicleId,
                                taskId = task.id,
                                taskTitle = task.title,
                                completedDate = now,
                                odometer = odo,
                                notes = "Marked done from notification"
                            )
                        )
                        task.consumablePartNumber?.takeIf { it.isNotBlank() }?.let { part ->
                            partsInventoryDao.decrementQuantity(part, task.consumableQuantityUsed)
                        }
                    }
                }
                if (notificationId >= 0) {
                    notificationHelper.cancel(notificationId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var alarmScheduler: MaintenanceAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            alarmScheduler.scheduleDailyWork()
        }
    }
}

@HiltWorker
class DailyMaintenanceWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val vehicleDao: VehicleDao,
    private val taskDao: MaintenanceTaskDao,
    private val partsInventoryDao: PartsInventoryDao,
    private val notificationHelper: NotificationHelper
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()
        val vehicles = vehicleDao.getAllVehiclesOnce().filter { !it.isArchived }.associateBy { it.id }
        val tasks = taskDao.getAllTasksOnce()

        for (task in tasks) {
            val vehicle = vehicles[task.vehicleId] ?: continue
            if (task.snoozedUntilEpochMillis != null && task.snoozedUntilEpochMillis > now) continue
            val status = MaintenanceCalculator.computeDueStatus(task, vehicle.currentOdometer, now)
            if (status.urgency == TaskUrgency.OVERDUE || status.urgency == TaskUrgency.DUE_SOON) {
                notificationHelper.showMaintenanceReminder(
                    notificationId = task.id.toInt(),
                    taskId = task.id,
                    vehicleId = vehicle.id,
                    title = "[${vehicle.nickname}] ${task.title}",
                    body = "${status.summaryText} (Current: ${vehicle.currentOdometer} mi)"
                )
            }
        }

        val inventory = partsInventoryDao.getAllInventoryOnce()
        for (part in inventory) {
            if (part.quantity <= part.lowStockThreshold) {
                notificationHelper.showLowInventoryAlert(part.partNumber, part.name, part.quantity)
            }
        }
        return Result.success()
    }
}
