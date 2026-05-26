package ua.codex.greenhouseswidget

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

object TelegramNotificationSync {
    private const val PREFS_NAME = "greenhouses_widget"
    private const val KEY_LAST_SUCCESS_PACKET_HASH = "telegram_last_success_packet_hash"

    private val supportedPackages = setOf(
        "org.telegram.messenger",
        "org.telegram.plus",
    )

    fun isSupportedPackage(packageName: String): Boolean = packageName in supportedPackages

    fun hasAccess(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: return false
        val componentName = ComponentName(context, TelegramNotificationListenerService::class.java)
        return enabled.split(':').any { it == componentName.flattenToString() }
    }

    fun wasAlreadyProcessed(context: Context, text: String): Boolean {
        val hash = sha256(text.trim())
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previous = prefs.getString(KEY_LAST_SUCCESS_PACKET_HASH, null)
        return previous == hash
    }

    fun markProcessed(context: Context, text: String) {
        val hash = sha256(text.trim())
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_SUCCESS_PACKET_HASH, hash).apply()
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
