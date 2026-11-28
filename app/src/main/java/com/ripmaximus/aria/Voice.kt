package com.ripmaximus.aria

import android.content.Context
import android.media.MediaPlayer
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Fala em voz alta com ElevenLabs ou Fish Audio. As chaves ficam só no aparelho. */
object Voice {
    @Volatile private var token = 0
    @Volatile private var player: MediaPlayer? = null

    /** Para na hora e cancela qualquer fala ainda sendo gerada. Devolve true se tinha algo falando. */
    fun stop(): Boolean {
        token++
        val p = player ?: return false
        player = null
        try { if (p.isPlaying) p.stop() } catch (e: Exception) { }
        try { p.release() } catch (e: Exception) { }
        return true
    }

    private fun clean(raw: String): String {
        var t = raw.replace(Regex("https?://\\S+"), "")
            .replace(Regex("[*#_>\\[\\]`]"), "")
            .replace(Regex("\\s+"), " ").trim()
        if (t.length > 1500) {
            val cut = t.substring(0, 1500)
            val end = maxOf(cut.lastIndexOf(". "), cut.lastIndexOf("! "), cut.lastIndexOf("? "))
            t = if (end > 500) cut.substring(0, end + 1) else cut
        }
        return t
    }

    /** onDone é chamado quando a fala termina; onError, se algo der errado. */
    fun speak(ctx: Context, prefs: Prefs, text: String, onDone: () -> Unit = {}, onError: (String) -> Unit) {
        val provider = prefs.voiceProvider
        val key = prefs.voiceKey(provider)
        val voice = prefs.voiceId(provider)
        val say = clean(text)
        if (say.isBlank()) { onDone(); return }
        if (key.isBlank() || voice.isBlank()) {
            onError("Falta a chave ou o ID da voz nas configurações.")
            return
        }
        stop()
        val my = ++token
        thread {
            try {
                val audio = if (provider == "fish") fish(key, voice, say) else eleven(key, voice, say)
                if (my != token) return@thread
                val f = File(ctx.cacheDir, "aria_voice_$my.mp3")
                f.writeBytes(audio)
                if (my != token) { f.delete(); return@thread }
                val mp = MediaPlayer()
                mp.setDataSource(f.absolutePath)
                mp.setOnCompletionListener { m ->
                    try { m.release() } catch (e: Exception) { }
                    if (player === m) player = null
                    f.delete()
                    onDone()
                }
                mp.prepare()
                player = mp
                mp.start()
            } catch (e: Exception) {
                onError(e.message ?: "erro desconhecido")
            }
        }
    }

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        for ((k, v) in headers) conn.setRequestProperty(k, v)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = try { conn.errorStream?.bufferedReader()?.readText().orEmpty() } catch (e: Exception) { "" }
            throw RuntimeException("erro $code" + (if (err.isNotBlank()) ": " + err.take(120) else ""))
        }
        return conn.inputStream.use { it.readBytes() }
    }

    private fun eleven(key: String, voice: String, text: String): ByteArray = post(
        "https://api.elevenlabs.io/v1/text-to-speech/$voice?output_format=mp3_44100_128",
        mapOf("xi-api-key" to key),
        JSONObject().put("text", text).put("model_id", "eleven_flash_v2_5")
    )

    private fun fish(key: String, voice: String, text: String): ByteArray = post(
        "https://api.fish.audio/v1/tts",
        mapOf("Authorization" to "Bearer $key", "model" to "s2.1-pro"),
        JSONObject().put("text", text).put("reference_id", voice).put("format", "mp3")
    )
}
