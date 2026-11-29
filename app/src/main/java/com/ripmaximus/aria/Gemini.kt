package com.ripmaximus.aria

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Fala com a API do Gemini. A chave fica só no aparelho, nunca no código. Tenta vários modelos em ordem. */
object Gemini {
    // o modelo "lite" é o mais rápido, por isso vai primeiro
    private val MODELS = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")

    private const val SYSTEM =
        "Você é a Aria, assistente pessoal em português do Brasil. Responda curto e direto, em no máximo 3 frases, " +
            "a menos que peçam detalhes. Texto simples, sem markdown. Use o contexto da conversa."

    private fun contentsOf(history: List<Pair<String, String>>, text: String): JSONArray {
        val arr = JSONArray()
        for ((role, t) in history) {
            arr.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", t))))
        }
        arr.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        return arr
    }

    /** Chamar sempre em thread de fundo. */
    fun ask(apiKey: String, prompt: String, useSearch: Boolean = false): String =
        send(apiKey, contentsOf(emptyList(), prompt), useSearch)

    /** Pergunta usando a memória curta da conversa. */
    fun chat(apiKey: String, history: List<Pair<String, String>>, text: String): String =
        send(apiKey, contentsOf(history, text), false)

    private fun send(apiKey: String, contents: JSONArray, useSearch: Boolean): String {
        if (apiKey.isBlank()) return "Cole sua chave do Google nas configurações primeiro."
        val errs = mutableListOf<String>()
        for (m in MODELS) {
            val (code, text) = call(apiKey, m, contents, useSearch)
            if (code in 200..299) return text
            if (code == -1) { errs.add(text); continue }
            if (text.contains("API key not valid")) return "Chave inválida. Confere se colou ela inteira."
            errs.add("Erro $code ($m)")
        }
        return errs.joinToString("\n")
    }

    /** Notícias: manchetes reais do Google Notícias; se falhar, pede pro Gemini com busca. */
    fun news(apiKey: String): String {
        val rss = rssNews()
        if (rss.isNotBlank()) return rss
        return ask(apiKey, "Me dê as 5 principais notícias de hoje no Brasil e no mundo, uma frase curta cada.", useSearch = true)
    }

    private fun rssNews(): String {
        return try {
            val conn = URL("https://news.google.com/rss?hl=pt-BR&gl=BR&ceid=BR:pt-419")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            val xml = conn.inputStream.bufferedReader().readText()
            val titles = Regex("<item>.*?<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
                .findAll(xml)
                .map {
                    it.groupValues[1]
                        .replace("<![CDATA[", "").replace("]]>", "")
                        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                        .trim()
                }
                .take(7).toList()
            titles.mapIndexed { i, t -> "${i + 1}. $t" }.joinToString("\n\n")
        } catch (e: Exception) {
            ""
        }
    }

    private fun call(apiKey: String, model: String, contents: JSONArray, useSearch: Boolean): Pair<Int, String> {
        return try {
            val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.connectTimeout = 8000
            conn.readTimeout = 14000 // se um modelo travar, passa logo pro próximo
            conn.doOutput = true

            val body = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
                put("contents", contents)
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
