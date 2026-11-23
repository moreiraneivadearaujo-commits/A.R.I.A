package com.ripmaximus.aria

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/** Clima grátis via Open-Meteo (sem chave). Chamar em thread de fundo. */
object Weather {
    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun desc(code: Int): String = when (code) {
        0 -> "céu limpo"
        1 -> "predominantemente limpo"
        2 -> "parcialmente nublado"
        3 -> "nublado"
        45, 48 -> "neblina"
        51, 53, 55 -> "garoa"
        56, 57 -> "garoa congelante"
        61 -> "chuva fraca"
        63 -> "chuva moderada"
        65 -> "chuva forte"
        66, 67 -> "chuva congelante"
        71, 73, 75, 77 -> "neve"
        80, 81, 82 -> "pancadas de chuva"
        85, 86 -> "pancadas de neve"
        95 -> "trovoada"
        96, 99 -> "trovoada com granizo"
        else -> "tempo indefinido"
    }

    private fun find(city: String, brazil: Boolean): JSONObject? {
        val q = URLEncoder.encode(city, "UTF-8")
        val extra = if (brazil) "&countryCode=BR" else ""
        val j = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=pt&format=json$extra"))
        val arr = j.optJSONArray("results") ?: return null
        return if (arr.length() > 0) arr.getJSONObject(0) else null
    }

    fun report(city: String, tomorrow: Boolean = false): String {
        if (city.isBlank()) return "Qual cidade? Fale \"clima em Recife\" ou defina a cidade nas configurações."
        return try {
            val p = find(city, true) ?: find(city, false) ?: return "Não achei a cidade \"$city\"."
            val name = p.optString("name", city)
            val lat = p.getDouble("latitude")
            val lon = p.getDouble("longitude")
            val w = JSONObject(
                get(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,apparent_temperature,weather_code" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                        "&timezone=auto&forecast_days=2"
                )
            )
            val d = w.getJSONObject("daily")
            val i = if (tomorrow) 1 else 0
            val min = d.getJSONArray("temperature_2m_min").getDouble(i).roundToInt()
            val max = d.getJSONArray("temperature_2m_max").getDouble(i).roundToInt()
            val rain = d.getJSONArray("precipitation_probability_max").optInt(i, 0)
            val code = d.getJSONArray("weather_code").getInt(i)
            if (tomorrow) {
                "$name, amanhã: ${desc(code)}. Mínima de $min°C, máxima de $max°C, chance de chuva de $rain%."
            } else {
                val cur = w.getJSONObject("current")
                val now = cur.getDouble("temperature_2m").roundToInt()
                val feels = cur.getDouble("apparent_temperature").roundToInt()
                "$name: agora $now°C (sensação de $feels°C), ${desc(cur.getInt("weather_code"))}. " +
                    "Hoje: mínima de $min°C, máxima de $max°C, chance de chuva de $rain%."
            }
        } catch (e: Exception) {
            "Não consegui buscar o clima: ${e.message}"
        }
    }
}
