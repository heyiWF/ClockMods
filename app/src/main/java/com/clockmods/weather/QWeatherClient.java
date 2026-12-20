package com.clockmods.weather;

import android.content.Context;

import com.clockmods.background.ClockPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;

import static com.clockmods.weather.WeatherModels.WeatherDetail;
import static com.clockmods.weather.WeatherModels.WeatherDisplayData;
import static com.clockmods.weather.WeatherModels.DailyForecast;
import static com.clockmods.weather.WeatherModels.DailyForecastData;

public final class QWeatherClient {
    private final String host;
    private final int timeoutMs;
    private final TlsSocketFactory socketFactory;
    // Requested API language code ("en"/"zh-hant"/"zh"); also drives locally-composed warning text.
    private final String lang;

    public QWeatherClient(Context context, String host) { this(context, host, 15000); }
    public QWeatherClient(Context context, String host, int timeoutMs) {
        this.host = host; this.timeoutMs = timeoutMs;
        this.socketFactory = TlsSocketFactory.create(context.getApplicationContext());
        this.lang = apiLang(new ClockPreferences(context).getClockLanguage());
    }

    /** Maps the stored interface language to the QWeather {@code lang} query value. */
    static String apiLang(String clockLanguage) {
        if (ClockPreferences.LANGUAGE_JAPANESE.equals(clockLanguage)) return "ja";
        if (ClockPreferences.LANGUAGE_KOREAN.equals(clockLanguage)) return "ko";
        if (ClockPreferences.LANGUAGE_ENGLISH.equals(clockLanguage)) return "en";
        if (ClockPreferences.LANGUAGE_TRADITIONAL.equals(clockLanguage)) return "zh-hant";
        return "zh";
    }

    public WeatherDisplayData fetch(double latitude, double longitude) throws Exception {
        return fetch(latitude, longitude, false);
    }

    public WeatherDisplayData fetch(double latitude, double longitude, boolean detailed) throws Exception {
        JSONObject location = getLocation(latitude, longitude);
        double lat = optDouble(location, "lat", latitude);
        double lon = optDouble(location, "lon", longitude);
        return fetchNow(location.getString("id"), location.optString("adm2", ""),
                location.optString("name", ""), lat, lon, detailed);
    }

    public WeatherDisplayData fetchLocation(String locationId, String city, String district) throws Exception {
        return fetchNow(locationId, city, district, Double.NaN, Double.NaN, false);
    }

    public WeatherDisplayData fetchLocation(String locationId, String city, String district,
            double latitude, double longitude, boolean detailed) throws Exception {
        return fetchNow(locationId, city, district, latitude, longitude, detailed);
    }

    public DailyForecastData fetchDaily(double latitude, double longitude) throws Exception {
        JSONObject location = getLocation(latitude, longitude);
        return fetchDailyLocation(location.getString("id"), location.optString("adm2", ""),
                location.optString("name", ""));
    }

    public DailyForecastData fetchDailyLocation(String locationId, String city, String district)
            throws Exception {
        return fetchDailyLocation(locationId, city, district, false);
    }

    public DailyForecastData fetchDailyLocation(String locationId, String city, String district,
            boolean extended) throws Exception {
        String days = extended ? "7d" : "3d";
        JSONObject body = request("/v7/weather/" + days + "?location=" + urlEncode(locationId) + "&lang=" + lang);
        return parseDailyForecast(body, locationId, city, district, System.currentTimeMillis());
    }

    static DailyForecastData parseDailyForecast(JSONObject body, String locationId, String city,
            String district, long updatedAt) throws Exception {
        JSONArray daily = body.optJSONArray("daily");
        if (daily == null || daily.length() == 0) throw new IOException("Empty daily forecast");
        List<DailyForecast> entries = new ArrayList<>();
        for (int index = 0; index < daily.length(); index++) {
            JSONObject day = daily.optJSONObject(index);
            if (day == null) continue;
            String fxDate = day.optString("fxDate", "").trim();
            if (fxDate.length() == 0) continue;
            entries.add(new DailyForecast(fxDate, day.optString("tempMin", ""),
                    day.optString("tempMax", ""), day.optString("iconDay", ""),
                    day.optString("textDay", ""), day.optString("windDirDay", ""),
                    day.optString("windScaleDay", ""), day.optString("humidity", "")));
        }
        if (entries.isEmpty()) throw new IOException("Empty daily forecast");
        return new DailyForecastData(locationId, city, district, updatedAt, entries);
    }

    private WeatherDisplayData fetchNow(String locationId, String city, String district,
            double latitude, double longitude, boolean detailed) throws Exception {
        String path = "/v7/weather/now?location=" + urlEncode(locationId) + "&lang=" + lang;
        JSONObject body = request(path);
        JSONObject now = body.getJSONObject("now");
        WeatherDetail detail = detailed
                ? buildDetail(now, latitude, longitude) : null;
        return new WeatherDisplayData(locationId, city, district,
                now.optString("text", ""), now.optString("icon", ""),
                now.optString("temp", "--"), System.currentTimeMillis(), detail);
    }

    private WeatherDetail buildDetail(JSONObject now, double latitude, double longitude) {
        String warning = null;
        String aqiValue = null;
        String aqiCategory = null;
        if (!Double.isNaN(latitude) && !Double.isNaN(longitude)) {
            warning = fetchWarning(latitude, longitude);
            String[] aqi = fetchAirQuality(latitude, longitude);
            aqiValue = aqi[0];
            aqiCategory = aqi[1];
        }
        return new WeatherDetail(now.optString("feelsLike", ""), now.optString("humidity", ""),
                now.optString("windDir", ""), now.optString("windScale", ""),
                now.optString("precip", ""), warning, aqiValue, aqiCategory);
    }

    private String fetchWarning(double latitude, double longitude) {
        try {
            JSONObject body = requestRaw("/weatheralert/v1/current/"
                    + formatCoordinate(latitude) + "/" + formatCoordinate(longitude) + "?lang=" + lang);
            return formatWarnings(body.optJSONArray("alerts"), lang);
        } catch (Exception ignored) { return null; }
    }

    static String formatWarnings(JSONArray alerts) {
        return formatWarnings(alerts, "zh");
    }

    static String formatWarnings(JSONArray alerts, String lang) {
        if (alerts == null || alerts.length() == 0) return null;
        StringBuilder warnings = new StringBuilder();
        int count = Math.min(alerts.length(), 20);
        for (int index = 0; index < count; index++) {
            JSONObject alert = alerts.optJSONObject(index);
            if (alert == null) continue;
            String warning = formatWarning(alert, lang);
            if (warning == null || warning.length() == 0) continue;
            if (warnings.length() > 0) warnings.append('\n');
            warnings.append(warning);
        }
        return warnings.length() == 0 ? null : warnings.toString();
    }

    static String formatWarning(JSONObject alert) {
        return formatWarning(alert, "zh");
    }

    static String formatWarning(JSONObject alert, String lang) {
        String headline = alert.optString("headline", "").trim();
        if (headline.length() > 0) return headline;

        JSONObject eventType = alert.optJSONObject("eventType");
        String event = eventType == null ? "" : eventType.optString("name", "").trim();
        if (event.length() == 0) return null;

        JSONObject color = alert.optJSONObject("color");
        String colorCode = color == null ? "" : color.optString("code", "").trim();
        if ("en".equals(lang)) {
            String colorName = warningColorNameEnglish(colorCode);
            return colorName.length() == 0
                    ? event + " Warning" : event + " " + colorName + " Warning";
        }
        if ("ja".equals(lang)) return event + "警報";
        if ("ko".equals(lang)) return event + " 경보";
        boolean traditional = "zh-hant".equals(lang);
        String colorName = traditional ? warningColorNameTraditional(colorCode)
                : warningColorName(colorCode);
        return event + colorName + (traditional ? "預警" : "预警");
    }

    private static String warningColorName(String code) {
        if (code.length() == 0) return "";
        switch (code.toLowerCase(Locale.US)) {
            case "white": return "白色";
            case "gray": return "灰色";
            case "green": return "绿色";
            case "blue": return "蓝色";
            case "yellow": return "黄色";
            case "amber": return "琥珀色";
            case "orange": return "橙色";
            case "red": return "红色";
            case "purple": return "紫色";
            case "black": return "黑色";
            default: return code;
        }
    }

    private static String warningColorNameEnglish(String code) {
        if (code.length() == 0) return "";
        switch (code.toLowerCase(Locale.US)) {
            case "white": return "White";
            case "gray": return "Gray";
            case "green": return "Green";
            case "blue": return "Blue";
            case "yellow": return "Yellow";
            case "amber": return "Amber";
            case "orange": return "Orange";
            case "red": return "Red";
            case "purple": return "Purple";
            case "black": return "Black";
            default: return code;
        }
    }

    private static String warningColorNameTraditional(String code) {
        if (code.length() == 0) return "";
        switch (code.toLowerCase(Locale.US)) {
            case "white": return "白色";
            case "gray": return "灰色";
            case "green": return "綠色";
            case "blue": return "藍色";
            case "yellow": return "黃色";
            case "amber": return "琥珀色";
            case "orange": return "橙色";
            case "red": return "紅色";
            case "purple": return "紫色";
            case "black": return "黑色";
            default: return code;
        }
    }

    private String[] fetchAirQuality(double latitude, double longitude) {
        try {
            JSONObject body = requestRaw("/airquality/v1/current/"
                    + formatCoordinate(latitude) + "/" + formatCoordinate(longitude) + "?lang=" + lang);
            JSONArray indexes = body.optJSONArray("indexes");
            if (indexes == null || indexes.length() == 0) return new String[] {null, null};
            JSONObject index = indexes.getJSONObject(0);
            for (int i = 0; i < indexes.length(); i++) {
                if ("qaqi".equals(indexes.getJSONObject(i).optString("code"))) {
                    index = indexes.getJSONObject(i);
                    break;
                }
            }
            String value = index.optString("aqiDisplay", "");
            String category = index.optString("category", "");
            return new String[] {value.length() > 0 ? value : null,
                    category.length() > 0 ? category : null};
        } catch (Exception ignored) { return new String[] {null, null}; }
    }

    private JSONObject getLocation(double latitude, double longitude) throws Exception {
        JSONObject body = request("/geo/v2/city/lookup?location=" + formatLocation(latitude, longitude)
                + "&range=cn&number=1&lang=" + lang);
        JSONArray locations = body.getJSONArray("location");
        if (locations.length() == 0) throw new IOException("No QWeather location");
        return locations.getJSONObject(0);
    }

    static String formatLocation(double latitude, double longitude) {
        return String.format(Locale.US, "%.2f,%.2f", longitude, latitude);
    }

    static String formatCoordinate(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private static double optDouble(JSONObject object, String key, double fallback) {
        String value = object.optString(key, "");
        try { return value.length() > 0 ? Double.parseDouble(value) : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }

    private JSONObject request(String path) throws Exception {
        JSONObject json = requestRaw(path);
        if (!"200".equals(json.optString("code"))) {
            throw new IOException("QWeather error: " + json.optString("code"));
        }
        return json;
    }

    /** Full v1 fields for Studio. No external URLs or arbitrary API paths. */
    public JSONObject fetchStudio(String path) throws Exception {
        if (!path.startsWith("/weather/v1/") && !path.startsWith("/geo/v2/city/lookup?"))
            throw new IllegalArgumentException("Not a Studio weather request");
        return requestRaw(path);
    }

    private JSONObject requestRaw(String path) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL("https://" + host + path).openConnection();
        try {
            if (connection instanceof HttpsURLConnection && socketFactory != null) {
                ((HttpsURLConnection) connection).setSSLSocketFactory(socketFactory);
            }
            connection.setRequestMethod("GET");
            // Never forward the bearer token to a redirected endpoint.
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestProperty("Authorization", "Bearer " + QWeatherSigner.token(
                    QWeatherConfig.credentialId(), QWeatherConfig.developerId(), QWeatherConfig.projectId(),
                    QWeatherConfig.privateKeyBase64(), System.currentTimeMillis() / 1000L));
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) throw new IOException("QWeather redirect rejected");
            String response = read(status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream());
            JSONObject json = new JSONObject(response);
            if (status < 200 || status >= 300) {
                throw new IOException("QWeather error: " + json.optString("code", String.valueOf(status)));
            }
            return json;
        } finally {
            connection.disconnect();
        }
    }

    static String read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Empty QWeather response");
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                if (output.length() + count > 1024 * 1024)
                    throw new IOException("QWeather response too large");
                output.append(buffer, 0, count);
            }
        }
        return output.toString();
    }

    private static String urlEncode(String value) throws Exception {
        return java.net.URLEncoder.encode(value, "UTF-8");
    }
}
