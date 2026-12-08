package com.example.jarvisoffline.call

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.speech.tts.TextToSpeech
import android.telecom.TelecomManager
import android.util.Log
import java.io.File
import java.util.Locale

/**
 * Answers an incoming call when permitted, speaks a busy message addressing
 * the caller with the configured user title context, records audio for the
 * caller's message via MediaRecorder, and plays back stored recordings via
 * MediaPlayer.
 */
class JarvisCallAssistantController(private val context: Context) {

    private var textToSpeech: TextToSpeech? = null
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentRecordingPath: String? = null

    fun answerCallIfPermitted(telecomManager: TelecomManager?): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                telecomManager?.acceptRingingCall()
                true
            } else {
                false
            }
        } catch (e: SecurityException) {
            Log.w("JarvisCallAssistant", "Missing ANSWER_PHONE_CALLS permission", e)
            false
        }
    }

    fun speakBusyMessage(userTitle: String, wakeName: String, onDone: (() -> Unit)? = null) {
        if (textToSpeech == null) {
            textToSpeech = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    speakInternal(userTitle, wakeName, onDone)
                } else {
                    onDone?.invoke()
                }
            }
        } else {
            speakInternal(userTitle, wakeName, onDone)
        }
    }

    private fun speakInternal(userTitle: String, wakeName: String, onDone: (() -> Unit)?) {
        val message = "Hello, this is $wakeName, the voice assistant for $userTitle. " +
            "$userTitle cannot take your call right now. Please leave a message after the tone."
        textToSpeech?.language = Locale.getDefault()
        textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "busy_message_utterance")
        onDone?.invoke()
    }

    fun startRecordingCallerMessage(outputDir: File): String? {
        return try {
            if (!outputDir.exists()) outputDir.mkdirs()
            val fileName = "caller_msg_${System.currentTimeMillis()}.3gp"
            val outputFile = File(outputDir, fileName)
            currentRecordingPath = outputFile.absolutePath

            mediaRecorder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setOutputFile(currentRecordingPath)
                prepare()
                start()
            }
            currentRecordingPath
        } catch (e: Exception) {
            Log.e("JarvisCallAssistant", "Failed to start recording", e)
            null
        }
    }

    fun stopRecordingCallerMessage(): String? {
        return try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            currentRecordingPath
        } catch (e: Exception) {
            Log.e("JarvisCallAssistant", "Failed to stop recording", e)
            null
        }
    }

    fun playbackRecording(path: String, onCompletion: (() -> Unit)? = null) {
        releasePlayer()
        mediaPlayer = MediaPlayer().apply {
            setDataSource(path)
            setOnCompletionListener {
                onCompletion?.invoke()
                releasePlayer()
            }
            prepare()
            start()
        }
    }

    fun stopPlayback() {
        releasePlayer()
    }

    private fun releasePlayer() {
        mediaPlayer?.apply {
            if (isPlaying) stop()
            release()
        }
        mediaPlayer = null
    }

    fun shutdown() {
        releasePlayer()
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }
}
