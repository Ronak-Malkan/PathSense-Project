package com.guide.app.pathsense

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import java.security.MessageDigest
import java.util.UUID

object UserIdentity {
    private const val PREFS_NAME = "pathsense_prefs"
    private const val KEY_CLIENT_ID = "client_id"

    /**
     * Get or create a pseudonymous client_id.
     * This ID is generated once and stored permanently.
     */
    fun getOrCreateClientId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        var clientId = prefs.getString(KEY_CLIENT_ID, null)

        if (clientId == null) {
            // Generate unique pseudonymous ID
            val deviceId = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ANDROID_ID
            )
            val uuid = UUID.randomUUID().toString()

            // Hash for privacy (one-way, non-reversible)
            clientId = sha256("$deviceId-$uuid").take(16)

            // Store permanently
            prefs.edit().putString(KEY_CLIENT_ID, clientId).apply()
        }

        return clientId
    }

    /**
     * Generate a unique contact ID for emergency contact.
     */
    fun generateContactId(): String {
        return UUID.randomUUID().toString().replace("-", "").take(16)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
