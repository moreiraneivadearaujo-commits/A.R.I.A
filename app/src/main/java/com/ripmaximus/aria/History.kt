package com.ripmaximus.aria

import org.json.JSONArray
import org.json.JSONObject

/** Memória curta da conversa, guardada só no aparelho. Esquece sozinha depois de 8 horas. */
class History(private val prefs: Prefs) {
    private val maxPairs = 8
    private val maxAgeMs = 8L * 60 * 60 * 1000

    private fun load(): JSONArray = try {
        JSONArray(prefs.history)
    } catch (e: Exception) {
        JSONArray()
    }

    /** Pares (papel, texto) recentes, do mais antigo ao mais novo. */
    @Synchronized
    fun recent(): List<Pair<String, String>> {
        val now = System.currentTimeMillis()
        val a = load()
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (now - o.optLong("ts") > maxAgeMs) continue
            out.add(Pair(o.optString("r"), o.optString("t")))
        }
        return out
    }

    @Synchronized
    fun add(user: String, assistant: String) {
        val now = System.currentTimeMillis()
        val a = load()
        a.put(JSONObject().put("r", "user").put("t", user.take(400)).put("ts", now))
        a.put(JSONObject().put("r", "model").put("t", assistant.take(500)).put("ts", now))
        val keep = JSONArray()
        val start = maxOf(0, a.length() - maxPairs * 2)
        for (i in start until a.length()) keep.put(a.get(i))
        prefs.history = keep.toString()
    }

    @Synchronized
    fun clear() {
        prefs.history = "[]"
    }
}
