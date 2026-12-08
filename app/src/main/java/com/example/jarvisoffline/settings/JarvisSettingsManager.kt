package com.example.jarvisoffline.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists all user-configurable Jarvis settings in a dedicated SharedPreferences file.
 */
class JarvisSettingsManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_settings_prefs"

        private const val KEY_WAKE_NAME = "wake_name"
        private const val KEY_USER_TITLE = "user_title"
        private const val KEY_LANGUAGE_TAG = "language_tag"
        private const val KEY_VOICE_MODE = "voice_mode"
        private const val KEY_BACKGROUND_GUARD = "background_guard_enabled"
        private const val KEY_AI_ENDPOINT = "ai_endpoint_url"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AI_MODEL = "ai_model_name"

        const val DEFAULT_WAKE_NAME = "Jarvis"
        const val DEFAULT_USER_TITLE = "Boss"
        const val DEFAULT_LANGUAGE_TAG = "en-IN"
        const val DEFAULT_VOICE_MODE = "AUTO"

        val SUPPORTED_LANGUAGES = listOf("en-IN", "hi-IN", "gu-IN")
        val SUPPORTED_VOICE_MODES = listOf("AUTO", "MALE", "FEMALE", "PERSONAL")
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var wakeName: String
        get() = prefs.getString(KEY_WAKE_NAME, DEFAULT_WAKE_NAME) ?: DEFAULT_WAKE_NAME
        set(value) = prefs.edit().putString(KEY_WAKE_NAME, value).apply()

    var userTitle: String
        get() = prefs.getString(KEY_USER_TITLE, DEFAULT_USER_TITLE) ?: DEFAULT_USER_TITLE
        set(value) = prefs.edit().putString(KEY_USER_TITLE, value).apply()

    var languageTag: String
        get() = prefs.getString(KEY_LANGUAGE_TAG, DEFAULT_LANGUAGE_TAG) ?: DEFAULT_LANGUAGE_TAG
        set(value) = prefs.edit().putString(KEY_LANGUAGE_TAG, value).apply()

    var voiceMode: String
        get() = prefs.getString(KEY_VOICE_MODE, DEFAULT_VOICE_MODE) ?: DEFAULT_VOICE_MODE
        set(value) = prefs.edit().putString(KEY_VOICE_MODE, value).apply()

    var backgroundGuardEnabled: Boolean
        get() = prefs.getBoolean(KEY_BACKGROUND_GUARD, true)
        set(value) = prefs.edit().putBoolean(KEY_BACKGROUND_GUARD, value).apply()

    var aiEndpointUrl: String
        get() = prefs.getString(KEY_AI_ENDPOINT, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AI_ENDPOINT, value).apply()

    var aiApiKey: String
        get() = prefs.getString(KEY_AI_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AI_API_KEY, value).apply()

    var aiModelName: String
        get() = prefs.getString(KEY_AI_MODEL, "gpt-4o-mini") ?: "gpt-4o-mini"
        set(value) = prefs.edit().putString(KEY_AI_MODEL, value).apply()

    fun isAiWorkerConfigured(): Boolean =
        aiEndpointUrl.isNotBlank() && aiApiKey.isNotBlank()
}
