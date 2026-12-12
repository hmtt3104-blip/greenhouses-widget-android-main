package ua.codex.greenhouseswidget

import android.content.Context
import android.net.Network
import android.util.Base64
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal enum class TuyaRoute(val label: String) {
    LOCAL("Локально"), FIREBASE("Firebase"),
}

internal data class TuyaCycle(
    val enabled: Boolean,
    val days: Int,
    val startMinute: Int,
    val endMinute: Int,
    val onMinutes: Int,
    val offMinutes: Int,
)

internal data class TuyaRelayCycle(
    val onMinutes: Int,
    val offMinutes: Int,
    val quietStart: Int?,
    val quietEnd: Int?,
    val phase: String,
    val startedAtMs: Long,
    val expectedOn: Boolean,
    val nextAtMs: Long?,
) {
    val active: Boolean get() = phase != "idle"
}

internal data class TuyaDevice(
    val alias: String,
    val name: String,
    val kind: String,
    val online: Boolean,
    val updatedAtMs: Long,
    val relay: Boolean?,
    val power: Double?,
    val current: Double?,
    val voltage: Double?,
    val countdown: Int?,
    val cycles: List<TuyaCycle>,
    val canCycle: Boolean,
    val canRunCycle: Boolean,
    val relayCycle: TuyaRelayCycle?,
    val temperatureC: Double?,
    val humidityPct: Double?,
) {
    fun isLive(now: Long = System.currentTimeMillis()) =
        online && now - updatedAtMs in -10_000L..35_000L
}

internal data class TuyaSnapshot(
    val devices: List<TuyaDevice>,
    val route: TuyaRoute,
    val updatedAtMs: Long,
    val readOnly: Boolean,
) {
    fun isLive(now: Long = System.currentTimeMillis()) = now - updatedAtMs in -10_000L..35_000L
}

internal data class TuyaResult(val id: String, val detail: String, val verified: Boolean)

internal object TuyaAccess {
    private const val CLOUD_PATH = "greenhouses/tuya"
    private const val COMMAND_SECONDS = 20L
    private const val RECEIPT_WAIT_MS = 35_000L

    fun localSnapshot(context: Context, network: Network): TuyaSnapshot =
        parse(LocalClimateApi.tuyaRequest(context, network, "tuya_snapshot"), TuyaRoute.LOCAL)

    fun cloudSnapshot(context: Context): TuyaSnapshot {
        return parse(cloudDeviceData(context), TuyaRoute.FIREBASE)
    }

    fun cloudDeviceData(context: Context): JSONObject {
        val packet = Tasks.await(ref(context).child("snapshot").get(), 4, TimeUnit.SECONDS)
            .getValue(String::class.java) ?: error("Сервіс Туя ще не публікує дані")
        return unseal(context, packet, "tuya_snapshot")
    }

    fun command(alias: String, action: String, params: Map<String, Any?>): JSONObject {
        val issued = Instant.now()
        return JSONObject()
            .put("command_id", UUID.randomUUID().toString())
            .put("target", "tuya.$alias")
            .put("action", action)
            .put("created_at", issued.toString())
            .put("expires_at", issued.plusSeconds(COMMAND_SECONDS).toString())
            .put("params", JSONObject(params))
    }

    fun sendLocal(context: Context, network: Network, command: JSONObject): TuyaResult {
        val id = command.getString("command_id")
        val response = try {
            LocalClimateApi.tuyaRequest(context, network, "tuya_command", JSONObject().put("command", command))
        } catch (_: Exception) {
            LocalClimateApi.tuyaRequest(context, network, "tuya_result", JSONObject().put("command_id", id))
                .getJSONObject("command")
        }
        return parseResult(response, id)
    }

    fun sendCloud(context: Context, command: JSONObject): TuyaResult {
        val response = sendPairedCloud(context, command, "tuya_command")
            ?: return TuyaResult(command.getString("command_id"), "Підтвердження ще немає. Перевірте стан розетки.", false)
        return parseResult(response, command.getString("command_id"))
    }

    fun sendPairedCloud(context: Context, command: JSONObject, operation: String): JSONObject? {
        val id = command.getString("command_id")
        val keys = LocalPairing.load(context) ?: error("Сполучіть телефон із Raspberry")
        val payload = JSONObject().put("type", "local_request").put("operation", operation)
            .put("command", command)
        val packet = BridgeCrypto.encryptAppToPiPacket(payload.toString(), keys.request, seq = 0, ttlSec = COMMAND_SECONDS)
        val root = ref(context)
        val deadline = android.os.SystemClock.elapsedRealtime() + RECEIPT_WAIT_MS
        val pendingWrite = root.child("pending").child(id).setValue(packet)
        try {
            Tasks.await(pendingWrite, 5, TimeUnit.SECONDS)
        } catch (_: java.util.concurrent.TimeoutException) {
            // The queue may have accepted it. Only read the receipt from here.
        }
        val receipt = root.child("results").child(id).child("packet")
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            val result = runCatching { Tasks.await(receipt.get(), 2, TimeUnit.SECONDS).getValue(String::class.java) }
                .getOrNull()
            if (result != null) return unseal(context, result, "tuya_result").also {
                check(it.optString("cmd_id") == id)
            }
            Thread.sleep(900)
        }
        return null
    }

    private fun ref(context: Context): com.google.firebase.database.DatabaseReference {
        val pairing = LocalPairing.load(context) ?: error("Сполучіть телефон із Raspberry")
        val key = Base64.decode(pairing.request, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        val channel = mac.doFinal("greenhouse/tuya/firebase/v1".toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return requireNotNull(FirebaseRuntime.database(context)) { "Firebase недоступна" }
            .getReference(CLOUD_PATH).child("channels").child(channel)
    }

    private fun unseal(context: Context, packet: String, type: String): JSONObject {
        val keys = LocalPairing.load(context) ?: error("Сполучіть телефон із Raspberry")
        val decoded = JSONObject(BridgeCrypto.decryptPiToAppPacket(packet, keys.response))
        check(decoded.getString("type") == type)
        return decoded.getJSONObject("data")
    }

    private fun parseResult(response: JSONObject, id: String): TuyaResult {
        check(response.optString("cmd_id") == id)
        return TuyaResult(
            id,
            response.optString("detail", "Підтвердження від розетки ще немає"),
            response.optString("status") == "done",
        )
    }

    private fun parse(data: JSONObject, route: TuyaRoute): TuyaSnapshot {
        check(data.optBoolean("available", true))
        val devices = data.getJSONObject("devices")
        return TuyaSnapshot(
            devices.keys().asSequence().sorted().map { alias ->
                val device = devices.getJSONObject(alias)
                val cycles = device.optJSONArray("cycles")
                val relayCycle = device.optJSONObject("relay_cycle")?.let { run ->
                    TuyaRelayCycle(
                        run.getInt("on_minutes"), run.getInt("off_minutes"),
                        run.optionalInt("quiet_start"), run.optionalInt("quiet_end"),
                        run.getString("phase"), run.getLong("started_at_ms"),
                        run.getBoolean("expected_on"), (run.opt("next_at_ms") as? Number)?.toLong(),
                    )
                }
                TuyaDevice(
                    alias, device.optString("name", alias), device.optString("kind"),
                    device.optBoolean("online"), device.optLong("updated_at_ms"),
                    device.opt("relay") as? Boolean,
                    device.metric("power_w"), device.metric("current_ma"), device.metric("voltage_v"),
                    (device.opt("countdown_seconds") as? Number)?.toInt(),
                    (0 until (cycles?.length() ?: 0)).map { i ->
                        val cycle = requireNotNull(cycles).getJSONObject(i)
                        TuyaCycle(cycle.getBoolean("enabled"), cycle.getInt("days"),
                            cycle.getInt("start_minute"), cycle.getInt("end_minute"),
                            cycle.getInt("on_minutes"), cycle.getInt("off_minutes"))
                    },
                    device.optBoolean("can_cycle"),
                    device.optBoolean("can_run_cycle"), relayCycle,
                    device.metric("temperature_c"), device.metric("humidity_pct"),
                )
            }.toList(),
            route, data.optLong("updated_at_ms"), data.optBoolean("read_only"),
        )
    }

    private fun JSONObject.metric(name: String) = (opt(name) as? Number)?.toDouble()
    private fun JSONObject.optionalInt(name: String) = (opt(name) as? Number)?.toInt()
}

