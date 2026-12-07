package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import java.time.Instant

object G2SettingsFirebaseContract {
    const val DEFAULT_PATH = "greenhouses/g2/settings"
}

object FirebaseG2SettingsRepository {
    data class Subscription(private val closeAction: () -> Unit) {
        fun close() = closeAction()
    }

    fun observe(
        context: Context,
        onSnapshot: (G2SettingsSnapshot?) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): Subscription? {
        val database = FirebaseRuntime.database(context) ?: return null
        val reference = database.getReference(WidgetPrefs.firebaseG2SettingsPath(context))
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onSnapshot(G2SettingsSnapshotMapper.parse(snapshot.value))
            }

            override fun onCancelled(error: DatabaseError) {
                onError(RuntimeException(error.message))
            }
        }
        reference.addValueEventListener(listener)
        return Subscription { reference.removeEventListener(listener) }
    }
}

object G2SettingsSnapshotMapper {
    fun parse(raw: Any?): G2SettingsSnapshot? {
        val root = raw.asStringMap() ?: return null
        val controller = root["controller"].asStringMap() ?: return null
        val units = root["units"].asStringMap() ?: return null
        val supported = root["supported"].asStringMap() ?: return null
        val values = root["values"].asStringMap() ?: return null
        val zone = values["zone"].asStringMap() ?: return null
        val general = values["general"].asStringMap() ?: return null
        val updatedAtIso = root.string("updated_at") ?: return null
        val updatedAtMs = runCatching { Instant.parse(updatedAtIso).toEpochMilli() }.getOrNull()
            ?: return null

        return G2SettingsSnapshot(
            schemaVersion = root.number("schema_version")?.toInt() ?: return null,
            source = root.string("source") ?: return null,
            controllerId = controller.string("identity") ?: return null,
            controllerHardware = controller.string("hardware"),
            routerUrl = controller.string("router_url") ?: return null,
            updatedAtIso = updatedAtIso,
            updatedAtMs = updatedAtMs,
            staleAfterSec = root.number("stale_after_sec")?.toLong() ?: return null,
            temperatureUnit = units.string("temperature") ?: return null,
            timerUnit = units.string("timers") ?: return null,
            zoneSupported = supported.bool("zone") ?: return null,
            generalSupported = supported.bool("general") ?: return null,
            persistent = supported.bool("persistent") ?: return null,
            zone = G2ZoneSettingsModel(
                tempOpen = zone.number("tempOpen") ?: return null,
                tempStep = zone.number("tempStep") ?: return null,
                hystClose = zone.number("hystClose") ?: return null,
                maxTempCap = zone.number("maxTempCap") ?: return null,
            ),
            general = G2GeneralSettingsModel(
                sensorSec = general.number("sensorMs") ?: return null,
                moveSec = general.number("moveMs") ?: return null,
                pauseSec = general.number("pauseMs") ?: return null,
                initCloseSec = general.number("initCloseMs") ?: return null,
                switchSec = general.number("switchMs") ?: return null,
                extraCloseSec = general.number("extraCloseMs") ?: return null,
            ),
        )
    }

    private fun Any?.asStringMap(): Map<String, Any?>? {
        if (this is org.json.JSONObject) return keys().asSequence().associateWith { opt(it).takeUnless { value -> value == org.json.JSONObject.NULL } }
        val map = this as? Map<*, *> ?: return null
        return map.entries.associate { (key, value) -> key.toString() to value }
    }

    private fun Map<String, Any?>.string(key: String): String? =
        this[key]?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private fun Map<String, Any?>.number(key: String): Double? = when (val value = this[key]) {
        is Number -> value.toDouble()
        is String -> value.replace(',', '.').toDoubleOrNull()
        else -> null
    }

    private fun Map<String, Any?>.bool(key: String): Boolean? = when (val value = this[key]) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> when (value.trim().lowercase()) {
            "1", "true", "yes", "on" -> true
            "0", "false", "no", "off" -> false
            else -> null
        }
        else -> null
    }
}
