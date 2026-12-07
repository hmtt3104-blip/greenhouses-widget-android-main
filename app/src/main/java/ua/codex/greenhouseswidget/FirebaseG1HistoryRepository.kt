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
}

data class G1HistoryPoint(
    val timestampMs: Long,
    val zone1TemperatureC: Double?,
    val zone1HumidityPct: Double?,
    val zone1LevelPct: Double?,
    val zone2TemperatureC: Double?,
    val zone2HumidityPct: Double?,
    val zone2LevelPct: Double?,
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
    ): Subscription? {
        val database = FirebaseRuntime.database(context) ?: return null
        val cutoffMs = System.currentTimeMillis() - range.durationMs
        val query = database
            .getReference(WidgetPrefs.firebaseG1HistoryPath(context))
            .orderByKey()
            .startAt(cutoffMs.toString())
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val points = snapshot.children
                    .mapNotNull(::parsePoint)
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

    internal fun parsePoint(snapshot: DataSnapshot): G1HistoryPoint? {
        val timestampMs = snapshot.key?.toLongOrNull()
            ?: snapshot.child("bucket_start_epoch_ms").numberAsLong()
            ?: return null
        return G1HistoryPoint(
            timestampMs = timestampMs,
            zone1TemperatureC = snapshot.child("zone1/temperature_c").numberAsDouble(),
            zone1HumidityPct = snapshot.child("zone1/humidity_pct").numberAsDouble(),
            zone1LevelPct = snapshot.child("zone1/level_pct").numberAsDouble(),
            zone2TemperatureC = snapshot.child("zone2/temperature_c").numberAsDouble(),
            zone2HumidityPct = snapshot.child("zone2/humidity_pct").numberAsDouble(),
            zone2LevelPct = snapshot.child("zone2/level_pct").numberAsDouble(),
        )
    }

    internal fun parseLocalPoint(json: JSONObject): G1HistoryPoint? {
        val timestamp = json.optLong("bucket_start_epoch_ms", 0)
        if (timestamp <= 0) return null
        val z1 = json.optJSONObject("zone1")
        val z2 = json.optJSONObject("zone2")
        fun number(zone: JSONObject?, key: String): Double? = zone?.optDouble(key)?.takeIf(Double::isFinite)
        return G1HistoryPoint(
            timestamp,
            number(z1, "temperature_c"), number(z1, "humidity_pct"), number(z1, "level_pct"),
            number(z2, "temperature_c"), number(z2, "humidity_pct"), number(z2, "level_pct"),
        )
    }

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
