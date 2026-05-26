package ua.codex.greenhouseswidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

data class DirectDispatchResult(
    val ok: Boolean,
    val state: BridgeCommandState,
)

object DirectCommandApi {
    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 7000

    fun send(context: Context, prepared: PreparedCommand): DirectDispatchResult {
        val connection = URL(WidgetPrefs.commandApiUrl(context)).openConnection() as HttpURLConnection
        val requestBody = JSONObject()
            .put("packet", prepared.packet)
            .toString()
            .toByteArray(Charsets.UTF_8)

        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("Accept", "application/json")

        try {
            connection.outputStream.use { it.write(requestBody) }
            val responseCode = connection.responseCode
            val responseText = (
                if (responseCode in 200..299) connection.inputStream else connection.errorStream
            )?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = responseText
                .takeIf { it.isNotBlank() }
                ?.let(::JSONObject)
                ?: JSONObject()
            val ok = responseCode in 200..299 && json.optBoolean("ok", true)
            return DirectDispatchResult(
                ok = ok,
                state = parseResponse(prepared, json),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun parseResponse(prepared: PreparedCommand, json: JSONObject): BridgeCommandState {
        val deviceState = json.optJSONObject("device_state")
        val history = parseHistory(json.optJSONArray("history"))
        val updatedAtMs = history.lastOrNull()?.updatedAtMs ?: System.currentTimeMillis()
        return BridgeCommandState(
            cmdId = json.optStringOrNull("cmd_id") ?: prepared.cmdId,
            status = json.optStringOrNull("status") ?: "failed",
            detail = json.optStringOrNull("detail")
                ?: json.optStringOrNull("error")
                ?: "No detail from Raspberry bridge.",
            target = json.optStringOrNull("target")
                ?: deviceState?.optStringOrNull("target")
                ?: prepared.target,
            action = json.optStringOrNull("action") ?: prepared.action,
            firmwareCmd = deviceState?.optStringOrNull("firmware_cmd"),
            updatedAtMs = updatedAtMs,
            history = history,
        )
    }

    private fun parseHistory(array: JSONArray?): List<BridgeCommandStage> {
        if (array == null || array.length() == 0) {
            return emptyList()
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    BridgeCommandStage(
                        status = item.optStringOrNull("status") ?: "unknown",
                        detail = item.optStringOrNull("detail"),
                        updatedAtMs = item.optStringOrNull("ts")?.let(::parseIsoToMillis)
                            ?: System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    private fun parseIsoToMillis(value: String): Long {
        return runCatching { Instant.parse(value).toEpochMilli() }
            .getOrElse { System.currentTimeMillis() }
    }
}
