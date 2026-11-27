package com.ripmaximus.aria

import java.net.HttpURLConnection
import java.net.URL

/** Checagens reais usadas na tela de carregamento. Chamar em thread de fundo. */
object Status {
    fun internet(): Boolean = try {
        val c = URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection
        c.connectTimeout = 4000
        c.readTimeout = 4000
        c.responseCode in 200..399
    } catch (e: Exception) {
        false
    }

    /** 1 = chave válida, 2 = inválida, 3 = sem resposta. */
    fun key(apiKey: String): Int = try {
        val c = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1")
            .openConnection() as HttpURLConnection
        c.setRequestProperty("x-goog-api-key", apiKey)
        c.connectTimeout = 5000
        c.readTimeout = 5000
        when (c.responseCode) {
            200 -> 1
            400, 401, 403 -> 2
            else -> 3
        }
    } catch (e: Exception) {
        3
    }
}
