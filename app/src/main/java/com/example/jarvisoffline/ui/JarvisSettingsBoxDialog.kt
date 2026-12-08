package com.example.jarvisoffline.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import com.example.jarvisoffline.R
import com.example.jarvisoffline.security.PinSecurityManager
import com.example.jarvisoffline.settings.JarvisSettingsManager

/**
 * In-app HUD "Control Box" dialog: lets the user edit wake name, address
 * title, language, voice mode, AI worker configuration, and optionally
 * rotate the PIN. Also exposes a STOP ALL COMMANDS kill switch.
 */
class JarvisSettingsBoxDialog(
    private val activity: Activity,
    private val settingsManager: JarvisSettingsManager,
    private val pinSecurityManager: PinSecurityManager,
    private val onStopAllCommands: () -> Unit
) {

    private var dialog: AlertDialog? = null

    fun show() {
        val view: View = LayoutInflater.from(activity).inflate(R.layout.dialog_settings_box, null)

        val editWakeName = view.findViewById<EditText>(R.id.editWakeName)
        val editUserTitle = view.findViewById<EditText>(R.id.editUserTitle)
        val spinnerLanguage = view.findViewById<Spinner>(R.id.spinnerLanguage)
        val spinnerVoiceMode = view.findViewById<Spinner>(R.id.spinnerVoiceMode)
        val checkBackgroundGuard = view.findViewById<CheckBox>(R.id.checkBackgroundGuard)
        val editAiEndpoint = view.findViewById<EditText>(R.id.editAiEndpoint)
        val editAiApiKey = view.findViewById<EditText>(R.id.editAiApiKey)
        val editAiModel = view.findViewById<EditText>(R.id.editAiModel)
        val editNewPin = view.findViewById<EditText>(R.id.editNewPin)

        editWakeName.setText(settingsManager.wakeName)
        editUserTitle.setText(settingsManager.userTitle)
        editAiEndpoint.setText(settingsManager.aiEndpointUrl)
        editAiApiKey.setText(settingsManager.aiApiKey)
        editAiModel.setText(settingsManager.aiModelName)
        checkBackgroundGuard.isChecked = settingsManager.backgroundGuardEnabled

        val languageAdapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item,
            JarvisSettingsManager.SUPPORTED_LANGUAGES
        )
        spinnerLanguage.adapter = languageAdapter
        spinnerLanguage.setSelection(
            JarvisSettingsManager.SUPPORTED_LANGUAGES.indexOf(settingsManager.languageTag).coerceAtLeast(0)
        )

        val voiceModeAdapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item,
            JarvisSettingsManager.SUPPORTED_VOICE_MODES
        )
        spinnerVoiceMode.adapter = voiceModeAdapter
        spinnerVoiceMode.setSelection(
            JarvisSettingsManager.SUPPORTED_VOICE_MODES.indexOf(settingsManager.voiceMode).coerceAtLeast(0)
        )

        dialog = AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setView(view)
            .setCancelable(true)
            .create()

        view.findViewById<View>(R.id.btnSaveChanges).setOnClickListener {
            settingsManager.wakeName = editWakeName.text?.toString()?.trim().orEmpty()
                .ifBlank { JarvisSettingsManager.DEFAULT_WAKE_NAME }
            settingsManager.userTitle = editUserTitle.text?.toString()?.trim().orEmpty()
                .ifBlank { JarvisSettingsManager.DEFAULT_USER_TITLE }
            settingsManager.languageTag =
                spinnerLanguage.selectedItem as? String ?: JarvisSettingsManager.DEFAULT_LANGUAGE_TAG
            settingsManager.voiceMode =
                spinnerVoiceMode.selectedItem as? String ?: JarvisSettingsManager.DEFAULT_VOICE_MODE
            settingsManager.backgroundGuardEnabled = checkBackgroundGuard.isChecked
            settingsManager.aiEndpointUrl = editAiEndpoint.text?.toString()?.trim().orEmpty()
            settingsManager.aiApiKey = editAiApiKey.text?.toString()?.trim().orEmpty()
            settingsManager.aiModelName = editAiModel.text?.toString()?.trim().orEmpty()
                .ifBlank { "gpt-4o-mini" }

            val newPin = editNewPin.text?.toString()?.trim().orEmpty()
            if (newPin.isNotEmpty()) {
                if (newPin.length in 4..8 && newPin.all { it.isDigit() }) {
                    pinSecurityManager.setPin(newPin)
                }
            }

            dialog?.dismiss()
        }

        view.findViewById<View>(R.id.btnCancel).setOnClickListener {
            dialog?.dismiss()
        }

        view.findViewById<View>(R.id.btnStopAllCommands).setOnClickListener {
            onStopAllCommands()
            dialog?.dismiss()
        }

        dialog?.show()
    }
}
