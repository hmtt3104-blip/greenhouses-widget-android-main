package ua.codex.greenhouseswidget

import android.content.Context
import android.net.Network
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val lightingZone: ZoneId = ZoneId.of("Europe/Kiev")

internal data class G2LightingStatus(val data: JSONObject, val network: Network?) {
    val online: Boolean get() {
        val age = System.currentTimeMillis() - data.optLong("updated_ms")
        return data.optBoolean("online") && age in -10_000..20_000L
    }
    val commandAvailable: Boolean get() = online && !data.optBoolean("read_only") && data.optBoolean("storage")
    val supportsLineSelection: Boolean get() = data.optBoolean("line_control")
    val revision: Long get() = data.optLong("revision", -1)
    val schedule: G2LightingSchedule?
        get() = runCatching {
            G2LightingSchedule(
                data.getInt("on_minute"), data.getInt("off_minute"), data.getInt("reduction"),
                data.getInt("minimum"), LocalDate.ofEpochDay(data.getLong("shift_day")),
            ).takeIf { it.validationMessage() == null }
        }.getOrNull()
    val route: String get() = if (network == null) "Firebase" else "Локально"
    val mode: Int get() = data.optInt("mode", -1)
    val relay: Int get() = data.optInt("relay")
    val selector: Int get() = data.optInt("selector")
    val manualOn: Boolean get() = data.optBoolean("manual_on")
    val requestedOn: Boolean get() = data.optBoolean("requested_on")
    val clockReady: Boolean get() = data.optBoolean("time_ready")
    val next: Instant? get() = data.optLong("next_at").takeIf { it > 0 }?.let(Instant::ofEpochSecond)
}

internal object G2LightingAccess {
    fun selectLine(context: Context, status: G2LightingStatus, line: Int): JSONObject? =
        send(context, status, "lighting_line", JSONObject().put("line", line).put("revision", status.revision))

    fun status(context: Context): G2LightingStatus =
        G2PairedDeviceAccess.status(context, "lighting").let { G2LightingStatus(it.data, it.network) }

    fun send(context: Context, status: G2LightingStatus, action: String, params: JSONObject): JSONObject? =
        G2PairedDeviceAccess.send(context, "lighting", status.network, action, params)
}
