package com.example.jarvisoffline.call

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.example.jarvisoffline.JarvisApplication
import com.example.jarvisoffline.R
import com.example.jarvisoffline.settings.JarvisSettingsManager
import java.io.File

/**
 * Foreground service that keeps Jarvis's call-guard behavior alive in the
 * background: tracks RINGING / OFFHOOK / IDLE states, triggers the repeat
 * caller guard, and coordinates [JarvisCallAssistantController] for
 * busy-message playback and caller message recording.
 */
class CallMonitorService : Service() {

    companion object {
        const val ACTION_CALL_STATE_CHANGED = "com.example.jarvisoffline.ACTION_CALL_STATE_CHANGED"
        const val EXTRA_CALL_STATE = "extra_call_state"
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        private const val NOTIFICATION_ID = 4821
    }

    private lateinit var repeatCallerGuard: RepeatCallerGuard
    private lateinit var callAssistantController: JarvisCallAssistantController
    private lateinit var settingsManager: JarvisSettingsManager

    private var ringingStartedAtMillis: Long = 0L
    private var activeNumber: String? = null

    override fun onCreate() {
        super.onCreate()
        repeatCallerGuard = RepeatCallerGuard(applicationContext)
        callAssistantController = JarvisCallAssistantController(applicationContext)
        settingsManager = JarvisSettingsManager(applicationContext)
        startForeground(NOTIFICATION_ID, buildStandbyNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CALL_STATE_CHANGED) {
            val state = intent.getStringExtra(EXTRA_CALL_STATE)
            val number = intent.getStringExtra(EXTRA_PHONE_NUMBER)
            handleCallState(state, number)
        }
        return START_STICKY
    }

    private fun handleCallState(state: String?, number: String?) {
        if (!settingsManager.backgroundGuardEnabled) return

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                ringingStartedAtMillis = System.currentTimeMillis()
                activeNumber = number
                if (number != null && repeatCallerGuard.isRepeatCallWithinWindow(number)) {
                    callAssistantController.speakBusyMessage(
                        userTitle = settingsManager.userTitle,
                        wakeName = settingsManager.wakeName
                    )
                }
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                val number = activeNumber
                if (number != null) {
                    val recordingsDir = File(filesDir, "call_recordings")
                    val path = callAssistantController.startRecordingCallerMessage(recordingsDir)
                    if (path != null) {
                        repeatCallerGuard.addCallNote(
                            CallNote(
                                phoneNumber = number,
                                timestampMillis = System.currentTimeMillis(),
                                recordingPath = path,
                                heard = false
                            )
                        )
                    }
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                callAssistantController.stopRecordingCallerMessage()
                activeNumber = null
            }
        }
    }

    private fun buildStandbyNotification(): Notification {
        val channelId = JarvisApplication.CHANNEL_CALL_GUARD
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Call guard active — standing by")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        callAssistantController.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
