package ua.codex.greenhouseswidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH && intent.action != ACTION_REFRESH_NOW) return

        val appContext = context.applicationContext
        val update = goAsync()
        GreenhousesWidgetUpdater.refreshAll(appContext, onComplete = { update.finish() })
        WidgetScheduler.scheduleNext(appContext)
    }

    companion object {
        const val ACTION_REFRESH = "ua.codex.greenhouseswidget.ACTION_REFRESH"
        const val ACTION_REFRESH_NOW = "ua.codex.greenhouseswidget.ACTION_REFRESH_NOW"
    }
}
