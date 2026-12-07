package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import java.time.Instant

object G1SettingsFirebaseContract {
    const val DEFAULT_PATH = "greenhouses/g1/settings"
}

object FirebaseG1SettingsRepository {
    data class Subscription(
        private val closeAction: () -> Unit,
    ) {
        fun close() = closeAction()
    }

    fun observe(
        context: Context,
        onSnapshot: (G1SettingsSnapshot?) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): Subscription? {
        val database = FirebaseRuntime.database(context) ?: return null
        val reference = database.getReference(WidgetPrefs.firebaseG1SettingsPath(context))
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onSnapshot(G1SettingsSnapshotMapper.parse(snapshot.value))
            }

            override fun onCancelled(error: DatabaseError) {
                onError(RuntimeException(error.message))
            }
        }
        reference.addValueEventListener(listener)
        return Subscription { reference.removeEventListener(listener) }
    }
}

object G1SettingsSnapshotMapper {
    fun parse(raw: Any?): G1SettingsSnapshot? {
        val root = raw.asStringMap() ?: return null
        val controller = root["controller"].asStringMap() ?: return null
        val units = root["units"].asStringMap() ?: return null
        val supported = root["supported"].asStringMap() ?: return null
        val values = root["values"].asStringMap() ?: return null
        val zone1 = parseZone(values["zone1"]) ?: return null
        val zone2 = parseZone(values["zone2"]) ?: return null
        val generalValues = values["general"].asStringMap() ?: return null
        val serviceMotor = values["serviceMotor"].asStringMap() ?: return null
        val updatedAtIso = root.string("updated_at") ?: return null
        val updatedAtMs = runCatching { Instant.parse(updatedAtIso).toEpochMilli() }.getOrNull()
            ?: return null

        val general = G1GeneralSettingsModel(
            dhtReadSec = generalValues.number("dhtReadMs") ?: return null,
            moveSec = generalValues.number("moveMs") ?: return null,
            pauseSec = generalValues.number("pauseMs") ?: return null,
            startupCloseSec = generalValues.number("startupCloseMs") ?: return null,
            switchSec = generalValues.number("switchMs") ?: return null,
            extraCloseSec = generalValues.number("extraCloseMs") ?: return null,
            fullTravelSec = generalValues.number("fullTravelMs") ?: return null,
            serviceMotorSec = serviceMotor.number("serviceMotorMs") ?: return null,
        )

        return G1SettingsSnapshot(
            schemaVersion = root.number("schema_version")?.toInt() ?: return null,
            source = root.string("source") ?: return null,
            controllerId = controller.string("identity") ?: return null,
            controllerHardware = controller.string("hardware"),
            routerUrl = controller.string("router_url") ?: return null,
            updatedAtIso = updatedAtIso,
            updatedAtMs = updatedAtMs,
            staleAfterSec = root.number("stale_after_sec")?.toLong() ?: return null,
            units = G1SettingsUnits(
                temperature = units.string("temperature") ?: return null,
                timers = units.string("timers") ?: return null,
            ),
            supported = G1SettingsSupport(
                zone1 = supported.bool("zone1") ?: return null,
                zone2 = supported.bool("zone2") ?: return null,
                general = supported.bool("general") ?: return null,
                serviceMotor = supported.bool("serviceMotor") ?: return null,
                wind = supported.bool("wind") ?: false,
                rain = supported.bool("rain") ?: false,
                water = supported.bool("water") ?: false,
            ),
            zone1 = zone1,
            zone2 = zone2,
            general = general,
        )
    }

    private fun parseZone(raw: Any?): G1ZoneSettingsModel? {
        val values = raw.asStringMap() ?: return null
        return G1ZoneSettingsModel(
            openStartTemp = values.number("openStartTemp") ?: return null,
            tempStep = values.number("tempStep") ?: return null,
            closeHysteresis = values.number("closeHysteresis") ?: return null,
            maxTemp = values.number("maxTemp") ?: return null,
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
