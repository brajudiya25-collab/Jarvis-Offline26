package com.example.jarvisoffline.upi

import java.util.Locale

/**
 * Builds the spoken confirmation prompt ("Confirm payment of ₹500 to Ravi?")
 * and interprets the user's spoken yes/no reply, across English and
 * Hindi/Hinglish phrasing.
 */
class PaymentConfirmationHelper {

    private val yesWords = setOf("yes", "confirm", "haan", "ha", "theek hai", "ok", "okay", "karo")
    private val noWords = setOf("no", "nahi", "cancel", "stop", "radd", "mat karo")

    fun buildConfirmationPrompt(payeeName: String, amount: Double, userTitle: String): String {
        val formattedAmount = formatAmount(amount)
        return "$userTitle, confirm payment of $formattedAmount to $payeeName? Say yes or no."
    }

    fun buildSuccessPrompt(payeeName: String, amount: Double): String {
        return "Payment of ${formatAmount(amount)} to $payeeName has been initiated."
    }

    fun buildCancelledPrompt(): String = "Payment cancelled."

    sealed class ConfirmationResult {
        object Confirmed : ConfirmationResult()
        object Declined : ConfirmationResult()
        object Unclear : ConfirmationResult()
    }

    fun interpretReply(spokenText: String?): ConfirmationResult {
        if (spokenText.isNullOrBlank()) return ConfirmationResult.Unclear
        val normalized = spokenText.trim().lowercase(Locale.getDefault())

        val saysYes = yesWords.any { normalized.contains(it) }
        val saysNo = noWords.any { normalized.contains(it) }

        return when {
            saysNo -> ConfirmationResult.Declined
            saysYes -> ConfirmationResult.Confirmed
            else -> ConfirmationResult.Unclear
        }
    }

    private fun formatAmount(amount: Double): String {
        val rounded = if (amount == amount.toLong().toDouble()) {
            amount.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", amount)
        }
        return "₹$rounded"
    }
}
