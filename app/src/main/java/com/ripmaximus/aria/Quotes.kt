package com.ripmaximus.aria

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Cotações (dólar, euro, bitcoin) pela AwesomeAPI. Chamar em thread de fundo. */
object Quotes {
    private fun fmt(v: Double, dec: Int = 2): String =
        String.format(Locale("pt", "BR"), "%,." + dec + "f", v)

    fun report(): String {
        return try {
            val c = URL("https://economia.awesomeapi.com.br/json/last/USD-BRL,EUR-BRL,BTC-BRL")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            val code = c.responseCode
            if (code !in 200..299) return "Não consegui buscar as cotações (erro $code)."
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })

            fun line(key: String, name: String, dec: Int): String {
                val o = j.optJSONObject(key) ?: return ""
                val bid = o.optString("bid").toDoubleOrNull() ?: return ""
                val pct = o.optString("pctChange").toDoubleOrNull()
                val trend = when {
                    pct == null -> ""
                    pct > 0 -> ", subiu " + fmt(pct) + "%"
                    pct < 0 -> ", caiu " + fmt(-pct) + "%"
                    else -> ""
                }
                return name + " R$ " + fmt(bid, dec) + trend
            }

            val parts = listOf(
                line("USDBRL", "Dólar", 2),
                line("EURBRL", "Euro", 2),
                line("BTCBRL", "Bitcoin", 0)
            ).filter { it.isNotBlank() }
            if (parts.isEmpty()) "Não consegui ler as cotações." else parts.joinToString(". ") + "."
        } catch (e: Exception) {
            "Não consegui buscar as cotações: ${e.message}"
        }
    }
}
