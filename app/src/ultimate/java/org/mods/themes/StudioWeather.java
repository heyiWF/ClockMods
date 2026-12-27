package org.mods.themes;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import com.clockmods.weather.QWeatherClient;
import com.clockmods.weather.QWeatherConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Called on WebView's interception workers only. The theme cannot supply a URL,
 * coordinates, credentials or forecast length. Only an explicit city pick persists. */
final class StudioWeather {
    private final Context context;
    private final SharedPreferences prefs;
    private final Map<String,JSONObject> results = new LinkedHashMap<>();
    private static final Map<String,Entry> cache = new LinkedHashMap<>();
    private static final class Entry {
        JSONObject value;
        long expires;
    }

    StudioWeather(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences("studio_weather", Context.MODE_PRIVATE);
    }

    private static String language(String locale) {
        if ("zh-TW".equals(locale)) return "zh-hant";
        if ("en-US".equals(locale)) return "en";
        if ("ja-JP".equals(locale)) return "ja";
        if ("ko-KR".equals(locale)) return "ko";
        return "zh";
    }

    private static boolean configured() {
        return QWeatherConfig.isConfigured();
    }

    private JSONObject request(String path) throws Exception {
        return new QWeatherClient(context,QWeatherConfig.apiHost(),8000).fetchStudio(path);
    }

    // Coalesce simultaneous previews without blocking unrelated locations or endpoints.
    private JSONObject cached(String path, long ttl) throws Exception {
        Entry entry;
        synchronized(cache) {
            entry = cache.get(path);
            if (entry==null) {
                if (cache.size()>=32) cache.remove(cache.keySet().iterator().next());
                entry = new Entry();
                cache.put(path,entry);
            }
        }
        synchronized(entry) {
            long now = System.currentTimeMillis();
            if (entry.expires<=now) {
                entry.expires = now+60000;
                entry.value = null;
                entry.value = request(path);
                entry.expires = now+ttl;
            }
            if (entry.value==null) throw new IOException("Weather unavailable");
            return entry.value;
        }
    }

    private JSONArray lookup(String name, String lang) throws Exception {
        return cached("/geo/v2/city/lookup?location="+Uri.encode(name)+"&number=10&lang="+lang,3600000)
                .getJSONArray("location");
    }

    synchronized JSONObject cities(Uri uri) throws JSONException {
        if (!configured()) throw new IllegalStateException();
        String pick = uri.getQueryParameter("pick");
        if (pick!=null) {
            JSONObject city = results.get(pick);
            if (city==null) throw new IllegalArgumentException();
            prefs.edit().putString("city",city.toString()).apply();
            results.clear();
            return new JSONObject();
        }
        String q = uri.getQueryParameter("q");
        if (q==null || q.trim().isEmpty() || q.length()>48) throw new IllegalArgumentException();
        JSONArray list;
        try { list=lookup(q,language(uri.getQueryParameter("lang"))); }
        catch (Exception unavailable) { throw new IllegalStateException(); }
        results.clear();
        JSONArray choices = new JSONArray();
        for (int i=0;i<Math.min(10,list.length());i++) {
            JSONObject row = list.getJSONObject(i);
            String id = row.getString("id");
            String name = row.optString("adm1")+" · "+row.optString("adm2")+" · "+row.getString("name");
            choices.put(new JSONObject().put("id",id).put("name",name));
            results.put(id,row);
        }
        return new JSONObject().put("choices",choices);
    }

    private JSONObject location(String lang) throws Exception {
        String saved = prefs.getString("city",null);
        if (saved!=null) return new JSONObject(saved);
        com.clockmods.background.ClockPreferences settings = new com.clockmods.background.ClockPreferences(context);
        if (settings.isWeatherEnabled()) {
            String mode=settings.getWeatherLocationMode(), id=settings.getWeatherLocationId();
            if ("manual".equals(mode) && !id.isEmpty()) {
                double lat=settings.getWeatherLatitude(),lon=settings.getWeatherLongitude();
                if (Double.isFinite(lat) && Double.isFinite(lon))
                    return new JSONObject().put("lat",lat).put("lon",lon).put("name",settings.getWeatherDistrict().isEmpty()
                            ?settings.getWeatherCity():settings.getWeatherDistrict());
                return lookup(id,lang).getJSONObject(0);
            }
            com.clockmods.weather.WeatherModels.WeatherDisplayData last =
                    new com.clockmods.weather.WeatherRepository(context).getCached(mode,id);
            if (last != null && last.point != null) {
                String name = last.district == null || last.district.isEmpty() ? last.city : last.district;
                return new JSONObject().put("lat", last.point.latitude).put("lon", last.point.longitude)
                        .put("name", name);
            }
            if(last!=null && last.locationId!=null && !last.locationId.isEmpty())
                return lookup(last.locationId,lang).getJSONObject(0);
        }
        return null;
    }

    JSONObject snapshot(Uri uri) throws JSONException {
        String lang=language(uri.getQueryParameter("lang"));
        boolean zh=lang.startsWith("zh");
        JSONObject data=new JSONObject();
        if (!configured()) return data.put("error",zh?"天气未配置":"Weather not configured");
        String parts=uri.getQueryParameter("parts");
        if (parts==null || !parts.matches("(current|daily|hourly)(,(current|daily|hourly)){0,2}"))
            throw new IllegalArgumentException();
        String error=zh?"天气暂不可用":"Weather unavailable";
        try {
            JSONObject city=location(lang);
            if (city==null) return data;
            data.put("city",city.getString("name"));
            double lat=city.getDouble("lat"),lon=city.getDouble("lon");
            if (!(Math.abs(lat)<=90 && Math.abs(lon)<=180)) throw new IllegalArgumentException();
            String coords=String.format(Locale.ROOT,"/%.2f/%.2f?localTime=true&lang=%s",lat,lon,lang);
            for (String part:Arrays.asList("current","daily","hourly")) {
                if (!Arrays.asList(parts.split(",")).contains(part)) continue;
                try {
                    String suffix="daily".equals(part)?"&days=7":"hourly".equals(part)?"&hours=24":"";
                    JSONObject result=cached("/weather/v1/"+part+coords+suffix,
                            "current".equals(part)?600000:1800000);
                    if ("daily".equals(part)) result.getJSONArray("days");
                    else if ("hourly".equals(part)) result.getJSONArray("hours");
                    else result.getJSONObject("condition");
                    data.put(part,result);
                } catch (Exception unavailable) { data.put("error",error); }
            }
        } catch (Exception unavailable) { data.put("error",error); }
        return data;
    }
}
