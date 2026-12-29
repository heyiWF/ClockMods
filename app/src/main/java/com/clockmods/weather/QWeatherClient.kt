package com.clockmods.weather

import android.content.Context
import com.clockmods.background.ClockPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

class QWeatherClient @JvmOverloads constructor(context: Context, private val host: String, private val timeoutMs: Int = 15000) {
    private val appContext = context.applicationContext
    private val socketFactory = TlsSocketFactory.create(appContext)
    private val lang = apiLang(ClockPreferences(context).getClockLanguage())
    @Throws(Exception::class) fun fetch(latitude: Double, longitude: Double) = fetch(latitude, longitude, false)
    @Throws(Exception::class)
    fun fetch(latitude: Double, longitude: Double, detailed: Boolean): WeatherModels.WeatherDisplayData =
        fetchNow(locationAt(latitude, longitude), detailed)

    @Throws(Exception::class)
    fun locationAt(latitude: Double, longitude: Double): WeatherPoint {
        if (!WeatherPoint.valid(latitude, longitude)) throw IOException("Invalid weather coordinates")
        val location = getLocation(formatLocation(latitude, longitude))
        return WeatherPoint(location.getString("id"), location.optString("adm2", ""),
            location.optString("name", ""), latitude, longitude)
    }

    // Old preferences and cached widget observations can contain just a GeoAPI ID.
    @Throws(Exception::class)
    fun savedLocation(id: String, city: String, district: String, latitude: Double, longitude: Double): WeatherPoint {
        val missing = !WeatherPoint.valid(latitude, longitude)
        val english = lang == "en"
        val entry = if (missing || english) {
            try {
                WeatherLocationCatalog.load(appContext).findById(id)
            } catch (_: IOException) {
                null
            }
        } else null
        var lat = if (missing && entry != null) entry.latitude else latitude
        var lon = if (missing && entry != null) entry.longitude else longitude
        if (!WeatherPoint.valid(lat, lon)) {
            val location = getLocation(urlEncode(id))
            lat = location.getDouble("lat")
            lon = location.getDouble("lon")
        }
        return WeatherPoint(id, if (english) entry?.displayCity(true) ?: city else city,
            if (english) entry?.displayDistrict(true) ?: district else district, lat, lon)
    }

    @Throws(Exception::class)
    fun fetchLocation(locationId: String, city: String, district: String, latitude: Double = Double.NaN,
                      longitude: Double = Double.NaN, detailed: Boolean = false) =
        fetchNow(savedLocation(locationId, city, district, latitude, longitude), detailed)

    @Throws(Exception::class)
    fun fetchDaily(point: WeatherPoint, extended: Boolean): WeatherModels.DailyForecastData {
        val body = requestRaw(point.dailyPath(lang, extended))
        return WeatherV1.daily(body, point, System.currentTimeMillis(), lang)
    }

    private fun fetchNow(point: WeatherPoint, detailed: Boolean): WeatherModels.WeatherDisplayData {
        val now = requestRaw(point.currentPath(lang))
        val detail = if (detailed) WeatherV1.detail(now, lang, fetchWarning(point), fetchAirQuality(point)) else null
        return WeatherV1.current(now, point, System.currentTimeMillis(), detail)
    }

    private fun fetchWarning(point: WeatherPoint): String? = try { formatWarnings(requestRaw("/weatheralert/v1/current/${point.coordinates()}?lang=$lang").optJSONArray("alerts"), lang) } catch (_: Exception) { null }
    private fun fetchAirQuality(point: WeatherPoint): Array<String?> {
        return try {
            val indexes = requestRaw("/airquality/v1/current/${point.coordinates()}?lang=$lang").optJSONArray("indexes") ?: return arrayOfNulls(2)
            if (indexes.length() == 0) return arrayOfNulls(2)
            var index = indexes.getJSONObject(0)
            for (i in 0 until indexes.length()) if (indexes.getJSONObject(i).optString("code") == "qaqi") { index = indexes.getJSONObject(i); break }
            arrayOf(index.optString("aqiDisplay", "").takeIf(String::isNotEmpty), index.optString("category", "").takeIf(String::isNotEmpty))
        } catch (_: Exception) { arrayOfNulls(2) }
    }
    private fun getLocation(query: String): JSONObject {
        val body = requestRaw("/geo/v2/city/lookup?location=$query&range=cn&number=1&lang=$lang")
        if (body.optString("code") != "200") throw IOException("QWeather error: ${body.optString("code")}")
        val locations = body.getJSONArray("location")
        if (locations.length() == 0) throw IOException("No QWeather location")
        return locations.getJSONObject(0)
    }

    /** Full v1 fields for Studio. No external URLs or arbitrary API paths. */
    @Throws(Exception::class)
    fun fetchStudio(path: String): JSONObject {
        require(path.startsWith("/weather/v1/") || path.startsWith("/geo/v2/city/lookup?"))
        return requestRaw(path)
    }

    private fun requestRaw(path: String): JSONObject {
        if (!QWeatherConfig.isConfigured() || host != QWeatherConfig.apiHost()) {
            throw IOException("Invalid weather endpoint")
        }
        val connection = URL("https://$host$path").openConnection() as HttpURLConnection
        try {
            if (connection is HttpsURLConnection && socketFactory != null) connection.sslSocketFactory = socketFactory
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            WeatherRoute.authorize(connection)
            val status = connection.responseCode
            if (status in 300..399) throw IOException("QWeather redirect rejected")
            val response = read(if (status in 200..299) connection.inputStream else connection.errorStream)
            val json = JSONObject(response)
            if (status !in 200..299) throw IOException("QWeather error: " + json.optString("code", status.toString()))
            return json
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        @JvmStatic @Throws(IOException::class) fun read(input: java.io.InputStream?): String {
            if (input == null) throw IOException("Empty QWeather response")
            return input.bufferedReader(Charsets.UTF_8).use { reader ->
                val output = StringBuilder()
                val buffer = CharArray(4096)
                var count = reader.read(buffer)
                while (count != -1) {
                    if (output.length + count > 1024 * 1024) throw IOException("QWeather response too large")
                    output.append(buffer, 0, count)
                    count = reader.read(buffer)
                }
                output.toString()
            }
        }

        @JvmStatic fun apiLang(clockLanguage: String?): String = when (clockLanguage) { ClockPreferences.LANGUAGE_JAPANESE -> "ja"; ClockPreferences.LANGUAGE_KOREAN -> "ko"; ClockPreferences.LANGUAGE_ENGLISH -> "en"; ClockPreferences.LANGUAGE_TRADITIONAL -> "zh-hant"; else -> "zh" }
        @JvmStatic fun formatWarnings(alerts: JSONArray?): String? = formatWarnings(alerts, "zh")
        @JvmStatic fun formatWarnings(alerts: JSONArray?, lang: String): String? { if (alerts == null || alerts.length() == 0) return null; val values = ArrayList<String>(); for (index in 0 until minOf(alerts.length(), 20)) alerts.optJSONObject(index)?.let { formatWarning(it, lang)?.takeIf(String::isNotEmpty)?.let(values::add) }; return values.joinToString("\n").takeIf(String::isNotEmpty) }
        @JvmStatic fun formatWarning(alert: JSONObject): String? = formatWarning(alert, "zh")
        @JvmStatic fun formatWarning(alert: JSONObject, lang: String): String? { alert.optString("headline", "").trim().takeIf(String::isNotEmpty)?.let { return it }; val event = alert.optJSONObject("eventType")?.optString("name", "")?.trim().orEmpty(); if (event.isEmpty()) return null; val code = alert.optJSONObject("color")?.optString("code", "")?.trim().orEmpty(); if (lang == "en") return event + warningColorEnglish(code).let { if (it.isEmpty()) " Warning" else " $it Warning" }; if (lang == "ja") return event + "警報"; if (lang == "ko") return event + " 경보"; val traditional = lang == "zh-hant"; return event + warningColorChinese(code, traditional) + if (traditional) "預警" else "预警" }
        private fun warningColorEnglish(code: String): String = when (code.lowercase(Locale.US)) { "white" -> "White"; "gray" -> "Gray"; "green" -> "Green"; "blue" -> "Blue"; "yellow" -> "Yellow"; "amber" -> "Amber"; "orange" -> "Orange"; "red" -> "Red"; "purple" -> "Purple"; "black" -> "Black"; else -> code }
        private fun warningColorChinese(code: String, traditional: Boolean): String { val common = mapOf("white" to "白色", "gray" to "灰色", "amber" to "琥珀色", "orange" to "橙色", "black" to "黑色"); val simplified = mapOf("green" to "绿色", "blue" to "蓝色", "yellow" to "黄色", "red" to "红色", "purple" to "紫色"); val traditionalMap = mapOf("green" to "綠色", "blue" to "藍色", "yellow" to "黃色", "red" to "紅色", "purple" to "紫色"); val lower = code.lowercase(Locale.US); return common[lower] ?: (if (traditional) traditionalMap[lower] else simplified[lower]) ?: code }
        @JvmStatic fun formatLocation(latitude: Double, longitude: Double) = String.format(Locale.US, "%.2f,%.2f", longitude, latitude)
        private fun urlEncode(value: String) = URLEncoder.encode(value, "UTF-8")
    }
}
