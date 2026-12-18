package ua.codex.greenhouseswidget

import android.content.Context
import android.net.Network
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

internal object G2PairedDeviceAccess {
    data class Reading(val data: JSONObject, val network: Network?) {
        val online: Boolean
            get() {
                val age = System.currentTimeMillis() - data.optLong("updated_ms")
                return data.optBoolean("online") && age in -10_000..20_000L
            }
    }

    fun status(context: Context, device: String): Reading {
        val local = LocalClimateApi.wifiNetwork(context)?.let { network ->
            runCatching {
                Reading(LocalClimateApi.tuyaRequest(context, network, "${device}_snapshot"), network)
            }.getOrNull()
        }
        if (local?.online == true) return local
        return runCatching {
            Reading(TuyaAccess.cloudDeviceData(context).getJSONObject("g2_$device"), null)
        }.getOrElse { local ?: throw it }
    }

    fun send(
        context: Context, device: String, network: Network?, action: String, params: JSONObject,
    ): JSONObject? {
        val now = Instant.now()
        val id = UUID.randomUUID().toString()
        val command = JSONObject()
            .put("command_id", id)
            .put("target", "g2.$device")
            .put("action", action)
            .put("created_at", now.toString())
            .put("expires_at", now.plusSeconds(18).toString())
            .put("params", params)
        val operation = "${device}_command"
        if (network == null) return TuyaAccess.sendPairedCloud(context, command, operation)
        val response = try {
            LocalClimateApi.tuyaRequest(context, network, operation, JSONObject().put("command", command))
        } catch (_: Exception) {
            LocalClimateApi.tuyaRequest(context, network, "${device}_result", JSONObject().put("command_id", id))
                .optJSONObject("command")
        }
        return response?.also { check(it.optString("cmd_id") == id) }
    }
}
