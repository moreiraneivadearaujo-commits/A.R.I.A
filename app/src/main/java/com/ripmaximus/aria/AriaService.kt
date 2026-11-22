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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

/** A Aria em segundo plano: notificação fixa, bolinha flutuante opcional e escuta por voz. */
class AriaService : Service() {

    companion object {
        const val ACTION_REFRESH = "aria.refresh"
        const val ACTION_LISTEN = "aria.listen"
        const val ACTION_STOP = "aria.stop"
        private const val CHANNEL = "aria"

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, AriaService::class.java))
        }

        fun refresh(ctx: Context) {
            ContextCompat.startForegroundService(
                ctx, Intent(ctx, AriaService::class.java).setAction(ACTION_REFRESH)
            )
        }
    }

    private lateinit var prefs: Prefs
    private lateinit var orchestrator: Orchestrator
    private val ui = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var bubble: ImageView? = null
    private var panel: TextView? = null
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val hideRunnable = Runnable { hidePanel() }
    private val stopTalkRe = Regex("^(?:(?:par\\w*|cal\\w*)\\s+(?:de\\s+)?(?:fal\\w*|a\\s+boca)|chega|sil[eê]ncio)[.!]?$")

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        orchestrator = Orchestrator(this, RuleBrain(), Memory(this), prefs)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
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
            ACTION_LISTEN -> startListening()
        }
        refreshBubble()
        return START_STICKY
    }

    private fun pending(action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            this, code, Intent(this, AriaService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Aria ativa")
            .setContentText("Toque em Falar para dar um comando")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Falar", pending(ACTION_LISTEN, 1))
            .addAction(0, "Desligar", pending(ACTION_STOP, 2))
            .build()
    }

    // ---------- bolinha ----------
    private fun refreshBubble() {
        ui.post { if (prefs.bubbleEnabled && Settings.canDrawOverlays(this)) showBubble() else hideBubble() }
    }

    private fun showBubble() {
        if (bubble != null) return
        val size = (56 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 16; y = 500 }

        val iv = ImageView(this).apply {
            setImageResource(R.drawable.aria_icone)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(8, 5, 16)) }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            alpha = 0.9f
        }
        iv.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0
            var sy = 0
            var tx = 0f
            var ty = 0f
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 12 || abs(dy) > 12) moved = true
                        if (moved) { lp.x = sx + dx; lp.y = sy + dy; wm?.updateViewLayout(v, lp) }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) toggleListening()
                }
                return true
            }
        })
        try { wm?.addView(iv, lp); bubble = iv } catch (e: Exception) { bubble = null }
    }

    private fun hideBubble() {
        bubble?.let { try { wm?.removeView(it) } catch (e: Exception) { } }
        bubble = null
    }

    private fun bubbleListening(on: Boolean) {
        ui.post {
            bubble?.animate()?.scaleX(if (on) 1.25f else 1f)?.scaleY(if (on) 1.25f else 1f)?.start()
            bubble?.alpha = if (on) 1f else 0.9f
        }
    }

    // ---------- balão de resposta ----------
    private fun showResult(msg: String) {
        ui.post {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, msg.take(300), Toast.LENGTH_LONG).show()
                return@post
            }
            hidePanel()
            val width = (resources.displayMetrics.widthPixels * 0.9f).toInt()
            val lp = WindowManager.LayoutParams(
                width, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 160 }
            val tv = TextView(this).apply {
                text = msg
                setTextColor(Color.WHITE)
                textSize = 15f
                setPadding(40, 28, 40, 28)
                background = GradientDrawable().apply {
                    setColor(Color.argb(235, 30, 14, 60))
                    cornerRadius = 36f
                    setStroke(3, Color.rgb(176, 96, 255))
                }
                setOnClickListener { hidePanel() }
            }
            try {
                wm?.addView(tv, lp)
                panel = tv
                ui.postDelayed(hideRunnable, (4000L + msg.length * 50L).coerceAtMost(15000L))
            } catch (e: Exception) { panel = null }
        }
    }

    private fun hidePanel() {
        ui.removeCallbacks(hideRunnable)
        panel?.let { try { wm?.removeView(it) } catch (e: Exception) { } }
        panel = null
    }

    // ---------- escuta ----------
    private fun toggleListening() {
        if (listening) recognizer?.stopListening() else startListening()
    }

    private fun startListening() {
        ui.post {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                showResult("Abra a Aria e dê a permissão do microfone.")
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                showResult("Reconhecimento de voz indisponível neste aparelho.")
                return@post
            }
            Voice.stop()
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) { listening = true; bubbleListening(true) }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rms: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() { listening = false }
                    override fun onError(e: Int) {
                        listening = false; bubbleListening(false)
                        showResult("Não entendi. Toque e fale de novo.")
                    }
                    override fun onPartialResults(p: Bundle?) {}
                    override fun onEvent(t: Int, p: Bundle?) {}
                    override fun onResults(r: Bundle?) {
                        listening = false
                        bubbleListening(false)
                        val text = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!text.isNullOrBlank()) process(text)
                    }
                })
            }
            recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            })
        }
    }

    private fun process(text: String) {
        if (stopTalkRe.containsMatchIn(text.trim().lowercase())) {
            Voice.stop()
            showResult("Parei.")
            return
        }
        showResult("> $text")
        orchestrator.handle(text) { result ->
            showResult(result)
            if (orchestrator.awaitingMessage()) {
                ui.postDelayed({ startListening() }, 500)
            } else if (prefs.voiceEnabled) {
                Voice.speak(this, prefs, result) { err -> showResult("[voz] $err") }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        hideBubble()
        hidePanel()
        recognizer?.destroy()
    }
}
