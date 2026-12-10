package com.clockmods.widget.update

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.util.TimeZone

object WidgetMidnightScheduler {
    fun nextMidnight(now: Long, zone: TimeZone): Long {
        val local = Instant.ofEpochMilli(now).atZone(zone.toZoneId())
        return local.toLocalDate().plusDays(1).atStartOfDay(local.zone).toInstant().toEpochMilli()
    }

    @JvmStatic fun schedule(context: Context, hasWidgets: Boolean) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val alarm = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WidgetDataChangedReceiver::class.java).setAction(WidgetDataChangedReceiver.MIDNIGHT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.cancel(alarm)
        if (!hasWidgets) return
        // Inexact RTC alarm: no exact-alarm permission or waking a sleeping device for a date label.
        manager.set(AlarmManager.RTC, nextMidnight(System.currentTimeMillis(), TimeZone.getDefault()) + 1000, alarm)
    }
}
