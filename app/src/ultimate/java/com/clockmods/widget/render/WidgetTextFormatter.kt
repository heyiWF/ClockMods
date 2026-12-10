package com.clockmods.widget.render

import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object WidgetTextFormatter {
    @JvmStatic fun formatWeekday(now: Long, zone: TimeZone, locale: Locale): String =
        SimpleDateFormat("EEEE", locale).apply { timeZone = zone }.format(Date(now))

    @JvmStatic fun timePattern(locale: Locale, use24: Boolean): String =
        DateFormat.getBestDateTimePattern(locale, if (use24) "HHmm" else "hhmm").takeUnless { it.isNullOrBlank() }
            ?: if (use24) "HH:mm" else "hh:mm a"

    @JvmStatic fun join(vararg values: String?): String = values.asSequence()
        .filterNotNull()
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .joinToString(" · ")
}
