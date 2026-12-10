package com.clockmods.widget.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WidgetDataChangedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val system = action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_LOCALE_CHANGED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_USER_PRESENT ||
            action == Intent.ACTION_CONFIGURATION_CHANGED
        if (!system && action != MIDNIGHT && action != WEATHER_CHANGED && action != LANGUAGE_CHANGED &&
            action != OutlookSkyScheduler.ACTION
        ) return

        val pending = goAsync()
        val appContext = context.applicationContext
        WidgetUpdateCoordinator.execute {
            try {
                when {
                    action == WEATHER_CHANGED -> WidgetUpdateCoordinator.updateWeatherWidgets(appContext)
                    action == OutlookSkyScheduler.ACTION -> OutlookSkyScheduler.refresh(appContext)
                    else -> {
                        WidgetUpdateCoordinator.updateAll(appContext)
                        if (action == LANGUAGE_CHANGED) WidgetRefreshWorker.refreshAfterLanguageChange(appContext)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val MIDNIGHT = "com.clockmods.widget.MIDNIGHT"
        const val LANGUAGE_CHANGED = "com.clockmods.widget.LANGUAGE_CHANGED"
        const val WEATHER_CHANGED = "com.clockmods.widget.WEATHER_CHANGED"
    }
}
