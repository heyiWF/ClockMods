package com.clockmods.widget;
import com.clockmods.widget.render.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class WidgetTextFormatterTest {
@Test public void formatsRespectZoneAndLocale() {
 long now=java.time.Instant.parse("2026-09-18T17:00:00Z").toEpochMilli();
 java.util.TimeZone sh=java.util.TimeZone.getTimeZone("Asia/Shanghai");
 assertEquals("星期六",WidgetTextFormatter.formatWeekday(now,sh,java.util.Locale.TAIWAN));
 assertEquals("h:mm a",WidgetTextFormatter.timePattern(java.util.Locale.ENGLISH,false));
 assertEquals("HH:mm",WidgetTextFormatter.timePattern(java.util.Locale.CHINA,true));
 assertEquals("A · B",WidgetTextFormatter.join("",null,"A","B","A"));
}
}
