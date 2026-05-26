package ua.codex.greenhouseswidget

import android.content.Context
import org.json.JSONObject

data class TelegramReplyDebugState(
    val stage: String,
    val detail: String?,
    val notificationKey: String?,
    val actionCount: Int,
    val remoteInputCount: Int,
    val replyActionTitle: String?,
    val updatedAtMs: Long,
)

object TelegramReplyDebugStore {
    private const val PREFS_NAME = "greenhouses_widget"
    private const val KEY_DEBUG_JSON = "telegram_reply_debug_json"

    fun load(context: Context): TelegramReplyDebugState? {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DEBUG_JSON, null) ?: return null
        val payload = JSONObject(json)
        return TelegramReplyDebugState(
            stage = payload.optString("stage"),
            detail = payload.optString("detail").takeIf { it.isNotBlank() },
            notificationKey = payload.optString("notification_key").takeIf { it.isNotBlank() },
            actionCount = payload.optInt("action_count"),
            remoteInputCount = payload.optInt("remote_input_count"),
            replyActionTitle = payload.optString("reply_action_title").takeIf { it.isNotBlank() },
            updatedAtMs = payload.optLong("updated_at_ms"),
        )
    }

    fun record(
        context: Context,
        stage: String,
        detail: String? = null,
        notificationKey: String? = null,
        actionCount: Int = 0,
        remoteInputCount: Int = 0,
        replyActionTitle: String? = null,
    ) {
        val payload = JSONObject()
            .put("stage", stage)
            .put("detail", detail ?: "")
            .put("notification_key", notificationKey ?: "")
            .put("action_count", actionCount)
            .put("remote_input_count", remoteInputCount)
            .put("reply_action_title", replyActionTitle ?: "")
            .put("updated_at_ms", System.currentTimeMillis())

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEBUG_JSON, payload.toString())
            .apply()
    }
}
