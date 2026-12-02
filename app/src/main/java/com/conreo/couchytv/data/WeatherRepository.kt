package com.conreo.couchytv.data

import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class WeatherReport(
    val city: String,
    val temperatureCelsius: Double,
    val weatherCode: Int,
)

object WeatherRepository {
    fun fetch(city: String): WeatherReport? {
        val name = city.trim()
        if (name.isEmpty()) return null

        return try {
            val encodedCity = URLEncoder.encode(name, StandardCharsets.UTF_8.name())
            val geocoding = getJson(
                "https://geocoding-api.open-meteo.com/v1/search" +
                    "?name=$encodedCity&count=1&language=en&format=json"
            )
            val results = geocoding.optJSONArray("results")
            if (results == null || results.length() == 0) {
                Log.i(TAG, "No Open-Meteo location match for configured city")
                return null
            }

            val location = results.getJSONObject(0)
            val latitude = location.getDouble("latitude")
            val longitude = location.getDouble("longitude")
            val forecast = getJson(
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latitude&longitude=$longitude" +
                    "&current=temperature_2m,weather_code&temperature_unit=celsius&timezone=auto"
            )
            val current = forecast.getJSONObject("current")
            WeatherReport(
                city = location.optString("name", name),
                temperatureCelsius = current.getDouble("temperature_2m"),
                weatherCode = current.getInt("weather_code"),
            )
        } catch (error: IOException) {
            Log.w(TAG, "Open-Meteo request failed", error)
            null
        } catch (error: JSONException) {
            Log.w(TAG, "Open-Meteo response was invalid", error)
            null
        }
    }

    private fun getJson(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.requestMethod = "GET"
        return try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("Open-Meteo returned HTTP $status")
            connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use {
                JSONObject(it.readText())
            }
        } finally {
            connection.disconnect()
        }
    }

    private const val TAG = "CouchyWeather"
}
