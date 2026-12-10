package com.clockmods.widget;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style;
import com.clockmods.widget.render.*;
import com.clockmods.widget.update.*;
import java.io.*;
import java.util.*;
/** Device tests deliberately exercise real RemoteViews reflection and launcher binding APIs. */
public final class WidgetAcceptanceInstrumentation extends Instrumentation {
    private Context app;
    private int checks;
    private boolean onlineWeather;
    private boolean messageProbe;
    private void check(boolean value,String message) { checks++; if(!value) throw new AssertionError(message); }
    @Override public void onCreate(Bundle args) { super.onCreate(args); messageProbe = args != null && "true".equals(args.getString("message")); onlineWeather=args!=null && "online".equals(args.getString("weather")); start(); }
    @Override public void onStart() {
        if(messageProbe) { com.clockmods.ultimate.clock.MessageCarouselAcceptance.run(this); return; }
        Bundle report=new Bundle();
        AppWidgetHost host=null; int resultCode=Activity.RESULT_CANCELED;
        try {
            app=getTargetContext();
            check(Build.VERSION.SDK_INT>=31,"requires API 31+");
            java.util.List<AppWidgetProviderInfo> providers=new ArrayList<>();
            for(AppWidgetProviderInfo info:AppWidgetManager.getInstance(app).getInstalledProviders())
                if(info.provider.getPackageName().equals(app.getPackageName())) providers.add(info);
            check(providers.size()==Style.values().length,"four weather cards in the picker");
            getUiAutomation().adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET");
            host=new AppWidgetHost(app,9917);host.deleteHost();host.startListening();
            int baselineWeather=WidgetUpdateCoordinator.weatherCount(app);
            ArrayList<Integer> ids=new ArrayList<>();
            for(AppWidgetProviderInfo info:providers) {
                Style card = Style.forProvider(info.provider.getClassName());
                check(card != null && info.previewLayout != 0 && info.configure == null, "card preview and direct binding");
                int id=host.allocateAppWidgetId();ids.add(id);
                check(AppWidgetManager.getInstance(app).bindAppWidgetIdIfAllowed(id,info.provider),"bind "+info.provider);
                WeatherCardAcceptance.verify(this, app, info, host, id, card);
            }
            if(onlineWeather) {
                com.clockmods.weather.WeatherRefreshUseCase.RefreshResult weather=new com.clockmods.weather.WeatherRefreshUseCase(app).refreshForWidget(true);
                check(weather==com.clockmods.weather.WeatherRefreshUseCase.RefreshResult.SUCCESS,"live weather refresh: "+weather);
            }
            check(WidgetUpdateCoordinator.weatherCount(app) == baselineWeather + ids.size(), "all cards active");
            check(WidgetWeatherIconFactory.render(app,"invalid",false,Color.WHITE,999).getWidth()==144,"bounded fallback bitmap");
            for(int id:ids) host.deleteAppWidgetId(id);
            WidgetUpdateCoordinator.reconcile(app);
            check(WidgetUpdateCoordinator.weatherCount(app)==baselineWeather,"existing weather instances preserved");
            if(baselineWeather==0)
            for(androidx.work.WorkInfo work:androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWork(WidgetRefreshWorker.PERIODIC).get())
                check(work.getState().isFinished(),"weather periodic work cancelled");
            report.putString("stream","PASS: "+checks+" device checks across four hosted weather cards.\n");
            resultCode=Activity.RESULT_OK;
        } catch(Throwable e) {
            StringWriter trace=new StringWriter();e.printStackTrace(new PrintWriter(trace));report.putString("stream",trace.toString());
        } finally {
            if(host!=null) {host.deleteHost();host.stopListening();}
            if(app!=null) WidgetUpdateCoordinator.reconcile(app);
            getUiAutomation().dropShellPermissionIdentity();
        }
        finish(resultCode,report);
    }
}
