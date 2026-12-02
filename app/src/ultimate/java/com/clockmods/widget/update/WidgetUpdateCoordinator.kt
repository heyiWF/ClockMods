package com.clockmods.widget.update

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.clockmods.widget.model.WidgetConfig
import com.clockmods.widget.model.WidgetKind
import com.clockmods.widget.provider.AnalogClockWidgetProvider
import com.clockmods.widget.provider.CalendarWidgetProvider
import com.clockmods.widget.provider.DigitalClockWidgetProvider
import com.clockmods.widget.provider.WeatherClockWidgetProvider
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style
import com.clockmods.widget.render.WeatherCardRemoteViews
import com.clockmods.widget.render.WidgetRemoteViewsFactory
import com.clockmods.widget.store.WidgetConfigStore
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

object WidgetUpdateCoordinator {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val providers = arrayOf(
        DigitalClockWidgetProvider::class.java,
        AnalogClockWidgetProvider::class.java,
        WeatherClockWidgetProvider::class.java,
        CalendarWidgetProvider::class.java,
    )

    private fun widgetIds(context: Context, provider: Class<*>): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, provider))

    private fun weatherIds(context: Context, forecastOnly: Boolean = false): List<Int> = buildList {
        if (!forecastOnly) addAll(widgetIds(context, WeatherClockWidgetProvider::class.java).asIterable())
        for (style in Style.values()) {
            if (!forecastOnly || style.showsForecast) addAll(widgetIds(context, style.provider).asIterable())
        }
    }

    @JvmStatic fun execute(work: Runnable) {
        executor.execute(work)
    }

    @JvmStatic fun kindFor(context: Context, id: Int): WidgetKind? {
        val provider = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider ?: return null
        return kindFor(context, provider)
    }

    private fun kindFor(context: Context, provider: ComponentName): WidgetKind? {
        if (context.packageName != provider.packageName) return null
        if (Style.forProvider(provider.className) != null) return WidgetKind.WEATHER
        for (index in providers.indices) {
            if (providers[index].name == provider.className) return WidgetKind.values()[index]
        }
        return null
    }

    @JvmStatic fun active(context: Context): List<WidgetConfig> {
        val all = ArrayList<WidgetConfig>()
        val store = WidgetConfigStore(context)
        for (index in providers.indices) {
            val kind = WidgetKind.values()[index]
            val ids = if (kind == WidgetKind.WEATHER) weatherIds(context)
                else widgetIds(context, providers[index]).asIterable()
            for (id in ids) {
                val config = store.getOrDefault(id, kind)
                if (!store.contains(id)) store.save(config)
                all += config
            }
        }
        return all
    }

    @JvmStatic fun weatherCount(context: Context): Int = weatherIds(context).size

    fun hasForecastWidgets(context: Context): Boolean = weatherIds(context, forecastOnly = true).isNotEmpty()

    @JvmStatic fun updateOne(context: Context, id: Int) {
        val manager = AppWidgetManager.getInstance(context)
        val info = manager.getAppWidgetInfo(id) ?: return
        val kind = kindFor(context, info.provider) ?: return
        val style = Style.forProvider(info.provider.className)
        val views = if (style == null) {
            WidgetRemoteViewsFactory.createResponsive(context, id, kind)
        } else {
            WeatherCardRemoteViews.create(context, id, style, weatherCardZone(context, id))
        }
        manager.updateAppWidget(id, views)
    }

    @JvmStatic fun weatherCardZone(context: Context, id: Int) =
        WidgetConfigStore(context).getOrDefault(id, WidgetKind.WEATHER).zone()

    @JvmStatic fun updateAll(context: Context) {
        active(context).forEach { updateOne(context, it.appWidgetId) }
        reconcile(context)
    }

    @JvmStatic fun updateWeatherWidgets(context: Context) {
        weatherIds(context).forEach { updateOne(context, it) }
    }

    @JvmStatic fun reconcile(context: Context) {
        val configs = active(context)
        val ids = configs.mapTo(HashSet()) { it.appWidgetId }
        val weather = configs.count { it.kind == WidgetKind.WEATHER }
        val store = WidgetConfigStore(context)
        store.getAll().filterNot { ids.contains(it.appWidgetId) }.forEach { store.delete(it.appWidgetId) }
        WidgetRefreshWorker.schedule(context, weather)
        WidgetMidnightScheduler.schedule(context, configs)
        OutlookSkyScheduler.schedule(context)
    }
}
