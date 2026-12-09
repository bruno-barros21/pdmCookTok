package com.example.cooktok

import android.app.Application
import com.example.data.notifications.CookTokNotificationHelper
import com.example.data.notifications.NewContentSyncWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class CookTokApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CookTokNotificationHelper.createNotificationChannels(this)
        NewContentSyncWorker.schedulePeriodicSync(this)
    }
}
