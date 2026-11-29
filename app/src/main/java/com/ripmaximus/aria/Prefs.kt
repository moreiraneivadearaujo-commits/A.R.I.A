package com.ripmaximus.aria

import android.content.Context

/** Configurações guardadas só no aparelho. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("aria", Context.MODE_PRIVATE)
    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) { sp.edit().putString("apiKey", v.trim()).apply() }
    var musicUri: String
        get() = sp.getString("musicUri", "") ?: ""
        set(v) { sp.edit().putString("musicUri", v).apply() }
    var musicEnabled: Boolean
        get() = sp.getBoolean("musicEnabled", true)
        set(v) { sp.edit().putBoolean("musicEnabled", v).apply() }
    var lastNewsDay: String
        get() = sp.getString("lastNewsDay", "") ?: ""
        set(v) { sp.edit().putString("lastNewsDay", v).apply() }
    var voiceEnabled: Boolean
        get() = sp.getBoolean("voiceEnabled", false)
        set(v) { sp.edit().putBoolean("voiceEnabled", v).apply() }
    var voiceProvider: String
        get() = sp.getString("voiceProvider", "eleven") ?: "eleven"
        set(v) { sp.edit().putString("voiceProvider", v).apply() }
    var loadSoundUri: String
        get() = sp.getString("loadSoundUri", "") ?: ""
        set(v) { sp.edit().putString("loadSoundUri", v).apply() }
    var lastBriefDay: String
        get() = sp.getString("lastBriefDay", "") ?: ""
        set(v) { sp.edit().putString("lastBriefDay", v).apply() }
    var history: String
        get() = sp.getString("history", "[]") ?: "[]"
        set(v) { sp.edit().putString("history", v).apply() }
    var city: String
        get() = sp.getString("city", "") ?: ""
        set(v) { sp.edit().putString("city", v.trim()).apply() }
    fun voiceKey(p: String): String = sp.getString("voiceKey_$p", "") ?: ""
    fun voiceId(p: String): String = sp.getString("voiceId_$p", "") ?: ""
    fun setVoice(p: String, key: String, id: String) {
        sp.edit().putString("voiceKey_$p", key.trim()).putString("voiceId_$p", id.trim()).apply()
    }
}
