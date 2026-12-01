package com.example.platform

import com.example.model.WeatherInfo
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class GeocodingResponse(
    val results: List<GeoCity>? = null
)

data class GeoCity(
    val name: String,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double
)

data class ForecastResponse(
    val current: CurrentWeatherDto? = null
)

data class CurrentWeatherDto(
    @Json(name = "temperature_2m") val temperature2m: Double,
    @Json(name = "apparent_temperature") val apparentTemperature: Double,
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double,
    @Json(name = "weather_code") val weatherCode: Int
)

interface OpenMeteoGeocodingApi {
    @GET("v1/search")
    suspend fun searchCity(
        @Query("name") name: String,
        @Query("count") count: Int = 1
    ): GeocodingResponse
}

interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getCurrentWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
    ): ForecastResponse
}

class WeatherService {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val geoApi: OpenMeteoGeocodingApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://geocoding-api.open-meteo.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoGeocodingApi::class.java)
    }

    private val forecastApi: OpenMeteoForecastApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoForecastApi::class.java)
    }

    suspend fun fetchWeatherForCity(cityQuery: String): Result<WeatherInfo> {
        return try {
            val cleanCity = cityQuery.trim().ifBlank { "New Delhi" }
            val geo = geoApi.searchCity(cleanCity).results?.firstOrNull()
                ?: return Result.failure(IllegalArgumentException("City \"$cleanCity\" not found."))
            val forecast = forecastApi.getCurrentWeather(geo.latitude, geo.longitude).current
                ?: return Result.failure(IllegalStateException("Weather data unavailable."))

            val displayCity = listOfNotNull(geo.name, geo.country).joinToString(", ")
            Result.success(
                WeatherInfo(
                    city = displayCity,
                    temperatureC = forecast.temperature2m,
                    feelsLikeC = forecast.apparentTemperature,
                    windKmh = forecast.windSpeed10m,
                    humidityPercent = forecast.relativeHumidity2m,
                    condition = weatherCodeToLabel(forecast.weatherCode)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun weatherCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2, 3 -> "Partly Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Variable Conditions"
    }
}
