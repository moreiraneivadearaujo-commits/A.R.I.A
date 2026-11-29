package com.ripmaximus.aria

import android.content.Context
import android.media.MediaPlayer
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Fala em voz alta com ElevenLabs ou Fish Audio. As chaves ficam só no aparelho.
 * O texto é dividido em pedaços: o primeiro é curto e já começa a tocar enquanto os outros ainda são gerados.
 */
object Voice {
    @Volatile private var token = 0
    @Volatile private var active = false
    @Volatile private var player: MediaPlayer? = null
    @Volatile private var latch: CountDownLatch? = null
    private val pool = Executors.newFixedThreadPool(2)

    /** Para na hora e cancela qualquer fala ainda sendo gerada. Devolve true se tinha algo falando. */
    fun stop(): Boolean {
        val was = active || player != null
        token++
        active = false
        latch?.countDown()
        val p = player
        player = null
        if (p != null) {
            try { if (p.isPlaying) p.stop() } catch (e: Exception) { }
            try { p.release() } catch (e: Exception) { }
        }
        return was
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

    /** Frases agrupadas em pedaços; o primeiro é curto pra começar a falar mais rápido. */
    private fun split(t: String): List<String> {
        val out = mutableListOf<String>()
        var cur = StringBuilder()
        for (s in Regex("(?<=[.!?…])\\s+").split(t)) {
            val limit = if (out.isEmpty()) 140 else 260
            if (cur.isNotEmpty() && cur.length + s.length + 1 > limit) {
                out.add(cur.toString())
                cur = StringBuilder()
            }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(s)
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    /** onStart: a primeira parte começou a tocar. onDone: terminou de falar. onError: algo deu errado. */
    fun speak(
        ctx: Context,
        prefs: Prefs,
        text: String,
        onStart: () -> Unit = {},
        onDone: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        val provider = prefs.voiceProvider
        val key = prefs.voiceKey(provider)
        val voice = prefs.voiceId(provider)
        val say = clean(text)
        if (say.isBlank()) { onStart(); onDone(); return }
        if (key.isBlank() || voice.isBlank()) {
            onError("Falta a chave ou o ID da voz nas configurações.")
            return
        }
        stop()
        val my = ++token
        active = true
        val futures = split(say).map { c ->
            pool.submit(Callable { if (provider == "fish") fish(key, voice, c) else eleven(key, voice, c) })
        }
        thread {
            try {
                var started = false
                for ((i, f) in futures.withIndex()) {
                    if (my != token) { futures.forEach { it.cancel(true) }; return@thread }
                    val audio = f.get()
                    if (my != token) return@thread
                    val file = File(ctx.cacheDir, "aria_voice_${my}_$i.mp3")
                    file.writeBytes(audio)
                    val done = CountDownLatch(1)
                    latch = done
                    val mp = MediaPlayer()
                    mp.setDataSource(file.absolutePath)
                    mp.setOnCompletionListener { m ->
                        try { m.release() } catch (e: Exception) { }
                        if (player === m) player = null
                        file.delete()
                        done.countDown()
                    }
                    mp.setOnErrorListener { m, _, _ ->
                        try { m.release() } catch (e: Exception) { }
                        if (player === m) player = null
                        file.delete()
                        done.countDown()
                        true
                    }
                    mp.prepare()
                    if (my != token) { mp.release(); file.delete(); return@thread }
                    player = mp
                    mp.start()
                    if (!started) { started = true; onStart() }
                    done.await(90, TimeUnit.SECONDS)
                }
                if (my == token) onDone()
            } catch (e: Exception) {
                if (my == token) onError((e.cause ?: e).message ?: "erro desconhecido")
            } finally {
                if (my == token) active = false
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
