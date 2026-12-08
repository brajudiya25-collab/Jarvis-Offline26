package com.example.jarvisoffline.security

import android.app.Activity
import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.TextView
import com.example.jarvisoffline.R

/**
 * Shows the PIN gate dialog, wiring both manual numeric entry and the
 * "SPEAK PIN" voice entry path (via [VoicePinSessionBridge]).
 */
class PinGateHelper(
    private val activity: Activity,
    private val pinSecurityManager: PinSecurityManager,
    private val onUnlocked: () -> Unit,
    private val onCancelled: (() -> Unit)? = null,
    private val startSpeechForPin: ((onResult: (String) -> Unit) -> Unit)? = null
) {

    private var dialog: AlertDialog? = null
    private val voicePinSessionBridge = VoicePinSessionBridge()

    fun show() {
        val view: View = LayoutInflater.from(activity).inflate(R.layout.dialog_pin_gate, null)
        val editPin = view.findViewById<EditText>(R.id.editPin)
        val txtError = view.findViewById<TextView>(R.id.txtPinError)
        val btnSpeakPin = view.findViewById<View>(R.id.btnSpeakPin)
        val btnSubmitPin = view.findViewById<View>(R.id.btnSubmitPin)

        dialog = AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setView(view)
            .setCancelable(true)
            .setOnCancelListener { onCancelled?.invoke() }
            .create()

        fun attemptPin(raw: String) {
            if (pinSecurityManager.isLockedOut()) {
                showError(txtError, activity.getString(R.string.pin_locked_message))
                return
            }
            when (val result = pinSecurityManager.verifyPin(raw)) {
                is PinSecurityManager.PinResult.Success -> {
                    dialog?.dismiss()
                    onUnlocked()
                }
                is PinSecurityManager.PinResult.Failure -> {
                    showError(txtError, "Incorrect PIN. ${result.attemptsRemaining} attempt(s) left.")
                }
                is PinSecurityManager.PinResult.LockedOut -> {
                    showError(txtError, activity.getString(R.string.pin_locked_message))
                }
            }
        }

        btnSubmitPin.setOnClickListener {
            attemptPin(editPin.text?.toString().orEmpty())
        }

        btnSpeakPin.setOnClickListener {
            val recognizer = startSpeechForPin
            if (recognizer == null) {
                showError(txtError, "Voice PIN entry unavailable right now.")
                return@setOnClickListener
            }
            recognizer { spokenText ->
                val parsedDigits = voicePinSessionBridge.parseSpokenPin(spokenText)
                if (parsedDigits.isNullOrEmpty()) {
                    showError(txtError, "Could not understand spoken PIN. Try again.")
                } else {
                    editPin.setText(parsedDigits)
                    attemptPin(parsedDigits)
                }
            }
        }

        dialog?.show()
    }

    fun dismiss() {
        dialog?.dismiss()
    }

    private fun showError(txtError: TextView, message: String) {
        txtError.text = message
        txtError.visibility = View.VISIBLE
    }
}
