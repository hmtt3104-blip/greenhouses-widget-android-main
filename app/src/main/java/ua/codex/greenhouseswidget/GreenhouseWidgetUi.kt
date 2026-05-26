package ua.codex.greenhouseswidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.RemoteViews
import java.util.Locale

data class ZoneWidgetData(
    val name: String,
    val temp: String,
    val humidity: String,
    val status: String,
    val tempValue: Double? = null,
    val humidityValue: Double? = null,
    val stateKey: String? = null,
)

data class GreenhouseWidgetData(
    val subtitle: String,
    val g1z1: ZoneWidgetData,
    val g1z2: ZoneWidgetData,
    val g2: ZoneWidgetData,
    val air1: String,
    val air2: String,
    val outsideTemp: String,
    val bridgeStatus: String,
    val updatedAt: String,
    val webUrl: String,
)

object GreenhouseWidgetUi {
    private const val widgetTitle = "Теплиці"
    private const val fallbackWebUrl = "http://192.168.50.1"

    fun update(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        data: GreenhouseWidgetData,
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildViews(context, data))
    }

    fun buildViews(context: Context, data: GreenhouseWidgetData): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_greenhouse)

        views.setTextViewText(R.id.txtWidgetTitle, widgetTitle)
        views.setTextViewText(R.id.txtWidgetSubtitle, data.subtitle)

        views.bindZone(
            nameId = R.id.txtG1Z1Name,
            tempId = R.id.txtG1Z1Temp,
            humidityId = R.id.txtG1Z1Humidity,
            statusId = R.id.txtG1Z1Status,
            zone = data.g1z1,
        )
        views.bindZone(
            nameId = R.id.txtG1Z2Name,
            tempId = R.id.txtG1Z2Temp,
            humidityId = R.id.txtG1Z2Humidity,
            statusId = R.id.txtG1Z2Status,
            zone = data.g1z2,
        )
        views.bindZone(
            nameId = R.id.txtG2Name,
            tempId = R.id.txtG2Temp,
            humidityId = R.id.txtG2Humidity,
            statusId = R.id.txtG2Status,
            zone = data.g2,
        )

        views.setTextViewText(R.id.txtAir1, "1 зона ${data.air1}")
        views.setTextViewText(R.id.txtAir2, "2 зона ${data.air2}")
        views.setTextViewText(R.id.txtAir3, "Температура назовні ${data.outsideTemp}")
        views.setTextViewText(R.id.txtBridgeStatus, data.bridgeStatus)
        views.setTextViewText(R.id.txtUpdated, "Оновлено ${data.updatedAt}")
        views.bindCommonActions(context, data.webUrl)

        return views
    }

    fun demoData(): GreenhouseWidgetData {
        return GreenhouseWidgetData(
            subtitle = "G1 АВТО / G2 АВТО / T3",
            g1z1 = ZoneWidgetData(
                name = "G1 Z1",
                temp = "23.3°",
                humidity = "84.9%",
                status = "ПАУЗА",
                tempValue = 23.3,
                humidityValue = 84.9,
                stateKey = "pause",
            ),
            g1z2 = ZoneWidgetData(
                name = "G1 Z2",
                temp = "22.8°",
                humidity = "77.1%",
                status = "ПАУЗА",
                tempValue = 22.8,
                humidityValue = 77.1,
                stateKey = "pause",
            ),
            g2 = ZoneWidgetData(
                name = "G2",
                temp = "26°",
                humidity = "37.8%",
                status = "ПАУЗА",
                tempValue = 26.0,
                humidityValue = 37.8,
                stateKey = "pause",
            ),
            air1 = "--° / -- • --",
            air2 = "--° / -- • --",
            outsideTemp = "--° • --",
            bridgeStatus = "Src: Telegram bridge   • Cmd: executed",
            updatedAt = "16:01:04",
            webUrl = fallbackWebUrl,
        )
    }

    private fun RemoteViews.bindZone(
        nameId: Int,
        tempId: Int,
        humidityId: Int,
        statusId: Int,
        zone: ZoneWidgetData,
    ) {
        setTextViewText(nameId, zone.name)
        setTextViewText(tempId, zone.temp)
        setTextViewText(humidityId, zone.humidity)
        setTextViewText(statusId, zone.status)
        applyTempColor(tempId, zone.tempValue)
        applyHumidityColor(humidityId, zone.humidityValue)
        applyStateStyle(statusId, zone.stateKey ?: zone.status)
    }

    private fun RemoteViews.bindCommonActions(context: Context, webUrl: String) {
        val safeUrl = webUrl.takeIf { it.isNotBlank() } ?: fallbackWebUrl
        val openWebIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
        val openWebPendingIntent = PendingIntent.getActivity(
            context,
            2001,
            openWebIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val refreshIntent = Intent(context, WidgetTickReceiver::class.java)
            .setAction(WidgetTickReceiver.ACTION_REFRESH_NOW)
        val refreshPendingIntent = PendingIntent.getBroadcast(
            context,
            2002,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        setOnClickPendingIntent(R.id.btnOpenWeb, openWebPendingIntent)
        setOnClickPendingIntent(R.id.widgetRoot, refreshPendingIntent)
    }

    private fun RemoteViews.applyTempColor(viewId: Int, value: Double?) {
        val color = when {
            value == null -> "#8E8E8E"
            value < 16.0 -> "#2D6EA8"
            value < 28.0 -> "#B65E1E"
            value < 34.0 -> "#D26A20"
            else -> "#B33A2D"
        }
        setInt(viewId, "setTextColor", Color.parseColor(color))
    }

    private fun RemoteViews.applyHumidityColor(viewId: Int, value: Double?) {
        val color = when {
            value == null -> "#8E8E8E"
            value < 35.0 -> "#C06A22"
            value < 75.0 -> "#1F6DBC"
            else -> "#12758A"
        }
        setInt(viewId, "setTextColor", Color.parseColor(color))
    }

    private fun RemoteViews.applyStateStyle(viewId: Int, state: String?) {
        val normalized = state.orEmpty().trim().lowercase(Locale.ROOT)
        val (backgroundRes, textColor) = when {
            normalized.isBlank() || normalized == "--" || normalized == "..." -> {
                R.drawable.widget_state_idle to "#31503E"
            }
            normalized.contains("error") ||
                normalized.contains("alarm") ||
                normalized.contains("fail") ||
                normalized.contains("помил") -> {
                R.drawable.widget_state_alert to "#8E2A21"
            }
            normalized.contains("pause") || normalized.contains("пауз") -> {
                R.drawable.bg_pause_badge to "#1F6B45"
            }
            normalized.contains("move") ||
                normalized.contains("run") ||
                normalized.contains("manual") ||
                normalized.contains("руч") -> {
                R.drawable.widget_state_warn to "#83501A"
            }
            normalized.contains("open") ||
                normalized.contains("відкр") ||
                normalized.contains("close") ||
                normalized.contains("закр") ||
                normalized.contains("auto") ||
                normalized.contains("авт") ||
                normalized.contains("ok") ||
                normalized.contains("normal") ||
                normalized.contains("exec") -> {
                R.drawable.widget_state_good to "#1F6A3B"
            }
            else -> R.drawable.widget_state_idle to "#31503E"
        }

        setInt(viewId, "setBackgroundResource", backgroundRes)
        setInt(viewId, "setTextColor", Color.parseColor(textColor))
    }
}
