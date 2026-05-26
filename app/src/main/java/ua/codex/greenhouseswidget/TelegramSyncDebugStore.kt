package ua.codex.greenhouseswidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object TelegramSyncDebugStore {
    private const val PREFS_NAME = "greenhouses_widget"
    private const val KEY_DEBUG_JSON = "telegram_sync_debug_json"

    fun load(context: Context): TelegramSyncDebugState? {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DEBUG_JSON, null) ?: return null
        val payload = JSONObject(json)
        return TelegramSyncDebugState(
            stage = payload.optString("stage"),
            detail = payload.optString("detail").takeIf { it.isNotBlank() },
            packageName = payload.optString("package_name").takeIf { it.isNotBlank() },
            notificationKey = payload.optString("notification_key").takeIf { it.isNotBlank() },
            candidateCount = payload.optInt("candidate_count"),
            packetCandidateCount = payload.optInt("packet_candidate_count"),
            candidateLengths = payload.optJSONArray("candidate_lengths").toIntList(),
            packetCandidateLengths = payload.optJSONArray("packet_candidate_lengths").toIntList(),
            updatedAtMs = payload.optLong("updated_at_ms"),
        )
    }

    fun save(context: Context, state: TelegramSyncDebugState) {
        val payload = JSONObject()
            .put("stage", state.stage)
            .put("detail", state.detail ?: "")
            .put("package_name", state.packageName ?: "")
            .put("notification_key", state.notificationKey ?: "")
            .put("candidate_count", state.candidateCount)
            .put("packet_candidate_count", state.packetCandidateCount)
            .put("candidate_lengths", JSONArray(state.candidateLengths))
            .put("packet_candidate_lengths", JSONArray(state.packetCandidateLengths))
            .put("updated_at_ms", state.updatedAtMs)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEBUG_JSON, payload.toString())
            .apply()
    }

    fun record(
        context: Context,
        stage: String,
        detail: String? = null,
        packageName: String? = null,
        notificationKey: String? = null,
        candidateLengths: List<Int> = emptyList(),
        packetCandidateLengths: List<Int> = emptyList(),
    ) {
        save(
            context,
            TelegramSyncDebugState(
                stage = stage,
                detail = detail,
                packageName = packageName,
                notificationKey = notificationKey,
                candidateCount = candidateLengths.size,
                packetCandidateCount = packetCandidateLengths.size,
                candidateLengths = candidateLengths,
                packetCandidateLengths = packetCandidateLengths,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun JSONArray?.toIntList(): List<Int> {
        if (this == null) return emptyList()
        return buildList(length()) {
            for (index in 0 until length()) {
                add(optInt(index))
            }
        }
    }
}
