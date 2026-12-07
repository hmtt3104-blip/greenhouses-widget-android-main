package ua.codex.greenhouseswidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object GreenhousesWidgetUpdater {
    private const val useDemoData = false
    private val executor = Executors.newSingleThreadExecutor()

    fun refreshAll(
        context: Context,
        preferFresh: Boolean = true,
        onComplete: (() -> Unit)? = null,
        preferLocalCached: Boolean = false,
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, GreenhousesWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
        if (appWidgetIds.isEmpty()) {
            onComplete?.invoke()
            return
        }

        if (useDemoData) {
            val demoData = GreenhouseWidgetUi.demoData().copy(
                updatedAt = formatTime(System.currentTimeMillis()),
                webUrl = resolveDashboardUrl(context),
            )
            appWidgetIds.forEach { appWidgetId ->
                GreenhouseWidgetUi.update(
                    context = context,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    data = demoData,
                )
            }
            onComplete?.invoke()
            return
        }

        executor.execute {
            try {
                val result = runCatching {
                    if (preferLocalCached) {
                        BridgeStore.loadSnapshot(context, local = true) ?: BridgeRepository.loadLatest(context)
                    } else if (preferFresh) {
                        BridgeRepository.refreshLatest(context)
                    } else {
                        BridgeRepository.loadLatest(context)
                    }
                }
                val views = result.fold(
                    onSuccess = { buildSuccessViews(context, it, BridgeRepository.latestCommandState(context)) },
                    onFailure = { buildErrorViews(context, it.message ?: "Bridge cache error") },
                )

                appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    private fun buildLoadingViews(context: Context): RemoteViews {
        return GreenhouseWidgetUi.buildViews(
            context,
            GreenhouseWidgetData(
                subtitle = "G1 ... / G2 ... / T3",
                g1z1 = ZoneWidgetData("G1 Z1", "...", "...", "..."),
                g1z2 = ZoneWidgetData("G1 Z2", "...", "...", "..."),
                g2 = ZoneWidgetData("G2", "...", "...", "..."),
                air1 = "--° / -- • --",
                air2 = "--° / -- • --",
                outsideTemp = "--° • --",
                bridgeStatus = "Src: Telegram bridge   • Cmd: loading",
                updatedAt = formatTime(System.currentTimeMillis()),
                webUrl = resolveDashboardUrl(context),
            ),
        )
    }

    private fun buildSuccessViews(
        context: Context,
        cached: CachedSnapshot,
        commandState: BridgeCommandState?,
    ): RemoteViews {
        val g1 = cached.snapshot.greenhouse1
        val g2 = cached.snapshot.greenhouse2
        val (t3, usedDirectTemperatureNode) = resolveTemperatureNode(context, cached)
        val updatedAtMs = if (usedDirectTemperatureNode) {
            maxOf(cached.updatedAtMs, System.currentTimeMillis())
        } else {
            cached.updatedAtMs
        }

        val data = GreenhouseWidgetData(
            subtitle = "G1 ${formatMode(g1.mode)} / G2 ${formatMode(g2.mode)} / T3",
            g1z1 = ZoneWidgetData(
                name = "G1 Z1",
                temp = formatDegrees(g1.zone1.temp),
                humidity = formatPercent(g1.zone1.humidity),
                status = formatZoneStatus(g1.zone1.state),
                tempValue = applyTempColor(g1.zone1.temp),
                humidityValue = applyHumidityColor(g1.zone1.humidity),
                stateKey = applyStateStyle(g1.zone1.state),
            ),
            g1z2 = ZoneWidgetData(
                name = "G1 Z2",
                temp = formatDegrees(g1.zone2.temp),
                humidity = formatPercent(g1.zone2.humidity),
                status = formatZoneStatus(g1.zone2.state),
                tempValue = applyTempColor(g1.zone2.temp),
                humidityValue = applyHumidityColor(g1.zone2.humidity),
                stateKey = applyStateStyle(g1.zone2.state),
            ),
            g2 = ZoneWidgetData(
                name = "G2",
                temp = formatDegrees(g2.temp),
                humidity = formatPercent(g2.humidity),
                status = formatZoneStatus(g2.state),
                tempValue = applyTempColor(g2.temp),
                humidityValue = applyHumidityColor(g2.humidity),
                stateKey = applyStateStyle(g2.state),
            ),
            air1 = formatAirLine(t3.sensor1, t3),
            air2 = formatAirLine(t3.sensor2, t3),
            outsideTemp = formatOutsideLine(t3.outside, t3),
            bridgeStatus = buildBridgeStatus(cached, commandState, usedDirectTemperatureNode),
            updatedAt = formatTime(updatedAtMs),
            webUrl = resolveDashboardUrl(context),
        )

        return GreenhouseWidgetUi.buildViews(context, bindCommonActions(context, data))
    }

    private fun buildErrorViews(context: Context, error: String): RemoteViews {
        val shortError = error.trim().ifBlank { "Bridge cache error" }.take(24)
        return GreenhouseWidgetUi.buildViews(
            context,
            GreenhouseWidgetData(
                subtitle = "Немає snapshot",
                g1z1 = ZoneWidgetData("G1 Z1", "--°", "--", "ПОМИЛКА", stateKey = "error"),
                g1z2 = ZoneWidgetData("G1 Z2", "--°", "--", shortError.uppercase(Locale.ROOT), stateKey = "error"),
                g2 = ZoneWidgetData("G2", "--°", "--", "ПОМИЛКА", stateKey = "error"),
                air1 = "--° / -- • --",
                air2 = "--° / -- • --",
                outsideTemp = "--° • --",
                bridgeStatus = "Src: bridge cache   • Cmd: error",
                updatedAt = formatTime(System.currentTimeMillis()),
                webUrl = resolveDashboardUrl(context),
            ),
        )
    }

    private fun resolveTemperatureNode(
        context: Context,
        cached: CachedSnapshot,
    ): Pair<TemperatureNodeSnapshot, Boolean> {
        val cachedNode = cached.snapshot.temperatureNode
        if (cached.source == LocalClimateApi.SOURCE || !shouldUseDirectTemperatureNode(cachedNode)) {
            return cachedNode to false
        }

        val directNode = runCatching {
            TemperatureNodeStatusApi.load(
                context = context,
                seedUrls = listOf(
                    cachedNode.routerUrl,
                    cached.snapshot.greenhouse1.routerUrl,
                    cached.snapshot.greenhouse2.routerUrl,
                    WidgetPrefs.baseUrl(context),
                ),
            )
        }.getOrNull()

        return if (directNode != null && directNode.hasData()) {
            directNode to true
        } else {
            cachedNode to false
        }
    }

    private fun shouldUseDirectTemperatureNode(node: TemperatureNodeSnapshot): Boolean {
        if (hasTemperatureMetrics(node)) {
            return false
        }

        val normalizedStatus = node.routerStatus.orEmpty().trim().lowercase(Locale.ROOT)
        val normalizedNote = node.note.orEmpty().trim().lowercase(Locale.ROOT)
        return normalizedStatus.isBlank() ||
            normalizedStatus.contains("offline") ||
            normalizedNote.contains("not discovered") ||
            normalizedNote.contains("not found") ||
            normalizedNote.contains("offline")
    }

    private fun hasTemperatureMetrics(node: TemperatureNodeSnapshot): Boolean {
        return node.sensor1.temp != null ||
            node.sensor1.humidity != null ||
            node.sensor2.temp != null ||
            node.sensor2.humidity != null ||
            node.outside.temp != null ||
            node.outside.humidity != null
    }

    private fun bindCommonActions(context: Context, data: GreenhouseWidgetData): GreenhouseWidgetData {
        return data.copy(webUrl = resolveDashboardUrl(context))
    }

    private fun applyTempColor(value: Double?): Double? = value

    private fun applyHumidityColor(value: Double?): Double? = value

    private fun applyStateStyle(state: String?): String? = state

    private fun resolveDashboardUrl(context: Context): String {
        return WidgetPrefs.dashboardUrl(context).ifBlank { "http://192.168.50.1" }
    }

    private fun formatDegrees(value: Double?): String = "${UiFormatters.formatMetric(value)}°"

    private fun formatPercent(value: Double?): String {
        return value?.let { "${UiFormatters.formatMetric(it)}%" } ?: "--"
    }

    private fun formatMode(mode: String?): String {
        val normalized = mode.orEmpty().trim().lowercase(Locale.ROOT)
        return when {
            normalized.isBlank() -> "--"
            normalized.contains("auto") || normalized.contains("авт") -> "АВТО"
            normalized.contains("manual") || normalized.contains("руч") -> "РУЧ"
            else -> mode!!.uppercase(Locale.ROOT)
        }
    }

    private fun formatZoneStatus(state: String?): String {
        val normalized = state.orEmpty().trim().lowercase(Locale.ROOT)
        return when {
            normalized.isBlank() -> "--"
            normalized.contains("pause") || normalized.contains("пауз") -> "ПАУЗА"
            normalized.contains("open") || normalized.contains("відкр") -> "ВІДКРИТО"
            normalized.contains("close") || normalized.contains("закр") -> "ЗАКРИТО"
            normalized.contains("manual") || normalized.contains("руч") -> "РУЧНИЙ"
            normalized.contains("auto") || normalized.contains("авт") -> "АВТО"
            normalized.contains("error") ||
                normalized.contains("alarm") ||
                normalized.contains("fail") ||
                normalized.contains("помил") -> "ПОМИЛКА"
            normalized.contains("move") ||
                normalized.contains("run") ||
                normalized.contains("exec") -> "РУХ"
            else -> state!!.uppercase(Locale.ROOT)
        }
    }

    private fun formatAirLine(
        probe: TemperatureProbeSnapshot,
        node: TemperatureNodeSnapshot,
    ): String {
        val humidity = probe.humidity?.let { "${UiFormatters.formatMetric(it)}%" } ?: "--"
        val fallbackState = probe.state
            ?.takeIf { it.isNotBlank() }
            ?: node.routerStatus?.takeIf { it.isNotBlank() }
            ?: node.note?.takeIf { it.isNotBlank() }
        val state = fallbackState?.let(::widgetCommandStatus) ?: "--"
        return "${formatDegrees(probe.temp)} / $humidity • $state"
    }

    private fun formatOutsideLine(
        probe: TemperatureProbeSnapshot,
        node: TemperatureNodeSnapshot,
    ): String {
        val fallbackState = probe.state
            ?.takeIf { it.isNotBlank() }
            ?: node.routerStatus?.takeIf { it.isNotBlank() }
            ?: node.note?.takeIf { it.isNotBlank() }
        val state = fallbackState?.let(::widgetCommandStatus) ?: "--"
        return "${formatDegrees(probe.temp)} • $state"
    }

    private fun buildBridgeStatus(
        cached: CachedSnapshot,
        commandState: BridgeCommandState?,
        usedDirectTemperatureNode: Boolean,
    ): String {
        val command = commandState?.status
            ?: cached.snapshot.greenhouse2.lastAction
            ?: cached.snapshot.greenhouse1.alarm
            ?: "--"
        val source = if (usedDirectTemperatureNode) {
            "${formatSource(cached.source)} + T3 direct"
        } else {
            formatSource(cached.source)
        }
        return "Src: $source   • Cmd: ${widgetCommandStatus(command)}"
    }

    private fun formatSource(source: String): String {
        return when (source) {
            "telegram_bridge" -> "Telegram bridge"
            LocalClimateApi.SOURCE -> "Локально"
            "legacy_http_bootstrap" -> "HTTP bootstrap"
            else -> source.replace('_', ' ')
        }
    }

    private fun widgetCommandStatus(status: String): String {
        return when (status) {
            "prepared_for_telegram" -> "prepared"
            "sent_to_telegram" -> "telegram"
            "sent_direct" -> "direct"
            "received_by_raspberry" -> "raspberry"
            "validated" -> "validated"
            "dispatched_to_http_control" -> "esp32"
            "executing" -> "executing"
            "executed" -> "executed"
            "failed" -> "failed"
            "rejected" -> "rejected"
            "offline" -> "offline"
            else -> status.replace('_', ' ')
        }
    }

    private fun formatTime(timestampMs: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return formatter.format(Date(timestampMs))
    }
}
