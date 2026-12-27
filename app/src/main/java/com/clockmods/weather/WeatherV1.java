package com.clockmods.weather;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.clockmods.weather.WeatherModels.DailyForecast;
import static com.clockmods.weather.WeatherModels.DailyForecastData;
import static com.clockmods.weather.WeatherModels.WeatherDetail;
import static com.clockmods.weather.WeatherModels.WeatherDisplayData;

/** Map Weather v1 into the existing display and cache models. All requests use localTime=true. */
final class WeatherV1 {
    private WeatherV1() { }

    static WeatherDisplayData current(JSONObject now, WeatherPoint point, long updatedAt,
            WeatherDetail detail) throws IOException {
        JSONObject condition = now.optJSONObject("condition");
        String temperature = temperature(now, "temperature");
        String description = text(condition, "text");
        String code = text(condition, "code");
        if (temperature.isEmpty() && description.isEmpty() && code.isEmpty()) {
            throw new IOException("Empty current weather");
        }
        return new WeatherDisplayData(point.locationId, point.city, point.district, description,
                currentIcon(code, text(now, "validTime")), temperature.isEmpty() ? "--" : temperature,
                updatedAt, detail, point);
    }

    static WeatherDetail detail(JSONObject now, String lang, String warning, String[] air) {
        JSONObject wind = now.optJSONObject("wind");
        JSONObject precipitation = now.optJSONObject("precipitation");
        double amount = precipitation == null ? Double.NaN : value(precipitation, "amount");
        return new WeatherDetail(temperature(now, "feelsLike"), humidity(now),
                windDirection(wind, lang), text(wind, "scale"),
                amount >= 0 ? BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString() : "",
                warning, air[0], air[1]);
    }

    static DailyForecastData daily(JSONObject body, WeatherPoint point, long updatedAt, String lang)
            throws IOException {
        JSONArray days = body.optJSONArray("days");
        List<DailyForecast> entries = new ArrayList<>();
        for (int i = 0; days != null && i < days.length(); i++) {
            JSONObject day = days.optJSONObject(i);
            String start = text(day, "forecastStartTime");
            // Preserve the forecast area's date even when the device uses another time zone.
            if (!start.matches("\\d{4}-\\d{2}-\\d{2}T.+")) continue;
            JSONObject daytime = day.optJSONObject("daytime");
            JSONObject condition = daytime == null ? null : daytime.optJSONObject("condition");
            JSONObject wind = daytime == null ? null : daytime.optJSONObject("wind");
            String low = temperature(day, "temperatureMin");
            String high = temperature(day, "temperatureMax");
            if (low.isEmpty() && high.isEmpty() && condition == null) continue;
            entries.add(new DailyForecast(start.substring(0, 10), low, high,
                    text(condition, "code"), text(condition, "text"), windDirection(wind, lang),
                    text(wind, "scale"), humidity(daytime)));
        }
        if (entries.isEmpty()) throw new IOException("Empty daily forecast");
        return new DailyForecastData(point.locationId, point.city, point.district, updatedAt, entries, point);
    }

    private static String text(JSONObject object, String key) {
        if (object == null || object.isNull(key)) return "";
        Object raw = object.opt(key);
        return raw instanceof String || raw instanceof Number ? raw.toString().trim() : "";
    }

    private static double value(JSONObject object, String key) {
        JSONObject measurement = object.optJSONObject(key);
        double number = measurement == null ? Double.NaN : measurement.optDouble("value", Double.NaN);
        return Double.isInfinite(number) ? Double.NaN : number;
    }

    private static String temperature(JSONObject object, String key) {
        double celsius = value(object, key);
        return Double.isNaN(celsius) ? ""
                : BigDecimal.valueOf(celsius).setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    private static String humidity(JSONObject object) {
        double fraction = object == null ? Double.NaN : object.optDouble("humidity", Double.NaN);
        return fraction >= 0 && fraction <= 1 ? Long.toString(Math.round(fraction * 100)) : "";
    }

    // A condition code no longer distinguishes day and night. Use v1's local 07:00–19:00
    // daytime interval for conditions with a separate night asset, without another API call.
    private static String currentIcon(String code, String localTime) {
        if (localTime.length() < 13 || localTime.charAt(10) != 'T') return code;
        String hour = localTime.substring(11, 13);
        if (!hour.matches("[01][0-9]|2[0-3]") || (hour.compareTo("07") >= 0 && hour.compareTo("19") < 0)) {
            return code;
        }
        switch (code) {
            case "100": case "101": case "102": case "103":
            case "300": case "301": case "406": case "407":
                return Integer.toString(Integer.parseInt(code) + 50);
            default: return code;
        }
    }

    private static final String[] COMPASS = {
            "n", "nne", "ne", "ene", "e", "ese", "se", "sse", "s", "ssw", "sw", "wsw", "w", "wnw", "nw", "nnw"
    };
    private static final String[] DIRECTIONS = {
            "北", "东北偏北", "东北", "东北偏东", "东", "东南偏东", "东南", "东南偏南",
            "南", "西南偏南", "西南", "西南偏西", "西", "西北偏西", "西北", "西北偏北"
    };

    private static String windDirection(JSONObject wind, String lang) {
        String code = text(wind == null ? null : wind.optJSONObject("direction"), "compass")
                .toLowerCase(Locale.US);
        boolean traditional = "zh-hant".equals(lang);
        if ("zh".equals(lang) || traditional) {
            if ("none".equals(code)) return traditional ? "無風" : "无风";
            if ("vrb".equals(code)) return traditional ? "風向不定" : "风向不定";
            for (int i = 0; i < COMPASS.length; i++) {
                if (COMPASS[i].equals(code)) {
                    return traditional ? DIRECTIONS[i].replace('东', '東') + "風" : DIRECTIONS[i] + "风";
                }
            }
        }
        if ("none".equals(code)) return "Calm";
        if ("vrb".equals(code)) return "Variable";
        return code.toUpperCase(Locale.US);
    }
}
