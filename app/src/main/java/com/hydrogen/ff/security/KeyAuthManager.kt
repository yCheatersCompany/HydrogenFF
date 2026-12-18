package com.hydrogen.ff.security

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

object KeyAuthManager {
    private const val PREFS_NAME = "hff_sec_vault"
    private const val KEY_LICENSE_ENC = "lic_blob"

    private val validMasterHashes = setOf(
        sha256("HYDROGEN-VIP-2026"),
        sha256("FF-VIP-2026"),
        sha256("DJ-MASTER-KEY")
    )

    @SuppressLint("HardwareIds")
    fun getHwid(context: Context): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        val raw = "$androidId-${android.os.Build.MANUFACTURER}-${android.os.Build.MODEL}"
        return sha256(raw).substring(0, 16).uppercase()
    }

    fun validateAndSaveKey(context: Context, inputKey: String): Boolean {
        val normalized = inputKey.trim().uppercase()
        if (normalized.isEmpty()) return false

        val isMaster = validMasterHashes.contains(sha256(normalized))
        val isStructuredVip = Regex("^(HYD|FF)-VIP-[A-Z0-9]{4,12}$").matches(normalized)

        if (!isMaster && !isStructuredVip) return false

        val payload = "${normalized}|FREE_FIRE|${getHwid(context)}|LIFETIME"
        val encrypted = SecurityGuard.encrypt(context, payload)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LICENSE_ENC, encrypted)
            .apply()
        return true
    }

    fun isActivated(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enc = prefs.getString(KEY_LICENSE_ENC, null) ?: return false
        val plain = SecurityGuard.decrypt(context, enc) ?: return false
        val parts = plain.split("|")
        return parts.size >= 4 && parts[2] == getHwid(context)
    }

    fun getActiveKeyInfo(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enc = prefs.getString(KEY_LICENSE_ENC, null) ?: return "NENHUMA"
        val plain = SecurityGuard.decrypt(context, enc) ?: return "INVÁLIDA"
        val parts = plain.split("|")
        return if (parts.size >= 4) "${parts[0]} (${parts[3]})" else "ATIVA"
    }

    fun revokeKey(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun sha256(s: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
