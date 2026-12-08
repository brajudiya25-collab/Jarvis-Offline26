package com.example.jarvisoffline.core

import android.media.MediaPlayer
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.example.jarvisoffline.ai.AiTaskDispatcher
import com.example.jarvisoffline.upi.PendingPaymentCancelHelper

/**
 * Single kill-switch that stops every active Jarvis subsystem in one shot:
 * the speech recognizer, TTS engine, any media playback, the active AI
 * coroutine job, and clears any pending payment / confirmation state.
 */
class EmergencyStopController(
    private val speechRecognizerProvider: () -> SpeechRecognizer?,
    private val textToSpeechProvider: () -> TextToSpeech?,
    private val mediaPlayerProvider: () -> MediaPlayer?,
    private val aiTaskDispatcher: AiTaskDispatcher?,
    private val pendingPaymentCancelHelper: PendingPaymentCancelHelper?
) {

    fun stopAll() {
        stopSpeechRecognizer()
        stopTextToSpeech()
        stopMediaPlayer()
        aiTaskDispatcher?.cancelActiveTask()
        pendingPaymentCancelHelper?.clearPending()
    }

    private fun stopSpeechRecognizer() {
        try {
            speechRecognizerProvider()?.apply {
                stopListening()
                cancel()
            }
        } catch (_: Exception) {
        }
    }

    private fun stopTextToSpeech() {
        try {
            textToSpeechProvider()?.apply {
                stop()
            }
        } catch (_: Exception) {
        }
    }

    private fun stopMediaPlayer() {
        try {
            mediaPlayerProvider()?.apply {
                if (isPlaying) stop()
            }
        } catch (_: Exception) {
        }
    }
}
