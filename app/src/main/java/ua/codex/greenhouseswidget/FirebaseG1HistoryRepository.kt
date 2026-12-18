package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import org.json.JSONObject
enum class G1HistoryRange(
    val label: String,
    val durationMs: Long,
) {
    Day("24 год", 24L * 60L * 60L * 1_000L),
    Week("7 днів", 7L * 24L * 60L * 60L * 1_000L),
    Month("30 днів", 30L * 24L * 60L * 60L * 1_000L),
    TenMinutes("10 хв", 10L * 60L * 1_000L),
    Hour("1 год", 60L * 60L * 1_000L),
    ThirtyMinutes("30 хв", 30L * 60L * 1_000L),
    Year("1 рік", 365L * 24L * 60L * 60L * 1_000L),
    TwoYears("2 роки", 730L * 24L * 60L * 60L * 1_000L),
    SixHours("6 год", 6L * 60L * 60L * 1_000L);

    val usesMinuteSamples: Boolean get() = durationMs <= Hour.durationMs
    val usesHourlySamples: Boolean get() = durationMs >= Week.durationMs
    val sampleIntervalMs: Long get() = when {
        usesMinuteSamples -> 60_000L
        usesHourlySamples -> 3_600_000L
        else -> 300_000L
    }
}

data class HistoryWindow(val startMs: Long, val endMs: Long)

data class G1HistoryPoint(
    val timestampMs: Long,
    val zone1TemperatureC: Double?,
    val zone1HumidityPct: Double?,
    val zone1LevelPct: Double?,
    val zone2TemperatureC: Double?,
    val zone2HumidityPct: Double?,
    val zone2LevelPct: Double?,
    val zone1TemperatureRange: ClosedFloatingPointRange<Double>? = null,
    val zone1HumidityRange: ClosedFloatingPointRange<Double>? = null,
    val zone2TemperatureRange: ClosedFloatingPointRange<Double>? = null,
    val zone2HumidityRange: ClosedFloatingPointRange<Double>? = null,
)

object FirebaseG1HistoryRepository {

    class Subscription internal constructor(
        private val query: Query,
        private val listener: ValueEventListener,
    ) {
        fun close() {
            query.removeEventListener(listener)
        }
    }

    fun observe(
        context: Context,
        range: G1HistoryRange,
        onPoints: (List<G1HistoryPoint>) -> Unit,
        onError: (Throwable) -> Unit,
        g2: Boolean = false,
        window: HistoryWindow? = null,
    ): Subscription? {
        val database = FirebaseRuntime.database(context) ?: return null
        val cutoffMs = window?.startMs ?: (System.currentTimeMillis() - range.durationMs)
        val greenhouse = if (g2) "g2" else "g1"
        val path = when {
            window == null && range.usesMinuteSamples -> "greenhouses/$greenhouse/history/minute_samples"
            window == null && range.usesHourlySamples -> "greenhouses/$greenhouse/history/hourly_samples"
            !g2 -> WidgetPrefs.firebaseG1HistoryPath(context)
            else -> "greenhouses/g2/history/samples"
        }
        val recentQuery = database
            .getReference(path)
            .orderByKey()
            .startAt(cutoffMs.toString())
        val query = if (window == null) recentQuery else recentQuery.endAt((window.endMs - 1).toString())
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val points = snapshot.children
                    .mapNotNull { parsePoint(it, g2) }
                    .sortedBy(G1HistoryPoint::timestampMs)
                onPoints(points)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.toException())
            }
        }
        query.addValueEventListener(listener)
        return Subscription(query, listener)
    }

    internal fun parsePoint(snapshot: DataSnapshot, g2: Boolean = false): G1HistoryPoint? {
        val timestampMs = snapshot.key?.toLongOrNull()
            ?: snapshot.child("bucket_start_epoch_ms").numberAsLong()
            ?: return null
        val first = snapshot.child(if (g2) "seedling" else "zone1")
        val second = snapshot.child(if (g2) "fridge" else "zone2")
        return G1HistoryPoint(
            timestampMs = timestampMs,
            zone1TemperatureC = first.child("temperature_c").numberAsDouble(),
            zone1HumidityPct = first.child("humidity_pct").numberAsDouble(),
            zone1LevelPct = first.child("level_pct").numberAsDouble(),
            zone2TemperatureC = second.child("temperature_c").numberAsDouble(),
            zone2HumidityPct = second.child("humidity_pct").numberAsDouble(),
            zone2LevelPct = second.child("level_pct").numberAsDouble(),
            zone1TemperatureRange = first.metricRange("temperature_c"),
            zone1HumidityRange = first.metricRange("humidity_pct"),
            zone2TemperatureRange = second.metricRange("temperature_c"),
            zone2HumidityRange = second.metricRange("humidity_pct"),
        )
    }

    internal fun parseLocalPoint(json: JSONObject, g2: Boolean = false): G1HistoryPoint? {
        val timestamp = json.optLong("bucket_start_epoch_ms", 0)
        if (timestamp <= 0) return null
        val z1 = json.optJSONObject(if (g2) "seedling" else "zone1")
        val z2 = json.optJSONObject(if (g2) "fridge" else "zone2")
        fun number(zone: JSONObject?, key: String): Double? = zone?.optDouble(key)?.takeIf(Double::isFinite)
        fun metricRange(zone: JSONObject?, key: String) =
            measurementRange(number(zone, "${key}_min"), number(zone, "${key}_max"))
        return G1HistoryPoint(
            timestamp,
            number(z1, "temperature_c"), number(z1, "humidity_pct"), number(z1, "level_pct"),
            number(z2, "temperature_c"), number(z2, "humidity_pct"), number(z2, "level_pct"),
            metricRange(z1, "temperature_c"), metricRange(z1, "humidity_pct"),
            metricRange(z2, "temperature_c"), metricRange(z2, "humidity_pct"),
        )
    }

    private fun DataSnapshot.metricRange(key: String) =
        measurementRange(child("${key}_min").numberAsDouble(), child("${key}_max").numberAsDouble())

    private fun measurementRange(low: Double?, high: Double?) =
        if (low != null && high != null && low <= high) low..high else null

    private fun DataSnapshot.numberAsLong(): Long? = when (val raw = value) {
        is Number -> raw.toLong()
        is String -> raw.toLongOrNull()
        else -> null
    }

    private fun DataSnapshot.numberAsDouble(): Double? {
        val number = when (val raw = value) {
            is Number -> raw.toDouble()
            is String -> raw.replace(',', '.').toDoubleOrNull()
            else -> null
        }
        return number?.takeIf(Double::isFinite)
    }
}
