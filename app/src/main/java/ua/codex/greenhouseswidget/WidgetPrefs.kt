package ua.codex.greenhouseswidget

import android.content.Context
import android.net.Uri

object WidgetPrefs {
    private const val PREFS_NAME = "greenhouses_widget"
    private const val KEY_BASE_URL = "base_url"
    private const val KEY_PI_TO_APP_KEY_B64 = "pi_to_app_key_b64"
    private const val KEY_APP_TO_PI_KEY_B64 = "app_to_pi_key_b64"
    private const val KEY_COMMAND_SEQ = "command_seq"
    private const val KEY_FIREBASE_PROJECT_ID = "firebase_project_id"
    private const val KEY_FIREBASE_APP_ID = "firebase_app_id"
    private const val KEY_FIREBASE_API_KEY = "firebase_api_key"
    private const val KEY_FIREBASE_DATABASE_URL = "firebase_database_url"
    private const val KEY_FIREBASE_G1_LATEST_PATH = "firebase_g1_latest_path"
    private const val KEY_FIREBASE_G1_SETTINGS_PATH = "firebase_g1_settings_path"
    private const val KEY_FIREBASE_G1_HISTORY_PATH = "firebase_g1_history_path"
    private const val KEY_FIREBASE_G1_COMMANDS_PENDING_PATH = "firebase_g1_commands_pending_path"
    private const val KEY_FIREBASE_G1_COMMANDS_HISTORY_PATH = "firebase_g1_commands_history_path"
    private const val KEY_FIREBASE_G2_LATEST_PATH = "firebase_g2_latest_path"
    private const val KEY_FIREBASE_G2_SETTINGS_PATH = "firebase_g2_settings_path"
    private const val KEY_FIREBASE_G2_COMMANDS_PENDING_PATH = "firebase_g2_commands_pending_path"
    private const val KEY_FIREBASE_G2_COMMANDS_HISTORY_PATH = "firebase_g2_commands_history_path"
    private const val KEY_FIREBASE_STALE_STATE_SEC = "firebase_stale_state_sec"
    private const val DEFAULT_DIRECT_COMMAND_PORT = 8787

    const val DEFAULT_BASE_URL = "http://192.168.0.50:1880"
    private const val DEFAULT_PI_TO_APP_KEY_B64 = "asaFwWUFTBoJddu1T-FB1uK5NCKWU1qg2UEHGg7ezp0"
    private const val DEFAULT_APP_TO_PI_KEY_B64 = "QU51yCjjYjqv9YKcp8TTq0XYH0JhQ_09OQbi5JY3yEQ"
    private const val DEFAULT_FIREBASE_PROJECT_ID = "greenhouse-2-cloud-fbf68"
    private const val DEFAULT_FIREBASE_APP_ID = "1:977893892487:android:a372a2a5fc04ffec037322"
    private const val DEFAULT_FIREBASE_API_KEY = "AIzaSyDImLEO7giswEDzPfjKVFptsGMjbDh5YS8"
    private const val DEFAULT_FIREBASE_DATABASE_URL =
        "https://greenhouse-2-cloud-fbf68-default-rtdb.europe-west1.firebasedatabase.app"
    private const val DEFAULT_FIREBASE_G1_LATEST_PATH = "greenhouses/g1/state"
    private const val DEFAULT_FIREBASE_G1_SETTINGS_PATH = G1SettingsFirebaseContract.DEFAULT_PATH
    private const val DEFAULT_FIREBASE_G1_HISTORY_PATH = "greenhouses/g1/history/samples"
    private const val DEFAULT_FIREBASE_G1_COMMANDS_PENDING_PATH = "greenhouses/g1/commands/pending"
    private const val DEFAULT_FIREBASE_G1_COMMANDS_HISTORY_PATH = "greenhouses/g1/commands/history"
    private const val DEFAULT_FIREBASE_G2_LATEST_PATH = "greenhouses/g2/state"
    private const val DEFAULT_FIREBASE_G2_SETTINGS_PATH = G2SettingsFirebaseContract.DEFAULT_PATH
    private const val DEFAULT_FIREBASE_G2_COMMANDS_PENDING_PATH = "greenhouses/g2/commands/pending"
    private const val DEFAULT_FIREBASE_G2_COMMANDS_HISTORY_PATH = "greenhouses/g2/commands/history"
    private const val DEFAULT_FIREBASE_STALE_STATE_SEC = 45L

    fun ensureDefaults(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var changed = false

        if (prefs.getString(KEY_BASE_URL, null).isNullOrBlank()) {
            editor.putString(KEY_BASE_URL, DEFAULT_BASE_URL)
            changed = true
        }
        if (prefs.getString(KEY_PI_TO_APP_KEY_B64, null).isNullOrBlank()) {
            editor.putString(KEY_PI_TO_APP_KEY_B64, DEFAULT_PI_TO_APP_KEY_B64)
            changed = true
        }
        if (prefs.getString(KEY_APP_TO_PI_KEY_B64, null).isNullOrBlank()) {
            editor.putString(KEY_APP_TO_PI_KEY_B64, DEFAULT_APP_TO_PI_KEY_B64)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_PROJECT_ID, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_PROJECT_ID, DEFAULT_FIREBASE_PROJECT_ID)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_APP_ID, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_APP_ID, DEFAULT_FIREBASE_APP_ID)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_API_KEY, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_API_KEY, DEFAULT_FIREBASE_API_KEY)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_DATABASE_URL, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_DATABASE_URL, DEFAULT_FIREBASE_DATABASE_URL)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G1_LATEST_PATH, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_G1_LATEST_PATH, DEFAULT_FIREBASE_G1_LATEST_PATH)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G1_SETTINGS_PATH, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_G1_SETTINGS_PATH, DEFAULT_FIREBASE_G1_SETTINGS_PATH)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G1_HISTORY_PATH, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_G1_HISTORY_PATH, DEFAULT_FIREBASE_G1_HISTORY_PATH)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G1_COMMANDS_PENDING_PATH, null).isNullOrBlank()) {
            editor.putString(
                KEY_FIREBASE_G1_COMMANDS_PENDING_PATH,
                DEFAULT_FIREBASE_G1_COMMANDS_PENDING_PATH,
            )
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G1_COMMANDS_HISTORY_PATH, null).isNullOrBlank()) {
            editor.putString(
                KEY_FIREBASE_G1_COMMANDS_HISTORY_PATH,
                DEFAULT_FIREBASE_G1_COMMANDS_HISTORY_PATH,
            )
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G2_LATEST_PATH, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_G2_LATEST_PATH, DEFAULT_FIREBASE_G2_LATEST_PATH)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G2_SETTINGS_PATH, null).isNullOrBlank()) {
            editor.putString(KEY_FIREBASE_G2_SETTINGS_PATH, DEFAULT_FIREBASE_G2_SETTINGS_PATH)
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G2_COMMANDS_PENDING_PATH, null).isNullOrBlank()) {
            editor.putString(
                KEY_FIREBASE_G2_COMMANDS_PENDING_PATH,
                DEFAULT_FIREBASE_G2_COMMANDS_PENDING_PATH,
            )
            changed = true
        }
        if (prefs.getString(KEY_FIREBASE_G2_COMMANDS_HISTORY_PATH, null).isNullOrBlank()) {
            editor.putString(
                KEY_FIREBASE_G2_COMMANDS_HISTORY_PATH,
                DEFAULT_FIREBASE_G2_COMMANDS_HISTORY_PATH,
            )
            changed = true
        }
        if (!prefs.contains(KEY_FIREBASE_STALE_STATE_SEC)) {
            editor.putLong(KEY_FIREBASE_STALE_STATE_SEC, DEFAULT_FIREBASE_STALE_STATE_SEC)
            changed = true
        }

        if (changed) {
            editor.apply()
        }
    }

    fun baseUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)?.trimEnd('/') ?: DEFAULT_BASE_URL
    }

    fun dashboardUrl(context: Context): String = "${baseUrl(context)}/greenhouses"

    fun apiUrl(context: Context, path: String): String = "${baseUrl(context)}$path"

    fun commandApiUrl(context: Context): String {
        val normalizedBase = normalizeBaseUrl(baseUrl(context))
        val parsed = Uri.parse(normalizedBase)
        val scheme = parsed.scheme ?: "http"
        val host = parsed.host ?: "192.168.0.50"
        return "$scheme://$host:$DEFAULT_DIRECT_COMMAND_PORT/api/command"
    }

    fun saveBaseUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, normalizeBaseUrl(url))
            .apply()
    }

    fun piToAppKeyB64(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PI_TO_APP_KEY_B64, DEFAULT_PI_TO_APP_KEY_B64)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_PI_TO_APP_KEY_B64
    }

    fun savePiToAppKeyB64(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PI_TO_APP_KEY_B64, key.trim())
            .apply()
    }

    fun appToPiKeyB64(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_APP_TO_PI_KEY_B64, DEFAULT_APP_TO_PI_KEY_B64)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_APP_TO_PI_KEY_B64
    }

    fun saveAppToPiKeyB64(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_TO_PI_KEY_B64, key.trim())
            .apply()
    }

    fun nextCommandSeq(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = prefs.getInt(KEY_COMMAND_SEQ, 0) + 1
        prefs.edit().putInt(KEY_COMMAND_SEQ, next).apply()
        return next
    }

    fun firebaseProjectId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FIREBASE_PROJECT_ID, DEFAULT_FIREBASE_PROJECT_ID)?.trim().orEmpty()
    }

    fun saveFirebaseProjectId(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_PROJECT_ID, value.trim())
            .apply()
    }

    fun firebaseAppId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FIREBASE_APP_ID, DEFAULT_FIREBASE_APP_ID)?.trim().orEmpty()
    }

    fun saveFirebaseAppId(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_APP_ID, value.trim())
            .apply()
    }

    fun firebaseApiKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FIREBASE_API_KEY, DEFAULT_FIREBASE_API_KEY)?.trim().orEmpty()
    }

    fun saveFirebaseApiKey(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_API_KEY, value.trim())
            .apply()
    }

    fun firebaseDatabaseUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FIREBASE_DATABASE_URL, DEFAULT_FIREBASE_DATABASE_URL)
            ?.trimEnd('/')
            .orEmpty()
    }

    fun saveFirebaseDatabaseUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_DATABASE_URL, url.trim().trimEnd('/'))
            .apply()
    }

    fun firebaseG1LatestPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FIREBASE_G1_LATEST_PATH, DEFAULT_FIREBASE_G1_LATEST_PATH)
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G1_LATEST_PATH }
    }

    fun saveFirebaseG1LatestPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G1_LATEST_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG1SettingsPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G1_SETTINGS_PATH,
            DEFAULT_FIREBASE_G1_SETTINGS_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G1_SETTINGS_PATH }
    }

    fun saveFirebaseG1SettingsPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G1_SETTINGS_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG1HistoryPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G1_HISTORY_PATH,
            DEFAULT_FIREBASE_G1_HISTORY_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G1_HISTORY_PATH }
    }

    fun firebaseG1CommandsPendingPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G1_COMMANDS_PENDING_PATH,
            DEFAULT_FIREBASE_G1_COMMANDS_PENDING_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G1_COMMANDS_PENDING_PATH }
    }

    fun saveFirebaseG1CommandsPendingPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G1_COMMANDS_PENDING_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG1CommandsHistoryPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G1_COMMANDS_HISTORY_PATH,
            DEFAULT_FIREBASE_G1_COMMANDS_HISTORY_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G1_COMMANDS_HISTORY_PATH }
    }

    fun saveFirebaseG1CommandsHistoryPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G1_COMMANDS_HISTORY_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG2LatestPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FIREBASE_G2_LATEST_PATH, DEFAULT_FIREBASE_G2_LATEST_PATH)
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G2_LATEST_PATH }
    }

    fun saveFirebaseG2LatestPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G2_LATEST_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG2SettingsPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G2_SETTINGS_PATH,
            DEFAULT_FIREBASE_G2_SETTINGS_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G2_SETTINGS_PATH }
    }

    fun saveFirebaseG2SettingsPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G2_SETTINGS_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG2CommandsPendingPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G2_COMMANDS_PENDING_PATH,
            DEFAULT_FIREBASE_G2_COMMANDS_PENDING_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G2_COMMANDS_PENDING_PATH }
    }

    fun saveFirebaseG2CommandsPendingPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G2_COMMANDS_PENDING_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseG2CommandsHistoryPath(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(
            KEY_FIREBASE_G2_COMMANDS_HISTORY_PATH,
            DEFAULT_FIREBASE_G2_COMMANDS_HISTORY_PATH,
        )
            ?.trim('/')
            .orEmpty()
            .ifBlank { DEFAULT_FIREBASE_G2_COMMANDS_HISTORY_PATH }
    }

    fun saveFirebaseG2CommandsHistoryPath(context: Context, value: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FIREBASE_G2_COMMANDS_HISTORY_PATH, value.trim().trim('/'))
            .apply()
    }

    fun firebaseStaleStateSec(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_FIREBASE_STALE_STATE_SEC, DEFAULT_FIREBASE_STALE_STATE_SEC)
            .coerceAtLeast(10L)
    }

    fun saveFirebaseStaleStateSec(context: Context, value: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_FIREBASE_STALE_STATE_SEC, value.coerceAtLeast(10L))
            .apply()
    }

    fun firebaseConfigured(context: Context): Boolean {
        return firebaseProjectId(context).isNotBlank() &&
            firebaseAppId(context).isNotBlank() &&
            firebaseApiKey(context).isNotBlank() &&
            firebaseDatabaseUrl(context).isNotBlank()
    }

    private fun normalizeBaseUrl(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        return when {
            trimmed.isBlank() -> DEFAULT_BASE_URL
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            else -> "http://$trimmed"
        }
    }
}
