package com.example.jarvisoffline

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class JarvisApplication : Application() {

    companion object {
        const val CHANNEL_CALL_GUARD = "jarvis_call_guard_channel"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_CALL_GUARD,
                "Jarvis Call Guard",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Jarvis call monitoring active in the background"
            }
            manager?.createNotificationChannel(channel)
        }
    }
}
