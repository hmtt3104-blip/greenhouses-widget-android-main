package ua.codex.greenhouseswidget

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GreenhousesApi {
    // Keep legacy bootstrap requests well below Android's broadcast timeout so
    // a bad fallback URL degrades to cache/error state instead of ANR.
    private const val CONNECT_TIMEOUT_MS = 1500
    private const val READ_TIMEOUT_MS = 1500

    fun load(context: android.content.Context): CombinedSnapshot {
        val g1 = runCatching {
            fetchJson(WidgetPrefs.apiUrl(context, "/greenhouses/api/greenhouse1"))
        }.getOrDefault(JSONObject())
        val g2 = runCatching {
            fetchJson(WidgetPrefs.apiUrl(context, "/greenhouses/api/greenhouse2"))
        }.getOrDefault(JSONObject())
        return SnapshotJson.parseCombinedSnapshot(g1, g2)
    }

    private fun fetchJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")
        connection.inputStream.bufferedReader().use { reader ->
            return JSONObject(reader.readText())
        }
    }
}
