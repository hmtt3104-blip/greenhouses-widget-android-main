package ua.codex.greenhouseswidget

import android.content.Context
import org.json.JSONObject

object BridgeStore {
    private const val PREFS_NAME = "greenhouses_widget"
    private const val KEY_SNAPSHOT_JSON = "bridge_snapshot_json"
    private const val KEY_SNAPSHOT_SOURCE = "bridge_snapshot_source"
    private const val KEY_SNAPSHOT_UPDATED_AT = "bridge_snapshot_updated_at"
    private const val KEY_CONFIG_JSON = "bridge_config_json"
    private const val KEY_CONFIG_SOURCE = "bridge_config_source"
    private const val KEY_CONFIG_UPDATED_AT = "bridge_config_updated_at"
    private const val KEY_COMMAND_JSON = "bridge_command_json"
    private const val KEY_COMMAND_LIST_JSON = "bridge_command_list_json"
    private const val KEY_COMMAND_HISTORY_DEBUG = "bridge_command_history_debug"

    fun loadSnapshot(context: Context, local: Boolean = false): CachedSnapshot? {
        val prefs = prefs(context)
        val suffix = if (local) "_local" else ""
        val snapshotJson = prefs.getString(KEY_SNAPSHOT_JSON + suffix, null) ?: return null
        val source = prefs.getString(KEY_SNAPSHOT_SOURCE + suffix, "unknown") ?: "unknown"
        val updatedAt = prefs.getLong(KEY_SNAPSHOT_UPDATED_AT + suffix, 0L)
        val parsed = SnapshotJson.parseCombinedSnapshot(
            JSONObject(snapshotJson).optJSONObject("greenhouse1") ?: JSONObject(),
            JSONObject(snapshotJson).optJSONObject("greenhouse2") ?: JSONObject(),
            JSONObject(snapshotJson).optJSONObject("temperature_node") ?: JSONObject(),
        )
        return CachedSnapshot(parsed, source, updatedAt)
    }

    fun saveSnapshot(context: Context, snapshot: CombinedSnapshot, source: String) {
        val updatedAt = System.currentTimeMillis()
        val suffix = if (source == LocalClimateApi.SOURCE) "_local" else ""
        prefs(context).edit()
            .putString(KEY_SNAPSHOT_JSON + suffix, SnapshotJson.snapshotToJson(snapshot).toString())
            .putString(KEY_SNAPSHOT_SOURCE + suffix, source)
            .putLong(KEY_SNAPSHOT_UPDATED_AT + suffix, updatedAt)
            .apply()
    }

    fun loadConfigSnapshot(context: Context): CachedConfigSnapshot? {
        val prefs = prefs(context)
        val configJson = prefs.getString(KEY_CONFIG_JSON, null) ?: return null
        val source = prefs.getString(KEY_CONFIG_SOURCE, "unknown") ?: "unknown"
        val updatedAt = prefs.getLong(KEY_CONFIG_UPDATED_AT, 0L)
        return CachedConfigSnapshot(
            config = ConfigJson.parseDeviceConfigSnapshot(JSONObject(configJson)),
            source = source,
            updatedAtMs = updatedAt,
        )
    }

    fun saveConfigSnapshot(context: Context, snapshot: DeviceConfigSnapshot, source: String) {
        val updatedAt = System.currentTimeMillis()
        prefs(context).edit()
            .putString(KEY_CONFIG_JSON, ConfigJson.deviceConfigToJson(snapshot).toString())
            .putString(KEY_CONFIG_SOURCE, source)
            .putLong(KEY_CONFIG_UPDATED_AT, updatedAt)
            .apply()
    }

    fun loadCommandState(context: Context): BridgeCommandState? {
        val json = prefs(context).getString(KEY_COMMAND_JSON, null) ?: return null
        return SnapshotJson.parseCachedCommandState(JSONObject(json))
    }

    @Synchronized
    fun saveCommandState(context: Context, state: BridgeCommandState) {
        val history = loadCommandHistory(context)
        val merged = mergeCommandState(
            current = history.firstOrNull { it.cmdId == state.cmdId },
            incoming = state,
        ) ?: return
        val historyList = mergeCommandHistoryList(history, merged)
        prefs(context).edit()
            .putString(KEY_COMMAND_JSON, SnapshotJson.commandStateToJson(historyList.first()).toString())
            .putString(KEY_COMMAND_LIST_JSON, SnapshotJson.commandStateListToJson(historyList).toString())
            .putString(
                KEY_COMMAND_HISTORY_DEBUG,
                merged.history.joinToString(" > ") { it.status },
            )
            .apply()
    }

    fun loadCommandHistory(context: Context): List<BridgeCommandState> {
        val json = prefs(context).getString(KEY_COMMAND_LIST_JSON, null) ?: return emptyList()
        return SnapshotJson.parseCommandStateList(JSONObject("{\"items\":$json}").optJSONArray("items"))
    }

    @Synchronized
    fun saveCommandFeed(context: Context, states: List<BridgeCommandState>) {
        val existing = loadCommandHistory(context)
        val combined = existing.associateBy { it.cmdId }.toMutableMap()
        for (state in states) {
            mergeCommandState(combined[state.cmdId], state)?.let { combined[state.cmdId] = it }
        }
        val normalized = combined.values.sortedByDescending { it.updatedAtMs }.take(5)
        val editor = prefs(context).edit()
        if (normalized.isEmpty()) {
            editor.remove(KEY_COMMAND_JSON)
                .remove(KEY_COMMAND_LIST_JSON)
                .remove(KEY_COMMAND_HISTORY_DEBUG)
                .apply()
            return
        }

        editor.putString(KEY_COMMAND_JSON, SnapshotJson.commandStateToJson(normalized.first()).toString())
            .putString(KEY_COMMAND_LIST_JSON, SnapshotJson.commandStateListToJson(normalized).toString())
            .putString(
                KEY_COMMAND_HISTORY_DEBUG,
                normalized.first().history.joinToString(" > ") { it.status },
            )
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit()
            .remove(KEY_SNAPSHOT_JSON)
            .remove(KEY_SNAPSHOT_SOURCE)
            .remove(KEY_SNAPSHOT_UPDATED_AT)
            .remove(KEY_SNAPSHOT_JSON + "_local")
            .remove(KEY_SNAPSHOT_SOURCE + "_local")
            .remove(KEY_SNAPSHOT_UPDATED_AT + "_local")
            .remove(KEY_CONFIG_JSON)
            .remove(KEY_CONFIG_SOURCE)
            .remove(KEY_CONFIG_UPDATED_AT)
            .remove(KEY_COMMAND_JSON)
            .remove(KEY_COMMAND_LIST_JSON)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun mergeCommandState(
        current: BridgeCommandState?,
        incoming: BridgeCommandState,
    ): BridgeCommandState? {
        if (current == null) {
            return incoming.withRecordedStage()
        }
        if (current.cmdId == null || incoming.cmdId == null || current.cmdId != incoming.cmdId) {
            return incoming.withRecordedStage()
        }
        if (statusRank(incoming.status) < statusRank(current.status)) {
            return null
        }
        if (incoming.history.isNotEmpty()) {
            return incoming.copy(
                detail = incoming.detail ?: current.detail,
                target = incoming.target ?: current.target,
                action = incoming.action ?: current.action,
                firmwareCmd = incoming.firmwareCmd ?: current.firmwareCmd,
                settingsReadbackVerified = incoming.settingsReadbackVerified
                    ?: current.settingsReadbackVerified,
                effectiveSettings = incoming.effectiveSettings.ifEmpty {
                    current.effectiveSettings
                },
            )
        }
        val merged = incoming.copy(
            detail = incoming.detail ?: current.detail,
            target = incoming.target ?: current.target,
            action = incoming.action ?: current.action,
            firmwareCmd = incoming.firmwareCmd ?: current.firmwareCmd,
            settingsReadbackVerified = incoming.settingsReadbackVerified
                ?: current.settingsReadbackVerified,
            effectiveSettings = incoming.effectiveSettings.ifEmpty {
                current.effectiveSettings
            },
        )
        return merged.withMergedHistory(current)
    }

    private fun statusRank(status: String): Int {
        return when (status) {
            "prepared_for_telegram" -> 10
            "pending" -> 15
            "sent_to_telegram" -> 20
            "sent_direct" -> 25
            "processing" -> 35
            "received_by_raspberry" -> 30
            "validated" -> 40
            "sent_to_esp" -> 55
            "esp_ack" -> 58
            "dispatched_to_http_control" -> 50
            "executing" -> 60
            "unknown" -> 65
            "done", "executed", "rejected", "failed", "error", "expired", "busy" -> 70
            else -> 0
        }
    }

    private fun BridgeCommandState.withRecordedStage(): BridgeCommandState {
        val stage = BridgeCommandStage(
            status = status,
            detail = detail,
            updatedAtMs = updatedAtMs,
        )
        val normalizedHistory = if (history.isEmpty()) listOf(stage) else history
        return copy(history = normalizedHistory)
    }

    private fun BridgeCommandState.withMergedHistory(current: BridgeCommandState): BridgeCommandState {
        val baseHistory = if (current.history.isEmpty()) {
            listOf(
                BridgeCommandStage(
                    status = current.status,
                    detail = current.detail,
                    updatedAtMs = current.updatedAtMs,
                ),
            )
        } else {
            current.history
        }

        val last = baseHistory.lastOrNull()
        val nextStage = BridgeCommandStage(
            status = status,
            detail = detail,
            updatedAtMs = updatedAtMs,
        )
        val mergedHistory = when {
            last == null -> listOf(nextStage)
            last.status == nextStage.status -> baseHistory.dropLast(1) + nextStage
            else -> baseHistory + nextStage
        }
        return copy(history = mergedHistory)
    }

    private fun mergeCommandHistoryList(
        current: List<BridgeCommandState>,
        latest: BridgeCommandState,
    ): List<BridgeCommandState> {
        val replaced = current.map { existing ->
            if (existing.cmdId != null && existing.cmdId == latest.cmdId) latest else existing
        }
        return if (replaced.any { it.cmdId != null && it.cmdId == latest.cmdId }) {
            replaced.sortedByDescending { it.updatedAtMs }.take(5)
        } else {
            (listOf(latest) + replaced).sortedByDescending { it.updatedAtMs }.take(5)
        }
    }
}
