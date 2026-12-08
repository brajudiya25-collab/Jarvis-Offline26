package com.example.jarvisoffline.upi

/**
 * Tracks whether a UPI payment flow is currently pending confirmation, and
 * recognizes immediate cancel phrases in English/Hindi/Hinglish so the user
 * can abort a payment mid-flow with a single word.
 */
class PendingPaymentCancelHelper {

    private val cancelPhrases = setOf(
        "cancel", "stop", "radd", "band karo", "rok do", "nahi", "no"
    )

    @Volatile
    private var pendingPayment: PendingPayment? = null

    data class PendingPayment(
        val payeeName: String,
        val vpa: String,
        val amount: Double
    )

    fun startPending(payment: PendingPayment) {
        pendingPayment = payment
    }

    fun clearPending() {
        pendingPayment = null
    }

    fun hasPending(): Boolean = pendingPayment != null

    fun currentPending(): PendingPayment? = pendingPayment

    /**
     * Returns true if [spokenText] matches a cancel phrase AND a payment was
     * actually pending (and clears it as a side effect).
     */
    fun tryCancelFromSpeech(spokenText: String?): Boolean {
        if (spokenText.isNullOrBlank()) return false
        val normalized = spokenText.trim().lowercase()
        val isCancelPhrase = cancelPhrases.any { phrase -> normalized.contains(phrase) }
        if (isCancelPhrase && pendingPayment != null) {
            pendingPayment = null
            return true
        }
        return false
    }
}
