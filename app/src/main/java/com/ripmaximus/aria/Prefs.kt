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
}
