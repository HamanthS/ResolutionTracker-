package com.stride.resolutiontracker

import android.app.Application
import com.stride.resolutiontracker.alarm.AlarmScheduler
import com.stride.resolutiontracker.notification.NotificationHelper

class StrideApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        AlarmScheduler.rescheduleAll(this)
    }
}
