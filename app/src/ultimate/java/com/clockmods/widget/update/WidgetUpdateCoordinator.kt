package com.clockmods.widget.update

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style
import com.clockmods.widget.render.WeatherCardRemoteViews
import java.util.TimeZone
import java.util.concurrent.Executors

object WidgetUpdateCoordinator {
    private val executor = Executors.newSingleThreadExecutor()

    private fun widgetIds(context: Context, style: Style): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, style.provider))

    @JvmStatic fun execute(work: Runnable) = executor.execute(work)

    @JvmStatic fun weatherCount(context: Context): Int = Style.values().sumOf { widgetIds(context, it).size }

    fun hasForecastWidgets(context: Context): Boolean =
        Style.values().any { it.showsForecast && widgetIds(context, it).isNotEmpty() }

    @JvmStatic fun updateOne(context: Context, id: Int) {
        val manager = AppWidgetManager.getInstance(context)
        val provider = manager.getAppWidgetInfo(id)?.provider ?: return
        if (provider.packageName != context.packageName) return
        val style = Style.forProvider(provider.className) ?: return
        manager.updateAppWidget(id, WeatherCardRemoteViews.create(context, id, style, TimeZone.getDefault()))
    }

    fun updateWeatherWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val zone = TimeZone.getDefault()
        for (style in Style.values()) {
            for (id in widgetIds(context, style)) {
                manager.updateAppWidget(id, WeatherCardRemoteViews.create(context, id, style, zone))
            }
        }
    }

    @JvmStatic fun updateAll(context: Context) {
        updateWeatherWidgets(context)
        reconcile(context)
    }

    @JvmStatic fun reconcile(context: Context) {
        val count = weatherCount(context)
        WidgetRefreshWorker.schedule(context, count)
        WidgetMidnightScheduler.schedule(context, count > 0)
        OutlookSkyScheduler.schedule(context)
    }
}
