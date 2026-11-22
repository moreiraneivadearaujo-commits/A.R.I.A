package com.ripmaximus.aria

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Fala com a API do Gemini. A chave fica só no aparelho, nunca no código. Tenta vários modelos em ordem. */
object Gemini {
    private val MODELS = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash")

    /** Chamar sempre em thread de fundo. */
    fun ask(apiKey: String, prompt: String, useSearch: Boolean = false): String {
        if (apiKey.isBlank()) return "Cole sua chave do Google nas configurações primeiro."
        var last = ""
        for (m in MODELS) {
            val (code, text) = call(apiKey, m, prompt, useSearch)
            if (code in 200..299) return text
            if (code == -1) { last = text; continue }
            if (text.contains("API key not valid")) return "Chave inválida. Confere se colou ela inteira."
            last = "Erro $code do Google (modelo $m)."
        }
        return last
    }

    fun news(apiKey: String): String =
        ask(apiKey, "Me dê as 5 principais notícias de hoje no Brasil e no mundo, uma frase curta cada.", useSearch = true)

    private fun call(apiKey: String, model: String, prompt: String, useSearch: Boolean): Pair<Int, String> {
        return try {
            val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.connectTimeout = 15000
            conn.readTimeout = 40000
            conn.doOutput = true

            val body = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text",
                    "Você é a Aria, assistente pessoal em português do Brasil. Responda curto e direto, em texto simples, sem markdown."))))
                put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                if (useSearch) put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            conn.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().readText()
            if (code !in 200..299) return Pair(code, raw)

            val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text", ""))
            Pair(code, sb.toString().trim())
        } catch (e: Exception) {
            Pair(-1, "Não consegui falar com o Google: ${e.message}")
        }
    }
}
