package com.example.jarvisoffline.call

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class CallNote(
    val phoneNumber: String,
    val timestampMillis: Long,
    val recordingPath: String?,
    val heard: Boolean
)

/**
 * Tracks whether the same phone number has called again within a 60,000 ms
 * (1 minute) window, and persists call notes / recording metadata with a
 * heard/unheard flag so the UI can show unread badges.
 */
class RepeatCallerGuard(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_repeat_caller_guard"
        private const val KEY_LAST_CALL_PREFIX = "last_call_"
        private const val KEY_NOTES_JSON = "call_notes_json"
        const val REPEAT_WINDOW_MILLIS = 60_000L
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Returns true if [phoneNumber] previously called within the last
     * [REPEAT_WINDOW_MILLIS] milliseconds, and records this call's timestamp
     * for the next check.
     */
    fun isRepeatCallWithinWindow(phoneNumber: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val key = KEY_LAST_CALL_PREFIX + sanitize(phoneNumber)
        val lastCallTime = prefs.getLong(key, 0L)
        prefs.edit().putLong(key, nowMillis).apply()

        if (lastCallTime == 0L) return false
        return (nowMillis - lastCallTime) <= REPEAT_WINDOW_MILLIS
    }

    fun addCallNote(note: CallNote) {
        val notes = listNotes().toMutableList()
        notes.add(0, note)
        persistNotes(notes)
    }

    fun listNotes(): List<CallNote> {
        val raw = prefs.getString(KEY_NOTES_JSON, "[]") ?: "[]"
        val array = JSONArray(raw)
        val result = mutableListOf<CallNote>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                CallNote(
                    phoneNumber = obj.getString("phoneNumber"),
                    timestampMillis = obj.getLong("timestampMillis"),
                    recordingPath = obj.optString("recordingPath", null),
                    heard = obj.optBoolean("heard", false)
                )
            )
        }
        return result
    }

    fun markHeard(timestampMillis: Long, phoneNumber: String) {
        val notes = listNotes().map {
            if (it.timestampMillis == timestampMillis && it.phoneNumber == phoneNumber) {
                it.copy(heard = true)
            } else it
        }
        persistNotes(notes)
    }

    fun unheardCount(): Int = listNotes().count { !it.heard }

    private fun persistNotes(notes: List<CallNote>) {
        val array = JSONArray()
        notes.forEach { note ->
            val obj = JSONObject()
            obj.put("phoneNumber", note.phoneNumber)
            obj.put("timestampMillis", note.timestampMillis)
            obj.put("recordingPath", note.recordingPath)
            obj.put("heard", note.heard)
            array.put(obj)
        }
        prefs.edit().putString(KEY_NOTES_JSON, array.toString()).apply()
    }

    private fun sanitize(phoneNumber: String): String =
        phoneNumber.filter { it.isDigit() || it == '+' }
}
