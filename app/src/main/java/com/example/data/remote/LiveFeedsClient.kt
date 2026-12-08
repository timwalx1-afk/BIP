package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.StringReader
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OpenMeteoResponse(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val current: CurrentWeatherDto? = null,
    val daily: DailyWeatherDto? = null
)

@JsonClass(generateAdapter = true)
data class CurrentWeatherDto(
    @Json(name = "temperature_2m") val temperature2m: Double = 0.0,
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int = 0,
    @Json(name = "apparent_temperature") val apparentTemperature: Double = 0.0,
    @Json(name = "weather_code") val weatherCode: Int = 0,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class DailyWeatherDto(
    @Json(name = "temperature_2m_max") val maxTemps: List<Double> = emptyList(),
    @Json(name = "temperature_2m_min") val minTemps: List<Double> = emptyList(),
    @Json(name = "weather_code") val weatherCodes: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GeocodingResponse(
    val results: List<GeocodingResultDto>? = null
)

@JsonClass(generateAdapter = true)
data class GeocodingResultDto(
    val name: String = "",
    val country: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m",
        @Query("daily") daily: String = "weather_code,temperature_2m_max,temperature_2m_min",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoResponse
}

interface OpenMeteoGeoApi {
    @GET("v1/search")
    suspend fun searchCity(
        @Query("name") name: String,
        @Query("count") count: Int = 1,
        @Query("language") language: String = "en",
        @Query("format") format: String = "json"
    ): GeocodingResponse
}

data class WeatherReport(
    val locationLabel: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPercent: Int,
    val windKmh: Double,
    val condition: String,
    val highC: Double?,
    val lowC: Double?
)

data class NewsHeadline(
    val title: String,
    val summary: String,
    val link: String,
    val source: String
)

class LiveFeedsClient {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val forecastApi: OpenMeteoForecastApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoForecastApi::class.java)

    private val geoApi: OpenMeteoGeoApi = Retrofit.Builder()
        .baseUrl("https://geocoding-api.open-meteo.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoGeoApi::class.java)

    suspend fun fetchWeather(
        cityQuery: String?,
        fallbackLat: Double?,
        fallbackLon: Double?,
        fallbackLabel: String?
    ): Result<WeatherReport> = withContext(Dispatchers.IO) {
        try {
            val target = if (!cityQuery.isNullOrBlank()) {
                val geo = geoApi.searchCity(cityQuery.trim())
                val first = geo.results?.firstOrNull()
                    ?: return@withContext Result.failure(IllegalStateException("Could not find location \"$cityQuery\"."))
                Triple(
                    first.latitude,
                    first.longitude,
                    listOfNotNull(first.name, first.country).joinToString(", ")
                )
            } else if (fallbackLat != null && fallbackLon != null) {
                Triple(fallbackLat, fallbackLon, fallbackLabel ?: "Current Location")
            } else {
                // Default reference city only when device location permission is not granted and no city was specified
                Triple(37.7749, -122.4194, "San Francisco (grant location for local weather)")
            }

            val resp = forecastApi.getForecast(target.first, target.second)
            val current = resp.current
                ?: return@withContext Result.failure(IllegalStateException("Weather service returned no current conditions."))
            Result.success(
                WeatherReport(
                    locationLabel = target.third,
                    temperatureC = current.temperature2m,
                    feelsLikeC = current.apparentTemperature,
                    humidityPercent = current.relativeHumidity2m,
                    windKmh = current.windSpeed10m,
                    condition = wmoCodeToLabel(current.weatherCode),
                    highC = resp.daily?.maxTemps?.firstOrNull(),
                    lowC = resp.daily?.minTemps?.firstOrNull()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchLiveNews(topic: String?): Result<List<NewsHeadline>> = withContext(Dispatchers.IO) {
        try {
            val normalized = topic.orEmpty().lowercase()
            val (feedUrl, sourceLabel) = when {
                "tech" in normalized || "ai" in normalized || "software" in normalized ->
                    "https://feeds.bbci.co.uk/news/technology/rss.xml" to "BBC Technology"
                "science" in normalized || "space" in normalized ->
                    "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml" to "BBC Science"
                "business" in normalized || "finance" in normalized || "market" in normalized ->
                    "https://feeds.bbci.co.uk/news/business/rss.xml" to "BBC Business"
                else ->
                    "https://feeds.bbci.co.uk/news/world/rss.xml" to "BBC World News"
            }

            val req = Request.Builder()
                .url(feedUrl)
                .header("User-Agent", "BIP-Android-Assistant/1.0")
                .build()

            val xml = okHttp.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("News feed HTTP ${response.code}"))
                }
                response.body?.string().orEmpty()
            }

            if (xml.isBlank()) {
                return@withContext Result.failure(IllegalStateException("News feed returned empty body."))
            }

            val items = parseRss(xml, sourceLabel)
            Result.success(items.take(6))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRss(xml: String, sourceLabel: String): List<NewsHeadline> {
        val list = mutableListOf<NewsHeadline>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var insideItem = false
        var currentTag = ""
        var title = ""
        var description = ""
        var link = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    if (currentTag.equals("item", ignoreCase = true)) {
                        insideItem = true
                        title = ""
                        description = ""
                        link = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideItem) {
                        val text = parser.text.orEmpty().trim()
                        when {
                            currentTag.equals("title", ignoreCase = true) -> title += text
                            currentTag.equals("description", ignoreCase = true) -> description += text
                            currentTag.equals("link", ignoreCase = true) -> link += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true) && insideItem) {
                        if (title.isNotBlank()) {
                            list.add(
                                NewsHeadline(
                                    title = title.trim(),
                                    summary = description.replace(Regex("<[^>]*>"), "").trim(),
                                    link = link.trim(),
                                    source = sourceLabel
                                )
                            )
                        }
                        insideItem = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return list
    }

    companion object {
        fun wmoCodeToLabel(code: Int): String = when (code) {
            0 -> "Clear sky"
            1, 2, 3 -> "Partly cloudy"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Drizzle"
            61, 63, 65 -> "Rain"
            71, 73, 75 -> "Snow"
            80, 81, 82 -> "Rain showers"
            95, 96, 99 -> "Thunderstorm"
            else -> "Variable conditions"
        }
    }
}
