package ua.codex.greenhouseswidget

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.LinkedHashSet

object TemperatureNodeStatusApi {
    private const val CONNECT_TIMEOUT_MS = 600
    private const val READ_TIMEOUT_MS = 600
    private const val MAX_CANDIDATES = 6
    private val numberRegex = Regex("-?\\d+(?:[.,]\\d+)?")
    private val commonSuffixes = listOf(44, 46, 42, 63)

    fun load(
        context: Context,
        seedUrls: List<String?> = emptyList(),
    ): TemperatureNodeSnapshot? {
        for (baseUrl in candidateBaseUrls(context, seedUrls)) {
            val snapshot = runCatching { fetchSnapshot(baseUrl) }.getOrNull() ?: continue
            if (snapshot.hasData()) {
                return snapshot
            }
        }
        return null
    }

    private fun candidateBaseUrls(context: Context, seedUrls: List<String?>): List<String> {
        val candidates = LinkedHashSet<String>()

        seedUrls.forEach { addBaseCandidate(candidates, it) }
        addBaseCandidate(candidates, "http://192.168.0.44")
        addBaseCandidate(candidates, "http://192.168.0.46")
        addBaseCandidate(candidates, "http://192.168.0.42")
        addBaseCandidate(candidates, "http://192.168.50.1")

        val prefixes = LinkedHashSet<String>()
        addPrefix(prefixes, WidgetPrefs.baseUrl(context))
        seedUrls.forEach { addPrefix(prefixes, it) }

        prefixes.forEach { prefix ->
            commonSuffixes.forEach { suffix ->
                addBaseCandidate(candidates, "http://$prefix.$suffix")
            }
        }

        return candidates.take(MAX_CANDIDATES).toList()
    }

    private fun addBaseCandidate(target: MutableSet<String>, rawUrl: String?) {
        val normalized = normalizeBaseUrl(rawUrl) ?: return
        target += normalized
    }

    private fun addPrefix(target: MutableSet<String>, rawUrl: String?) {
        val host = Uri.parse(rawUrl.orEmpty()).host ?: return
        val parts = host.split('.')
        if (parts.size == 4) {
            target += parts.take(3).joinToString(".")
        }
    }

    private fun normalizeBaseUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val uri = Uri.parse(withScheme)
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        val port = uri.port
        return if (port > 0 && port != 80 && port != 443) {
            "$scheme://$host:$port"
        } else {
            "$scheme://$host"
        }
    }

    private fun fetchSnapshot(baseUrl: String): TemperatureNodeSnapshot {
        val endpoint = "${baseUrl.trimEnd('/')}/status"
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")

        val body = try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: $text")
            }
            text
        } finally {
            connection.disconnect()
        }

        val payload = JSONObject(body)
        if (!looksLikeTemperatureStatus(payload)) {
            throw IllegalArgumentException("Unexpected temperature node payload")
        }
        return parseSnapshot(payload, baseUrl)
    }

    private fun looksLikeTemperatureStatus(payload: JSONObject): Boolean {
        val sensors = payload.optJSONArray("sensors") ?: return false
        if (sensors.length() < 2) {
            return false
        }
        return (0..1).all { index ->
            val sensor = sensors.optJSONObject(index) ?: return@all false
            sensor.has("tempLabel") || sensor.has("humidityLabel") || sensor.has("status")
        }
    }

    private fun parseSnapshot(payload: JSONObject, baseUrl: String): TemperatureNodeSnapshot {
        val sensors = payload.optJSONArray("sensors")
        return TemperatureNodeSnapshot(
            ts = payload.optStringOrNull("ts"),
            title = "Temperature node / 3 sensors",
            sensor1 = parseProbe(
                payload = sensors?.optJSONObject(0),
                defaultLabel = "Air sensor 1",
            ),
            sensor2 = parseProbe(
                payload = sensors?.optJSONObject(1),
                defaultLabel = "Air sensor 2",
            ),
            outside = parseProbe(
                payload = sensors?.optJSONObject(2),
                defaultLabel = "Температура назовні",
            ),
            routerStatus = payload.optStringOrNull("routerStatus") ?: "online",
            routerUrl = payload.optStringOrNull("routerUrl") ?: baseUrl,
            wifiRssi = payload.optNullableInt("wifiRssi"),
            note = payload.optStringOrNull("message"),
        )
    }

    private fun parseProbe(
        payload: JSONObject?,
        defaultLabel: String,
    ): TemperatureProbeSnapshot {
        val safePayload = payload ?: JSONObject()
        return TemperatureProbeSnapshot(
            label = safePayload.optStringOrNull("label") ?: defaultLabel,
            temp = extractFloat(safePayload.opt("tempLabel")),
            humidity = extractFloat(safePayload.opt("humidityLabel")),
            state = safePayload.optStringOrNull("status"),
            errors = safePayload.optNullableInt("errors"),
            lastGoodAgo = safePayload.optStringOrNull("lastGoodAgo")
                ?: safePayload.optStringOrNull("last_good_ago"),
        )
    }

    private fun extractFloat(value: Any?): Double? {
        if (value == null) {
            return null
        }
        if (value is Number) {
            return value.toDouble()
        }
        val text = value.toString().trim().takeIf { it.isNotBlank() } ?: return null
        val match = numberRegex.find(text) ?: return null
        return match.value.replace(',', '.').toDoubleOrNull()
    }
}
