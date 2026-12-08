package com.example.jarvisoffline.security

/**
 * Parses a spoken PIN utterance (English digits, English number words, or
 * Hindi/Hinglish number words) into a plain digit string, e.g.
 * "one two three four" -> "1234", "ek do teen char" -> "1234".
 */
class VoicePinSessionBridge {

    private val wordToDigit: Map<String, Char> = mapOf(
        // English digits
        "zero" to '0', "one" to '1', "two" to '2', "three" to '3', "four" to '4',
        "five" to '5', "six" to '6', "seven" to '7', "eight" to '8', "nine" to '9',
        // Hindi / Hinglish digits (romanized, common variants)
        "shunya" to '0', "sifar" to '0',
        "ek" to '1',
        "do" to '2', "dho" to '2',
        "teen" to '3', "tin" to '3',
        "char" to '4', "chaar" to '4',
        "paanch" to '5', "panch" to '5',
        "chhe" to '6', "che" to '6', "cheh" to '6',
        "saat" to '7', "sat" to '7',
        "aath" to '8', "aat" to '8',
        "nau" to '9', "nau" to '9'
    )

    /**
     * Returns a digit-only string extracted from [spokenText], or null if no
     * digits could be recognized at all.
     */
    fun parseSpokenPin(spokenText: String?): String? {
        if (spokenText.isNullOrBlank()) return null

        val tokens = spokenText
            .lowercase()
            .replace("-", " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val digits = StringBuilder()
        for (token in tokens) {
            val cleaned = token.trim('.', ',', '!', '?')
            when {
                cleaned.length == 1 && cleaned[0].isDigit() -> digits.append(cleaned[0])
                cleaned.all { it.isDigit() } && cleaned.isNotEmpty() -> digits.append(cleaned)
                wordToDigit.containsKey(cleaned) -> digits.append(wordToDigit.getValue(cleaned))
            }
        }

        return if (digits.isEmpty()) null else digits.toString()
    }
}
