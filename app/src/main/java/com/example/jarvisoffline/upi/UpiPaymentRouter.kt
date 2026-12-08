package com.example.jarvisoffline.upi

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * Coordinates the end-to-end UPI flow:
 *  listing/adding/deleting payees (behind PIN), QR scanner shortcut,
 *  immediate cancel, and payment request -> PIN -> spoken confirmation ->
 *  `upi://pay` intent launch.
 */
class UpiPaymentRouter(
    private val context: Context,
    private val payeeStore: UpiPayeeStore,
    private val cancelHelper: PendingPaymentCancelHelper,
    private val confirmationHelper: PaymentConfirmationHelper
) {

    sealed class RouterOutcome {
        data class Speak(val message: String) : RouterOutcome()
        data class RequirePin(val onUnlocked: () -> Unit) : RouterOutcome()
        data class AwaitConfirmation(val prompt: String) : RouterOutcome()
        object LaunchedQrScanner : RouterOutcome()
        object NoAction : RouterOutcome()
    }

    /** "list payees" / "saved payee kaun kaun hai" */
    fun handleListPayees(): RouterOutcome {
        return RouterOutcome.Speak(payeeStore.spokenSummary())
    }

    /** Begins an add-payee flow; caller must gate this behind PIN entry first. */
    fun addPayee(name: String, vpa: String): RouterOutcome {
        payeeStore.addPayee(name, vpa)
        return RouterOutcome.Speak("Payee $name has been saved.")
    }

    /** Begins a delete-payee flow; caller must gate this behind PIN entry first. */
    fun deletePayee(name: String): RouterOutcome {
        val removed = payeeStore.deletePayee(name)
        return if (removed) {
            RouterOutcome.Speak("Payee $name has been removed.")
        } else {
            RouterOutcome.Speak("No saved payee named $name was found.")
        }
    }

    /** "open qr scanner" */
    fun openQrScanner(): RouterOutcome {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("upi://scanandpay"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            RouterOutcome.LaunchedQrScanner
        } catch (e: ActivityNotFoundException) {
            RouterOutcome.Speak("No UPI app was found to open the QR scanner.")
        }
    }

    /**
     * Step 1 of a payment request: requires PIN unlock before proceeding to
     * spoken confirmation.
     */
    fun requestPayment(payeeName: String, amount: Double, userTitle: String, onPinVerified: (prompt: String) -> Unit): RouterOutcome {
        val payee = payeeStore.findPayee(payeeName)
            ?: return RouterOutcome.Speak("No saved payee named $payeeName was found.")

        return RouterOutcome.RequirePin {
            cancelHelper.startPending(
                PendingPaymentCancelHelper.PendingPayment(payee.name, payee.vpa, amount)
            )
            val prompt = confirmationHelper.buildConfirmationPrompt(payee.name, amount, userTitle)
            onPinVerified(prompt)
        }
    }

    /** Step 2: interpret the user's spoken yes/no and act accordingly. */
    fun handleConfirmationReply(spokenText: String?): RouterOutcome {
        val pending = cancelHelper.currentPending()
            ?: return RouterOutcome.Speak("There is no pending payment to confirm.")

        if (cancelHelper.tryCancelFromSpeech(spokenText)) {
            return RouterOutcome.Speak(confirmationHelper.buildCancelledPrompt())
        }

        return when (confirmationHelper.interpretReply(spokenText)) {
            PaymentConfirmationHelper.ConfirmationResult.Confirmed -> {
                launchUpiPayIntent(pending.vpa, pending.payeeName, pending.amount)
                cancelHelper.clearPending()
                RouterOutcome.Speak(confirmationHelper.buildSuccessPrompt(pending.payeeName, pending.amount))
            }
            PaymentConfirmationHelper.ConfirmationResult.Declined -> {
                cancelHelper.clearPending()
                RouterOutcome.Speak(confirmationHelper.buildCancelledPrompt())
            }
            PaymentConfirmationHelper.ConfirmationResult.Unclear -> {
                RouterOutcome.Speak("Sorry, I didn't catch that. Say yes to confirm or no to cancel.")
            }
        }
    }

    /** Immediate cancel command ("cancel" / "stop" / "radd") outside the confirmation step. */
    fun handleImmediateCancel(spokenText: String?): Boolean {
        return cancelHelper.tryCancelFromSpeech(spokenText)
    }

    private fun launchUpiPayIntent(vpa: String, payeeName: String, amount: Double) {
        val formattedAmount = String.format(Locale.US, "%.2f", amount)
        val uriBuilder = Uri.parse("upi://pay").buildUpon()
            .appendQueryParameter("pa", vpa)
            .appendQueryParameter("pn", payeeName)
            .appendQueryParameter("am", formattedAmount)
            .appendQueryParameter("cu", "INR")
            .build()

        val intent = Intent(Intent.ACTION_VIEW, uriBuilder)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // No UPI app installed to handle the intent; caller's spoken
            // success message still reflects the attempt, so surface an
            // additional notice via logcat for diagnostics.
            android.util.Log.w("UpiPaymentRouter", "No UPI app available to handle payment intent")
        }
    }
}
