package com.clockmods.widget.update;
import android.appwidget.*;
import android.content.*;
import com.clockmods.widget.model.*;
import com.clockmods.widget.store.WidgetConfigStore;
import com.clockmods.widget.provider.*;
import com.clockmods.widget.render.WeatherCardRemoteViews;
import com.clockmods.widget.render.WidgetRemoteViewsFactory;
import com.clockmods.widget.render.WidgetTimeZone;
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style;
import java.util.*;
import java.util.concurrent.*;
public final class WidgetUpdateCoordinator {
    private static final ExecutorService EXECUTOR=Executors.newSingleThreadExecutor();
    private static final Class<?>[] PROVIDERS={DigitalClockWidgetProvider.class,AnalogClockWidgetProvider.class,WeatherClockWidgetProvider.class,CalendarWidgetProvider.class};
    private WidgetUpdateCoordinator() { }

    private static int[] widgetIds(Context context, Class<?> provider) {
        return AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, provider));
    }

    private static List<Integer> weatherIds(Context context, boolean forecastOnly) {
        List<Integer> ids = new ArrayList<>();
        if (!forecastOnly) {
            for (int id : widgetIds(context, WeatherClockWidgetProvider.class)) ids.add(id);
        }
        for (Style style : Style.values()) {
            if (forecastOnly && !style.showsForecast) continue;
            for (int id : widgetIds(context, style.provider)) ids.add(id);
        }
        return ids;
    }
    public static void execute(Runnable work) { EXECUTOR.execute(work); }
    public static WidgetKind kindFor(Context c,int id) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
        return info == null ? null : kindFor(c, info.provider);
    }
    private static WidgetKind kindFor(Context c, ComponentName provider) {
        if (!c.getPackageName().equals(provider.getPackageName())) return null;
        if (Style.forProvider(provider.getClassName()) != null) return WidgetKind.WEATHER;
        for(int i=0;i<PROVIDERS.length;i++) if(PROVIDERS[i].getName().equals(provider.getClassName())) return WidgetKind.values()[i];
        return null;
    }
    public static List<WidgetConfig> active(Context c) {
        List<WidgetConfig> all=new ArrayList<>(); WidgetConfigStore store=new WidgetConfigStore(c);
        for (int i = 0; i < PROVIDERS.length; i++) {
            WidgetKind kind = WidgetKind.values()[i];
            if (kind == WidgetKind.WEATHER) {
                for (int id : weatherIds(c, false)) all.add(activeConfig(store, id, kind));
            } else {
                for (int id : widgetIds(c, PROVIDERS[i])) all.add(activeConfig(store, id, kind));
            }
        }
        return all;
    }
    private static WidgetConfig activeConfig(WidgetConfigStore store, int id, WidgetKind kind) {
        WidgetConfig config = store.getOrDefault(id, kind);
        if (!store.contains(id)) store.save(config);
        return config;
    }

    public static int weatherCount(Context context) { return weatherIds(context, false).size(); }

    public static boolean hasForecastWidgets(Context context) { return !weatherIds(context, true).isEmpty(); }
    public static void updateOne(Context c,int id) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
        if (info == null) return;
        WidgetKind kind = kindFor(c, info.provider);
        if (kind == null) return;
        Style style = Style.forProvider(info.provider.getClassName());
        manager.updateAppWidget(id, style == null
                ? WidgetRemoteViewsFactory.createResponsive(c, id, kind)
                : WeatherCardRemoteViews.create(c, id, style, weatherCardZone(c, id)));
    }
    static TimeZone weatherCardZone(Context context, int widgetId) {
        return WidgetTimeZone.from(context);
    }
    public static void updateAll(Context c) {
        for(WidgetConfig config:active(c)) updateOne(c,config.appWidgetId);
        reconcile(c);
    }
    public static void updateWeatherWidgets(Context c) {
        for (int id : weatherIds(c, false)) updateOne(c, id);
    }
    public static void reconcile(Context c) {
        List<WidgetConfig> configs=active(c); Set<Integer> ids=new HashSet<>(); int weather=0;
        for(WidgetConfig config:configs) { ids.add(config.appWidgetId); if(config.kind==WidgetKind.WEATHER) weather++; }
        WidgetConfigStore store=new WidgetConfigStore(c);
        for(WidgetConfig config:store.getAll()) if(!ids.contains(config.appWidgetId)) store.delete(config.appWidgetId);
        WidgetRefreshWorker.schedule(c,weather); WidgetMidnightScheduler.schedule(c,configs);
        OutlookSkyScheduler.schedule(c);
    }
}
