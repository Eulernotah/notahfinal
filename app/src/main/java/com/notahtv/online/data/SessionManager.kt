package com.notahtv.online.data

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("notah_tv_session", Context.MODE_PRIVATE)

    fun saveSession(
        dns: String,
        username: String,
        password: String,
        expDateUnix: String?,
        status: String?
    ) {
        prefs.edit()
            .putString(KEY_DNS, dns)
            .putString(KEY_USER, username)
            .putString(KEY_PASS, password)
            .putString(KEY_EXP, expDateUnix ?: "")
            .putString(KEY_STATUS, status ?: "Active")
            .apply()
    }

    fun isLoggedIn(): Boolean {
        return !getDns().isNullOrBlank() &&
            !getUsername().isNullOrBlank() &&
            !getPassword().isNullOrBlank()
    }

    fun getDns(): String? = prefs.getString(KEY_DNS, null)
    fun getUsername(): String? = prefs.getString(KEY_USER, null)
    fun getPassword(): String? = prefs.getString(KEY_PASS, null)
    fun getStatus(): String = prefs.getString(KEY_STATUS, "Ativo") ?: "Ativo"

    fun getFormattedExpDate(): String {
        val raw = prefs.getString(KEY_EXP, "") ?: ""
        val unix = raw.toLongOrNull() ?: return "Ilimitado"
        if (unix <= 0L) return "Ilimitado"
        return try {
            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
            sdf.format(Date(unix * 1000L))
        } catch (_: Exception) {
            "Ativo"
        }
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_DNS = "active_dns"
        private const val KEY_USER = "username"
        private const val KEY_PASS = "password"
        private const val KEY_EXP = "exp_date"
        private const val KEY_STATUS = "status"
    }
}
