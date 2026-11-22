package com.ripmaximus.aria

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Fala com a API do Gemini. A chave fica só no aparelho (SharedPreferences), nunca no código. */
object Gemini {
    private const val MODEL = "gemini-2.0-flash"

    /** Chamar sempre em thread de fundo. */
    fun ask(apiKey: String, prompt: String, useSearch: Boolean = false): String {
        if (apiKey.isBlank()) return "Cole sua chave do Google nas configurações primeiro."
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.doOutput = true

            val body = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text",
                    "Você é a Aria, assistente pessoal em português do Brasil. Responda curto e direto, em texto simples, sem markdown.")))) 
                put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                if (useSearch) put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            conn.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().readText()
            if (code !in 200..299) return "Erro $code do Google. Confere a chave e a internet."

            JSONObject(text).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
        } catch (e: Exception) {
            "Não consegui falar com o Google: ${e.message}"
        }
    }

    fun news(apiKey: String): String =
        ask(apiKey, "Me dê as 5 principais notícias de hoje no Brasil e no mundo, uma frase curta cada.", useSearch = true)
}
