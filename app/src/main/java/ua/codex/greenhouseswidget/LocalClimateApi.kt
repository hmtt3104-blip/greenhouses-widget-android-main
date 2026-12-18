package ua.codex.greenhouseswidget

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.time.Instant
import java.util.UUID

internal object LocalClimateApi {
    const val SOURCE = "local_raspberry"
    private const val MAX_RESPONSE_BYTES = 12 * 1024 * 1024

    fun wifiNetwork(context: Context): Network? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val address = endpoint(context).host
        if (!address.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) return null
        val destination = runCatching { InetAddress.getByName(address) }.getOrNull() ?: return null
        if (!destination.isSiteLocalAddress) return null
        return manager.allNetworks.firstOrNull { network ->
            manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                manager.getLinkProperties(network)?.routes?.any {
                    !it.hasGateway() && it.destination.contains(destination)
                } == true
        }
    }

    fun snapshot(context: Context, network: Network): JSONObject = request(context, network, "snapshot")

    fun cacheSnapshot(context: Context, envelope: JSONObject): CachedSnapshot {
        val data = envelope.getJSONObject("telemetry")
        BridgeStore.saveSnapshot(context, SnapshotJson.parseTelemetryPayload(data), SOURCE)
        return requireNotNull(BridgeStore.loadSnapshot(context, local = true))
    }

    fun command(context: Context, network: Network, data: JSONObject): BridgeCommandState =
        parseCommand(request(context, network, "command", JSONObject().put("command", data)))

    fun commandPayload(prepared: PreparedCommand, mode: String?, extra: Map<String, Any?>): JSONObject {
        val params = JSONObject(extra)
        if (mode != null && prepared.action == "set_mode") params.put("mode", mode)
        val lifetime = if (prepared.action == "update_config") 90L else 20L
        return JSONObject()
            .put("command_id", prepared.cmdId)
            .put("target", prepared.target)
            .put("action", prepared.action)
            .put("created_at", prepared.createdAt.toString())
            .put("expires_at", prepared.createdAt.plusSeconds(lifetime).toString())
            .put("params", params)
    }

    fun commandResult(context: Context, network: Network, cmdId: String): BridgeCommandState? =
        request(context, network, "command_result", JSONObject().put("command_id", cmdId))
            .optJSONObject("command")?.let(::parseCommand)

    fun history(
        context: Context, network: Network, range: G1HistoryRange, g2: Boolean = false,
        window: HistoryWindow? = null,
    ): List<G1HistoryPoint> {
        val greenhouse = if (g2) "g2" else "g1"
        val operation = when {
            window != null -> "${greenhouse}_archive_day"
            range.usesMinuteSamples -> "${greenhouse}_minute_history"
            range.usesHourlySamples -> "${greenhouse}_hourly_history"
            !g2 -> "history"
            else -> "g2_history"
        }
        val requestData = JSONObject().put("since_ms", window?.startMs ?: (System.currentTimeMillis() - range.durationMs))
        window?.let { requestData.put("until_ms", it.endMs) }
        val points = request(
            context, network, operation,
            requestData,
        ).getJSONArray("points")
        return (0 until points.length()).mapNotNull { i ->
            points.optJSONObject(i)?.let { FirebaseG1HistoryRepository.parseLocalPoint(it, g2) }
        }
    }

    fun tuyaRequest(context: Context, network: Network, operation: String, data: JSONObject = JSONObject()): JSONObject =
        request(context, network, operation, data)

    private fun parseCommand(result: JSONObject): BridgeCommandState {
        val history = result.optJSONArray("history")
        val stages = (0 until (history?.length() ?: 0)).mapNotNull { i ->
            val item = history?.optJSONObject(i) ?: return@mapNotNull null
            val time = runCatching { Instant.parse(item.getString("ts")).toEpochMilli() }.getOrNull()
            BridgeCommandStage(item.getString("status"), item.optStringOrNull("detail"), time ?: System.currentTimeMillis())
        }
        return SnapshotJson.parseCommandState(result).copy(
            target = result.optStringOrNull("target"),
            history = stages,
            updatedAtMs = stages.lastOrNull()?.updatedAtMs ?: System.currentTimeMillis(),
        )
    }

    private fun endpoint(context: Context) =
        URL(WidgetPrefs.commandApiUrl(context).substringBeforeLast('/') + "/local")

    private fun request(
        context: Context, network: Network, operation: String, data: JSONObject = JSONObject(),
    ): JSONObject {
        val keys = LocalPairing.load(context) ?: error("Сполучіть телефон із Raspberry")
        val challenge = UUID.randomUUID().toString()
        data.put("type", "local_request").put("challenge", challenge).put("operation", operation)
        val packet = BridgeCrypto.encryptAppToPiPacket(data.toString(), keys.request, seq = 0, ttlSec = 30)
        val connection = network.openConnection(endpoint(context), Proxy.NO_PROXY) as HttpURLConnection
        val body = JSONObject().put("packet", packet).toString().toByteArray(Charsets.UTF_8)
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 1200
            connection.readTimeout = if (operation == "snapshot" || operation == "tuya_snapshot") 1800 else 12000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body) }
            check(connection.responseCode == 200) { "Локальний доступ Raspberry недоступний" }
            val response = connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                val output = ByteArrayOutputStream()
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= MAX_RESPONSE_BYTES) { "Завелика відповідь Raspberry" }
                    output.write(buffer, 0, count)
                }
                JSONObject(output.toString("UTF-8"))
            }
            val decoded = JSONObject(BridgeCrypto.decryptPiToAppPacket(response.getString("packet"), keys.response))
            check(decoded.getString("type") == "local_response" && decoded.getString("challenge") == challenge)
            return decoded.getJSONObject("data")
        } finally {
            connection.disconnect()
        }
    }
}
