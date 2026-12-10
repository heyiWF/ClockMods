package com.clockmods.widget.render;
import java.text.SimpleDateFormat;
import java.util.*;
public final class WidgetTextFormatter {
    private WidgetTextFormatter() { }
    public static String formatWeekday(long now, TimeZone zone, Locale locale) {
        SimpleDateFormat format = new SimpleDateFormat("EEEE", locale);
        format.setTimeZone(zone);
        return format.format(new Date(now));
    }

    public static String timePattern(Locale locale, boolean use24) {
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, use24 ? "Hm" : "hm");
        return pattern == null || pattern.trim().isEmpty() ? (use24 ? "HH:mm" : "h:mm a") : pattern;
    }

    public static String join(String... values) {
        List<String> nonempty=new ArrayList<>();
        for(String value:values) if(value!=null && !value.trim().isEmpty() && !nonempty.contains(value.trim())) nonempty.add(value.trim());
        return String.join(" · ",nonempty);
    }
}
