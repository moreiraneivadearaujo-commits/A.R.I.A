package com.ripmaximus.aria

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/** A Aria em segundo plano: notificação fixa. "Falar" abre uma conversa por voz, como o modo voz do ChatGPT. */
class AriaService : Service() {

    companion object {
        const val ACTION_LISTEN = "aria.listen"
        const val ACTION_STOP = "aria.stop"
        private const val CHANNEL = "aria"

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, AriaService::class.java))
        }
    }

    private lateinit var prefs: Prefs
    private lateinit var orchestrator: Orchestrator
    private val ui = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var session = false // conversa ativa: depois de responder, volta a ouvir

    private val byeRe = Regex("^(?:tchau|at[eé] mais|encerrar|encerra|chega de conversa|obrigad[oa]|era s[oó] isso)[.!]?$")
    private val stopTalkRe = Regex("^(?:(?:par\\w*|cal\\w*)\\s+(?:de\\s+)?(?:fal\\w*|a\\s+boca)|chega|sil[eê]ncio)[.!]?$")

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        orchestrator = Orchestrator(this, RuleBrain(), Memory(this), prefs)
        val ch = NotificationChannel(CHANNEL, "Aria", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(1, notification())
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_LISTEN -> { session = true; startListening() }
        }
        return START_STICKY
    }

    private fun pending(action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            this, code, Intent(this, AriaService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun notification(text: String = "Toque em Falar para conversar"): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Aria")
            .setContentText(text.take(100))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "Falar", pending(ACTION_LISTEN, 1))
            .addAction(0, "Desligar", pending(ACTION_STOP, 2))
            .build()
    }

    private fun show(text: String) {
        ui.post {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(1, notification(text))
        }
    }

    private fun listenSoon() {
        ui.postDelayed({ startListening() }, 500)
    }

    private fun startListening() {
        ui.post {
            try {
                listenNow()
            } catch (t: Throwable) {
                session = false
                show("Não consegui abrir o microfone: " + t.javaClass.simpleName + " " + (t.message ?: ""))
            }
        }
    }

    private fun listenNow() {
        run {
            show("Abrindo o microfone...")
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                session = false
                show("Abra a Aria e dê a permissão do microfone.")
                return@run
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                session = false
                show("Reconhecimento de voz indisponível neste aparelho.")
                return@run
            }
            Voice.stop()
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) { listening = true; show("Ouvindo...") }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rms: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() { listening = false }
                    override fun onError(e: Int) {
                        listening = false
                        session = false
                        show(errorText(e))
                    }
                    override fun onPartialResults(p: Bundle?) {}
                    override fun onEvent(t: Int, p: Bundle?) {}
                    override fun onResults(r: Bundle?) {
                        listening = false
                        val text = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (text.isNullOrBlank()) {
                            session = false
                            show("Toque em Falar para conversar")
                        } else {
                            process(text)
                        }
                    }
                })
            }
            recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            })
        }
    }

    private fun errorText(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "Não ouvi nada (erro 6). Se você falou, o Android pode estar bloqueando o microfone em segundo plano."
        SpeechRecognizer.ERROR_NO_MATCH -> "Não entendi (erro 7). Toque em Falar e tente de novo."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Sem permissão do microfone (erro 9)."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Reconhecedor ocupado (erro 8). Tente de novo."
        SpeechRecognizer.ERROR_AUDIO -> "Erro de áudio (erro 3)."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Sem internet pra reconhecer a voz (erro $code)."
        else -> "Erro $code ao ouvir."
    }

    private fun process(text: String) {
        val low = text.trim().lowercase()
        if (byeRe.containsMatchIn(low)) {
            session = false
            Voice.stop()
            show("Até mais! Toque em Falar para conversar.")
            return
        }
        if (stopTalkRe.containsMatchIn(low)) {
            Voice.stop()
            show("Parei.")
            if (session) listenSoon()
            return
        }
        show("Você: $text\nPensando...")
        orchestrator.handle(text) { result ->
            val waiting = orchestrator.awaitingMessage()
            val again = waiting || session
            var shown = false
            val showNow: () -> Unit = {
                if (!shown) {
                    shown = true
                    show(result)
                }
            }
            if (prefs.voiceEnabled && !waiting) {
                // o texto aparece na mesma hora em que a voz começa
                ui.postDelayed({ showNow() }, 6000)
                Voice.speak(
                    this, prefs, result,
                    onStart = { ui.post { showNow() } },
                    onDone = { if (again) listenSoon() }
                ) { err ->
                    ui.post {
                        shown = true
                        show(result + "\n\n[voz] " + err)
                    }
                    if (again) listenSoon()
                }
            } else {
                showNow()
                if (again) listenSoon()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        recognizer?.destroy()
        Voice.stop()
    }
}
