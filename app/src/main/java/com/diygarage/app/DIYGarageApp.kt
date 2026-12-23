package com.diygarage.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.diygarage.app.notifications.MaintenanceAlarmScheduler
import com.diygarage.app.notifications.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DIYGarageApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var alarmScheduler: MaintenanceAlarmScheduler

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannels()
        alarmScheduler.scheduleDailyWork()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
