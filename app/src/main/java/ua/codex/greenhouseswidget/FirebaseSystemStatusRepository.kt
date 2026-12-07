package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import org.json.JSONArray
import org.json.JSONObject

object FirebaseSystemStatusRepository {
    private const val WATCHDOG_STATUS_PATH = "greenhouses/watchdog/status"
    private const val WATCHDOG_ALERTS_CURRENT_PATH = "greenhouses/watchdog/alerts/current"
    private const val ADVISOR_STATUS_PATH = "greenhouses/advisor/status"
    private const val ADVISOR_REPORT_CURRENT_PATH = "greenhouses/advisor/reports/current"

    data class Subscription(
        private val closers: List<() -> Unit>,
    ) {
        fun close() {
            closers.forEach { it.invoke() }
        }
    }

    fun observe(
        context: Context,
        onSnapshot: (SystemStatusSnapshot) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): Subscription? {
        val database = FirebaseRuntime.database(context) ?: return null

        var watchdogStatus: WatchdogStatus? = null
        var watchdogAlerts: List<WatchdogAlert>? = null
        var advisorStatus: AdvisorStatus? = null
        var advisorReport: AdvisorReport? = null

        fun emit() {
            onSnapshot(
                SystemStatusSnapshot(
                    watchdogStatus = watchdogStatus,
                    watchdogAlerts = watchdogAlerts,
                    advisorStatus = advisorStatus,
                    advisorReport = advisorReport,
                ),
            )
        }

        fun listen(path: String, onData: (DataSnapshot) -> Unit): Pair<DatabaseReference, ValueEventListener> {
            val reference = database.getReference(path)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    onData(snapshot)
                    emit()
                }

                override fun onCancelled(error: DatabaseError) {
                    onError(RuntimeException(error.message))
                }
            }
            reference.addValueEventListener(listener)
            return reference to listener
        }

        val listeners = listOf(
            listen(WATCHDOG_STATUS_PATH) { snapshot ->
                watchdogStatus = snapshot.toJsonObjectOrNull()?.let(::parseWatchdogStatus)
            },
            listen(WATCHDOG_ALERTS_CURRENT_PATH) { snapshot ->
                watchdogAlerts = parseWatchdogAlerts(snapshot.toJsonValue())
            },
            listen(ADVISOR_STATUS_PATH) { snapshot ->
                advisorStatus = snapshot.toJsonObjectOrNull()?.let(::parseAdvisorStatus)
            },
            listen(ADVISOR_REPORT_CURRENT_PATH) { snapshot ->
                advisorReport = snapshot.toJsonObjectOrNull()?.let(::parseAdvisorReport)
            },
        )

        return Subscription(
            listeners.map { (reference, listener) ->
                { reference.removeEventListener(listener) }
            },
        )
    }

    fun parseLocal(json: JSONObject): SystemStatusSnapshot = SystemStatusSnapshot(
        watchdogStatus = json.optJSONObject("watchdog")?.let(::parseWatchdogStatus),
        watchdogAlerts = parseWatchdogAlerts(json.opt("watchdog_alerts")),
        advisorStatus = json.optJSONObject("advisor")?.let(::parseAdvisorStatus),
        advisorReport = json.optJSONObject("advisor_report")?.let(::parseAdvisorReport),
    )

    private fun parseWatchdogStatus(json: JSONObject): WatchdogStatus {
        return WatchdogStatus(
            online = json.optBooleanOrNull("online"),
            mqttConnected = json.optBooleanOrNull("mqtt_connected")
                ?: json.optBooleanOrNull("mqttConnected"),
            activeAlertsCount = json.optNullableInt("active_alerts_count")
                ?: json.optNullableInt("activeAlertsCount"),
            updatedAt = json.optStringOrNull("updated_at")
                ?: json.optStringOrNull("updatedAt")
                ?: json.optStringOrNull("ts"),
        )
    }

    private fun parseWatchdogAlerts(value: Any?): List<WatchdogAlert>? {
        if (value == null) return null
        return when (value) {
            is JSONArray -> value.toAlertList()
            is JSONObject -> {
                val nested = value.optJSONArray("alerts")
                    ?: value.optJSONArray("active_alerts")
                    ?: value.optJSONArray("items")
                when {
                    nested != null -> nested.toAlertList()
                    value.hasAlertShape() -> listOf(parseWatchdogAlert(value))
                    value.length() == 0 -> emptyList()
                    else -> value.toMappedAlertList()
                }
            }
            else -> emptyList()
        }
    }

    private fun parseWatchdogAlert(json: JSONObject): WatchdogAlert {
        return WatchdogAlert(
            severity = json.optStringOrNull("severity") ?: json.optStringOrNull("level"),
            title = json.optStringOrNull("title") ?: json.optStringOrNull("name"),
            message = json.optStringOrNull("message") ?: json.optStringOrNull("detail"),
            device = json.optStringOrNull("device") ?: json.optStringOrNull("target"),
        )
    }

    private fun parseAdvisorStatus(json: JSONObject): AdvisorStatus {
        return AdvisorStatus(
            source = json.optStringOrNull("last_source")
                ?: json.optStringOrNull("source"),
            severity = json.optStringOrNull("last_severity")
                ?: json.optStringOrNull("severity"),
            openaiEnabled = json.optBooleanOrNull("openai_enabled")
                ?: json.optBooleanOrNull("openaiEnabled"),
            updatedAt = json.optStringOrNull("updated_at")
                ?: json.optStringOrNull("updatedAt")
                ?: json.optStringOrNull("ts"),
        )
    }

    private fun parseAdvisorReport(json: JSONObject): AdvisorReport {
        val warnings = json.optStringList("warnings")
        val findings = json.optStringList("findings") + json.optStringList("risk_flags")
        return AdvisorReport(
            updatedAt = json.optStringOrNull("updated_at")
                ?: json.optStringOrNull("updatedAt")
                ?: json.optStringOrNull("generated_at")
                ?: json.optStringOrNull("ts"),
            source = json.optStringOrNull("source"),
            weatherAvailable = json.optBooleanOrNull("weather_available")
                ?: json.optBooleanOrNull("weatherAvailable"),
            greenhouseStateAvailable = json.optBooleanOrNull("greenhouse_state_available")
                ?: json.optBooleanOrNull("greenhouseStateAvailable"),
            recommendations = json.optStringList("recommendations"),
            warnings = warnings,
            findings = findings.distinct(),
        )
    }

    private fun JSONArray.toAlertList(): List<WatchdogAlert> {
        return buildList {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                add(parseWatchdogAlert(item))
            }
        }
    }

    private fun JSONObject.toMappedAlertList(): List<WatchdogAlert> {
        return buildList {
            keys().forEach { key ->
                val item = optJSONObject(key) ?: return@forEach
                add(parseWatchdogAlert(item))
            }
        }
    }

    private fun JSONObject.hasAlertShape(): Boolean {
        return has("severity") || has("level") || has("title") || has("message") || has("device")
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                array.optString(index).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return when (val value = opt(key)) {
            is Boolean -> value
            is String -> when (value.trim().lowercase()) {
                "1", "true", "yes", "on", "так" -> true
                "0", "false", "no", "off", "ні" -> false
                else -> null
            }
            is Number -> value.toInt() != 0
            else -> null
        }
    }

    private fun DataSnapshot.toJsonValue(): Any? {
        val value = value ?: return null
        return JSONObject.wrap(value)
    }

    private fun DataSnapshot.toJsonObjectOrNull(): JSONObject? {
        return toJsonValue() as? JSONObject
    }
}
