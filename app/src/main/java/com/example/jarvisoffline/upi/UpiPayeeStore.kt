package com.example.jarvisoffline.upi

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class UpiPayee(
    val name: String,
    val vpa: String
)

/**
 * Stores saved UPI payees (name + VPA) as a JSON array in SharedPreferences.
 * Add/delete operations are expected to be gated behind PIN verification by
 * the caller (e.g. MainActivity / UpiPaymentRouter) before invocation.
 */
class UpiPayeeStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "jarvis_upi_payees"
        private const val KEY_PAYEES_JSON = "payees_json"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun listPayees(): List<UpiPayee> {
        val raw = prefs.getString(KEY_PAYEES_JSON, "[]") ?: "[]"
        val array = JSONArray(raw)
        val result = mutableListOf<UpiPayee>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(UpiPayee(obj.getString("name"), obj.getString("vpa")))
        }
        return result
    }

    fun addPayee(name: String, vpa: String) {
        val current = listPayees().toMutableList()
        current.removeAll { it.name.equals(name, ignoreCase = true) }
        current.add(UpiPayee(name, vpa))
        persist(current)
    }

    fun deletePayee(name: String): Boolean {
        val current = listPayees().toMutableList()
        val removed = current.removeAll { it.name.equals(name, ignoreCase = true) }
        if (removed) persist(current)
        return removed
    }

    fun findPayee(name: String): UpiPayee? =
        listPayees().firstOrNull { it.name.equals(name, ignoreCase = true) }

    private fun persist(payees: List<UpiPayee>) {
        val array = JSONArray()
        payees.forEach { payee ->
            val obj = JSONObject()
            obj.put("name", payee.name)
            obj.put("vpa", payee.vpa)
            array.put(obj)
        }
        prefs.edit().putString(KEY_PAYEES_JSON, array.toString()).apply()
    }

    /** Builds a spoken-friendly summary, e.g. for "list payees" / "saved payee kaun kaun hai". */
    fun spokenSummary(): String {
        val payees = listPayees()
        return if (payees.isEmpty()) {
            "You have no saved payees yet."
        } else {
            "Saved payees are: " + payees.joinToString(", ") { it.name }
        }
    }
}
