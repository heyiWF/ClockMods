package com.clockmods.widget

import android.app.Activity
import android.app.Instrumentation
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import com.clockmods.ui.StatusSymbolAcceptance
import com.clockmods.background.ClockPreferences
import com.clockmods.weather.QWeatherConfig
import com.clockmods.weather.WeatherRefreshUseCase
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style
import com.clockmods.widget.render.WidgetWeatherIconFactory
import com.clockmods.widget.update.WidgetRefreshWorker
import com.clockmods.widget.update.WidgetUpdateCoordinator
import java.io.PrintWriter
import java.io.StringWriter

/** Device tests deliberately exercise real RemoteViews reflection and launcher binding APIs. */
class WidgetAcceptanceInstrumentation : Instrumentation() {
    private var messageAcceptance = false
    private var calendarAcceptance = false
    private var calendarWeather = false
    private var calendarDashboardOnly = false
    private var statusSymbols = false
    private lateinit var app: Context
    private var checks = 0

    private fun check(value: Boolean, message: String) {
        checks++
        if (!value) throw AssertionError(message)
    }

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        messageAcceptance = arguments?.getString("message") == "true"
        calendarAcceptance = arguments?.getString("calendar") == "true"
        calendarWeather = arguments?.getString("weather") == "true"
        calendarDashboardOnly = arguments?.getString("dashboard") == "true"
        statusSymbols = arguments?.getString("statusSymbols") == "true"
        start()
    }

    override fun onStart() {
        if (messageAcceptance) { com.clockmods.ultimate.clock.MessageCarouselAcceptance.run(this); return }
        if (statusSymbols) {
            StatusSymbolAcceptance.run(this)
            return
        }
        if (calendarAcceptance) {
            com.clockmods.calendar.CalendarAcceptance.run(
                this, calendarWeather, calendarDashboardOnly,
            )
            return
        }
        val report = Bundle()
        var host: AppWidgetHost? = null
        var resultCode = Activity.RESULT_CANCELED
        try {
            app = targetContext
            check(Build.VERSION.SDK_INT >= 31, "requires API 31+")
            val providers = ArrayList<AppWidgetProviderInfo>()
            for (info in AppWidgetManager.getInstance(app).installedProviders) {
                if (info.provider.packageName == app.packageName) providers += info
            }
            check(providers.size == Style.values().size, "four weather cards in the picker")
            val existingWeatherCount = WidgetUpdateCoordinator.weatherCount(app)
            uiAutomation.adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET")
            val activeHost = AppWidgetHost(app, 9917).also { it.startListening() }
            host = activeHost
            val ids = ArrayList<Int>()
            for (info in providers) {
                val card = Style.forProvider(info.provider.className)
                check(info.previewLayout != 0 && info.configure == null, "card preview and direct binding")
                val id = activeHost.allocateAppWidgetId()
                ids += id
                check(
                    AppWidgetManager.getInstance(app).bindAppWidgetIdIfAllowed(id, info.provider),
                    "bind ${info.provider}",
                )
                WeatherCardAcceptance.verify(this, app, info, activeHost, id, requireNotNull(card))
            }
            if (QWeatherConfig.isConfigured()) {
                val weather = WeatherRefreshUseCase(app).refreshForWidget(true)
                val expected = if (WeatherRefreshUseCase.hasLocation(app, ClockPreferences(app))) {
                    WeatherRefreshUseCase.RefreshResult.SUCCESS
                } else {
                    WeatherRefreshUseCase.RefreshResult.NO_LOCATION
                }
                check(weather == expected, "weather refresh: expected $expected, got $weather")
            }
            check(WidgetUpdateCoordinator.weatherCount(app) == existingWeatherCount + ids.size, "all cards active")
            check(
                WidgetWeatherIconFactory.render(app, "invalid", false, Color.WHITE, 999).width == 144,
                "bounded fallback bitmap",
            )
            for (id in ids) activeHost.deleteAppWidgetId(id)
            WidgetUpdateCoordinator.reconcile(app)
            check(WidgetUpdateCoordinator.weatherCount(app) == existingWeatherCount, "all test weather widgets removed")
            if (existingWeatherCount == 0) {
                val workManager = androidx.work.WorkManager.getInstance(app)
                for (work in workManager.getWorkInfosForUniqueWork(WidgetRefreshWorker.PERIODIC).get()) {
                    check(work.state.isFinished, "weather periodic work cancelled")
                }
            }
            report.putString(
                "stream",
                "PASS: $checks device checks across four hosted weather cards.\n",
            )
            resultCode = Activity.RESULT_OK
        } catch (throwable: Throwable) {
            val trace = StringWriter()
            throwable.printStackTrace(PrintWriter(trace))
            report.putString("stream", trace.toString())
        } finally {
            host?.let {
                it.deleteHost()
                it.stopListening()
            }
            if (::app.isInitialized) WidgetUpdateCoordinator.reconcile(app)
            uiAutomation.dropShellPermissionIdentity()
        }
        finish(resultCode, report)
    }
}
