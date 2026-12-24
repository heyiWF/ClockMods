package org.mods.themes;

import android.content.Context;

import com.clockmods.calendar.imports.ImportedSchedules;
import com.clockmods.calendar.imports.UserCalendarStore;
import com.clockmods.pro.schedule.ScheduleItem;
import com.clockmods.pro.schedule.ScheduleStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.List;
import java.util.TimeZone;

/** Studio and native calendar layouts edit the same manual rows. ICS stays read-only. */
final class StudioScheduleStore {
    private StudioScheduleStore() {}

    private static List<ScheduleItem> local(Context context, LocalDate date) {
        return new ScheduleStore(context).itemsFor(date.getYear(), date.getMonthValue()-1, date.getDayOfMonth());
    }

    static JSONArray manual(Context context, LocalDate date) throws JSONException {
        return encode(local(context, date));
    }

    static JSONArray items(Context context, LocalDate date) throws JSONException {
        List<ScheduleItem> imported = ImportedSchedules.on(context, UserCalendarStore.get(context),
                date.getYear(), date.getMonthValue()-1, date.getDayOfMonth(), TimeZone.getDefault());
        return encode(ImportedSchedules.merge(local(context, date), imported));
    }

    private static JSONArray encode(List<ScheduleItem> rows) throws JSONException {
        JSONArray data = new JSONArray();
        for (ScheduleItem item : rows) {
            JSONObject row = new JSONObject().put("id", item.id).put("title", item.title)
                    .put("hour", item.hour).put("minute", item.minute);
            if (!item.importSource.isEmpty()) row.put("readonly", true)
                    .put("range", item.timeRange).put("details", item.details);
            data.put(row);
        }
        return data;
    }

    static void remove(Context context, LocalDate date, String id) {
        new ScheduleStore(context, true).remove(date.getYear(), date.getMonthValue()-1, date.getDayOfMonth(), id);
    }

    static void save(Context context, LocalDate date, String id, String title, int hour, int minute) {
        new ScheduleStore(context, true).save(date.getYear(), date.getMonthValue()-1, date.getDayOfMonth(),
                id, title, hour, minute);
    }
}
