package com.still.theme.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class WeatherResult(
    val tempC: Double,
    val conditionLabel: String,
    val lat: Double,
    val lon: Double,
    val cityLabel: String,
) {
    fun formatTemp(useFahrenheit: Boolean): String = if (useFahrenheit) {
        "${((tempC * 9.0 / 5.0) + 32.0).roundToInt()}°F"
    } else {
        "${tempC.roundToInt()}°C"
    }
}

data class CalendarEventInfo(
    val eventId: Long,
    val title: String,
    val startMs: Long,
    val isAllDay: Boolean,
)

data class MediaGlanceInfo(
    val title: String,
    val artist: String,
    val packageName: String,
    val isPlaying: Boolean,
)

/**
 * Privacy-minimal weather client using Open-Meteo (zero API keys, zero tracking).
 * Supports optional coarse device location with manual city search fallback.
 */
object WeatherGlanceClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    fun hasCoarseLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun getLastCoarseLocation(context: Context): Pair<Double, Double>? {
        if (!hasCoarseLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            if (loc != null) return loc.latitude to loc.longitude
        }
        return null
    }

    suspend fun geocodeCity(cityQuery: String): Result<Triple<Double, Double, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(cityQuery.trim(), "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=en&format=json"
            val req = Request.Builder().url(url).header("User-Agent", "StillLauncher/1.2").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Geocoding HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(body).jsonObject
                val first = root["results"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?: error("City not found")
                val lat = first["latitude"]?.jsonPrimitive?.doubleOrNull ?: error("Missing latitude")
                val lon = first["longitude"]?.jsonPrimitive?.doubleOrNull ?: error("Missing longitude")
                val name = first["name"]?.jsonPrimitive?.content ?: cityQuery.trim()
                val admin = first["admin1"]?.jsonPrimitive?.content
                val label = if (!admin.isNullOrBlank() && admin != name) "$name" else name
                Triple(lat, lon, label)
            }
        }
    }

    suspend fun fetchCurrentWeather(
        lat: Double,
        lon: Double,
        cityLabel: String = "",
    ): Result<WeatherResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto"
            val req = Request.Builder().url(url).header("User-Agent", "StillLauncher/1.2").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Weather HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(body).jsonObject
                val current = root["current"]?.jsonObject ?: error("Missing weather data")
                val tempC = current["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: error("Missing temperature")
                val code = current["weather_code"]?.jsonPrimitive?.intOrNull ?: 0
                WeatherResult(
                    tempC = tempC,
                    conditionLabel = wmoCodeToLabel(code),
                    lat = lat,
                    lon = lon,
                    cityLabel = cityLabel,
                )
            }
        }
    }

    internal fun wmoCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Storm"
        else -> "Calm"
    }
}

/**
 * Reads the next upcoming calendar event within 18 hours when READ_CALENDAR is granted.
 */
object CalendarGlanceProvider {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun nextUpcomingEvent(context: Context): CalendarEventInfo? = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext null
        runCatching {
            val now = System.currentTimeMillis()
            val end = now + 18L * 60L * 60L * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, now)
            ContentUris.appendId(builder, end)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
            )
            context.contentResolver.query(
                builder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(0)
                    val title = cursor.getString(1)?.trim().orEmpty()
                    val begin = cursor.getLong(2)
                    val allDay = cursor.getInt(3) == 1
                    if (title.isNotBlank()) {
                        return@withContext CalendarEventInfo(
                            eventId = eventId,
                            title = title,
                            startMs = begin,
                            isAllDay = allDay,
                        )
                    }
                }
            }
            null
        }.getOrNull()
    }
}
