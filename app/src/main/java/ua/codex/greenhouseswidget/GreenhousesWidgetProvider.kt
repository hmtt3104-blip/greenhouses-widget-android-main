package ua.codex.greenhouseswidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class GreenhousesWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        WidgetScheduler.scheduleNext(context)
        GreenhousesWidgetUpdater.refreshAll(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetScheduler.scheduleNext(context)
        GreenhousesWidgetUpdater.refreshAll(context)
    }

    override fun onDisabled(context: Context) {
        WidgetScheduler.cancel(context)
    }
}
