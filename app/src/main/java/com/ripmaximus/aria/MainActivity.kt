package com.ripmaximus.aria

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private val purple = Color.rgb(176, 96, 255)
    private lateinit var prefs: Prefs
    private lateinit var orchestrator: Orchestrator
    private lateinit var orb: AriaOrbView
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var mic: Button
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var player: MediaPlayer? = null
    private var loadPlayer: MediaPlayer? = null
    private lateinit var splash: SplashView
    private var splashDone = false

    // "para a música", "para de falar", "cala a boca", "silêncio", "chega"...
    private val stopRegex = Regex(
        "^(?:agora\\s+|por favor\\s+)?(?:" +
            "(?:par\\w*|desliga\\w*|cort\\w*|tir\\w*|mut\\w*)\\s+(?:a\\s+|o\\s+)?(?:m[uú]sica|som)" +
            "|(?:par\\w*|cal\\w*)\\s+(?:de\\s+)?(?:fal\\w*|a\\s+boca)" +
            "|chega|sil[eê]ncio|cala\\s+a\\s+boca" +
            ")(?:\\s+por favor)?[.!]?$"
    )

    private val pickMusic = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.musicUri = uri.toString()
            show("Música de abertura salva.")
        }
    }

    private val pickLoadSound = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.loadSoundUri = uri.toString()
            show("Som de carregamento salvo.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        orchestrator = Orchestrator(this, RuleBrain(), Memory(this), prefs)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(8, 5, 16)) }
        root.addView(buildMain())

        splash = SplashView(this)
        splash.onDone = { finishSplash(root) }
        root.addView(splash)
        setContentView(root)
        playLoadSound()
        runChecks()
    }

    /** Só depois de carregar: música de abertura, segundo plano e notícias. */
    private fun finishSplash(root: FrameLayout) {
        splashDone = true
        stopLoadSound()
        splash.animate().alpha(0f).setDuration(450).withEndAction { root.removeView(splash) }.start()
        playIntroMusic()
        startAriaService()
    }

    /** Checagens reais mostradas na tela de carregamento. */
    private fun runChecks() {
        if (hasMic()) splash.report(0, "OK", true)
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 3)
        val acc = AriaAccessibilityService.instance != null
        splash.report(3, if (acc) "ATIVA" else "DESLIGADA", acc)
        val key = prefs.apiKey
        thread {
            val net = Status.internet()
            splash.report(1, if (net) "OK" else "SEM CONEXÃO", net)
            when {
                key.isBlank() -> splash.report(2, "AUSENTE", false)
                !net -> splash.report(2, "SEM INTERNET", false)
                else -> when (Status.key(key)) {
                    1 -> splash.report(2, "OK", true)
                    2 -> splash.report(2, "INVÁLIDA", false)
                    else -> splash.report(2, "SEM RESPOSTA", false)
                }
            }
        }
    }

    /** Toca o arquivo de som que você escolheu nas configurações (pode ser o próprio vídeo). */
    private fun playLoadSound() {
        val u = prefs.loadSoundUri
        if (u.isBlank()) return
        try {
            loadPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, Uri.parse(u))
                setOnCompletionListener { mp -> mp.release(); if (loadPlayer === mp) loadPlayer = null }
                prepare()
                start()
            }
        } catch (e: Exception) { loadPlayer = null }
    }

    private fun stopLoadSound() {
        val p = loadPlayer ?: return
        loadPlayer = null
        try { if (p.isPlaying) p.stop() } catch (e: Exception) { }
        try { p.release() } catch (e: Exception) { }
    }

    private fun hasMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Liga o segundo plano: notificação fixa com o botão "Falar". */
    private fun startAriaService() {
        if (!hasMic()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4)
        }
        AriaService.start(this)
    }

    private fun buildMain(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(40, 90, 40, 40)
        }

        val top = FrameLayout(this)
        val logo = TextView(this).apply {
            text = "A.R.I.A"
            setTextColor(purple)
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(16f, 0f, 0f, purple)
            letterSpacing = 0.15f
        }
        val cfg = TextView(this).apply {
            text = "⚙"
            setTextColor(purple)
            textSize = 24f
            setOnClickListener { showSettings() }
        }
        top.addView(logo, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))
        top.addView(cfg, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL))
        col.addView(top, LinearLayout.LayoutParams(-1, -2))

        orb = AriaOrbView(this)
        col.addView(orb, LinearLayout.LayoutParams(-1, 0, 1.1f))

        status = TextView(this).apply {
            text = "TOQUE NO MICROFONE"
            setTextColor(Color.argb(160, 200, 170, 255))
            textSize = 12f
            gravity = Gravity.CENTER
            letterSpacing = 0.2f
        }
        col.addView(status, LinearLayout.LayoutParams(-1, -2))

        output = TextView(this).apply {
            text = "Pronta."
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(8, 20, 8, 20)
        }
        val sv = ScrollView(this).apply { addView(output) }
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 0.9f))

        mic = Button(this).apply {
            text = "🎤"
            textSize = 28f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(180, 120, 50, 220))
                setStroke(4, purple)
            }
            setOnClickListener { toggleMic() }
        }
        col.addView(mic, LinearLayout.LayoutParams(190, 190).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = 10 })

        val type = EditText(this).apply {
            hint = "ou digite aqui"
            setHintTextColor(Color.argb(120, 200, 170, 255))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { v, _, _ ->
                val s = v.text.toString()
                if (s.isNotBlank()) { send(s); v.text = "" }
                true
            }
        }
        col.addView(type, LinearLayout.LayoutParams(-1, -2))
        return col
    }

    // ---------- voz (microfone) ----------
    private fun toggleMic() {
        if (!hasMic()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (listening) { recognizer?.stopListening(); return }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            show("Reconhecimento de voz indisponível neste aparelho. Use o campo de texto.")
            return
        }
        Voice.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {
                    listening = true; orb.level = 1f; status.text = "OUVINDO..."
                    duckMusic(true)
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rms: Float) { orb.level = (0.4f + (rms.coerceIn(0f, 10f) / 10f) * 0.6f) }
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() { listening = false; status.text = "PROCESSANDO..." }
                override fun onError(e: Int) {
                    listening = false; orb.level = 0f; status.text = "NÃO ENTENDI, TENTE DE NOVO"
                    duckMusic(false)
                }
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onResults(r: Bundle?) {
                    listening = false
                    val text = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (text.isNullOrBlank()) { orb.level = 0f; status.text = "NÃO ENTENDI"; duckMusic(false); return }
                    send(text)
                }
            })
        }
        recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        })
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        val ok = res.firstOrNull() == PackageManager.PERMISSION_GRANTED
        if (code == 1 && ok) toggleMic()
        if (code == 3) {
            splash.report(0, if (ok) "OK" else "NEGADO", ok)
            if (ok && splashDone) startAriaService()
        }
    }

    private fun send(text: String) {
        // parar música e voz é imediato: não passa pelo cérebro nem pela internet
        if (stopRegex.containsMatchIn(text.trim().lowercase())) {
            val m = stopMusic()
            val v = Voice.stop()
            output.text = "> $text\n\n" + (if (m || v) "Parei." else "Não tinha nada tocando nem falando.")
            status.text = "TOQUE NO MICROFONE"
            orb.level = 0f
            return
        }
        duckMusic(false)
        Voice.stop()
        output.text = "> $text\n\n..."
        status.text = "TRABALHANDO..."
        orb.level = 0.7f
        orchestrator.handle(text) { result ->
            var shown = false
            val showNow: () -> Unit = {
                if (!shown) {
                    shown = true
                    output.text = "> $text\n\n$result"
                    status.text = "TOQUE NO MICROFONE"
                    orb.level = 0f
                }
            }
            if (orchestrator.awaitingMessage()) {
                showNow()
                toggleMic()
            } else if (prefs.voiceEnabled) {
                // o texto aparece na mesma hora em que a voz começa
                window.decorView.postDelayed({ showNow() }, 6000)
                Voice.speak(this, prefs, result, onStart = { runOnUiThread { showNow() } }) { err ->
                    runOnUiThread { showNow() }
                    voiceError(err)
                }
            } else {
                showNow()
            }
        }
    }

    private fun show(s: String) { output.text = s }

    // ---------- a Aria falando ----------
    private fun voiceError(err: String) {
        runOnUiThread {
            Toast.makeText(this, "Voz: $err", Toast.LENGTH_LONG).show()
            output.text = "${output.text}\n\n[voz] $err"
        }
    }

    private fun speak(t: String) {
        if (!prefs.voiceEnabled) return
        Voice.speak(this, prefs, t) { voiceError(it) }
    }

    // ---------- música e notícias ----------
    private fun playIntroMusic() {
        val u = prefs.musicUri
        if (u.isBlank() || !prefs.musicEnabled) return
        try {
            player = MediaPlayer().apply {
                setDataSource(this@MainActivity, Uri.parse(u))
                setOnCompletionListener { mp -> mp.release(); if (player === mp) player = null }
                prepare()
                start()
            }
        } catch (e: Exception) { player = null }
    }

    /** Para a música na hora. Devolve false se não tinha nada tocando. */
    private fun stopMusic(): Boolean {
        val p = player ?: return false
        player = null
        try { if (p.isPlaying) p.stop() } catch (e: Exception) { }
        try { p.release() } catch (e: Exception) { }
        return true
    }

    /** Abaixa a música enquanto a Aria escuta, pra ela te ouvir. */
    private fun duckMusic(on: Boolean) {
        val v = if (on) 0.15f else 1f
        try { player?.setVolume(v, v) } catch (e: Exception) { }
    }

    private fun dailyNewsIfNeeded() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.apiKey.isBlank() || prefs.lastNewsDay == today) return
        prefs.lastNewsDay = today
        status.text = "BUSCANDO AS NOTÍCIAS DE HOJE..."
        output.text = "Bom dia. Buscando as notícias de hoje..."
        thread {
            val news = Gemini.news(prefs.apiKey)
            runOnUiThread {
                output.text = "Notícias de hoje:\n\n$news"
                status.text = "TOQUE NO MICROFONE"
                speak("Notícias de hoje. $news")
            }
        }
    }

    // ---------- configurações ----------
    private fun showSettings() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0) }
        val key = EditText(this).apply {
            hint = "Chave de API do Google (Gemini)"
            setText(prefs.apiKey)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val city = EditText(this).apply {
            hint = "Cidade pro clima (ex: Recife)"
            setText(prefs.city)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val battery = Button(this).apply {
            text = "Liberar bateria (não deixar o Android matar)"
            setOnClickListener {
                try {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                    )
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }

        val musicSwitch = SwitchCompat(this).apply {
            text = "Tocar música na abertura"
            isChecked = prefs.musicEnabled
            setPadding(0, 24, 0, 24)
            setOnCheckedChangeListener { _, on -> prefs.musicEnabled = on }
        }
        val music = Button(this).apply {
            text = "Escolher música de abertura"
            setOnClickListener { pickMusic.launch(arrayOf("audio/*")) }
        }

        val loadSnd = Button(this).apply {
            text = "Escolher som de carregamento"
            setOnClickListener { pickLoadSound.launch(arrayOf("audio/*", "video/*")) }
        }

        // voz da Aria
        var provider = prefs.voiceProvider
        fun providerName() = if (provider == "fish") "Fish Audio" else "ElevenLabs"
        val voiceSwitch = SwitchCompat(this).apply {
            text = "Aria fala (voz)"
            isChecked = prefs.voiceEnabled
            setPadding(0, 24, 0, 24)
            setOnCheckedChangeListener { _, on -> prefs.voiceEnabled = on }
        }
        val vKey = EditText(this).apply {
            hint = "Chave de API da voz"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val vId = EditText(this).apply {
            hint = "ID da voz"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        fun loadVoice() { vKey.setText(prefs.voiceKey(provider)); vId.setText(prefs.voiceId(provider)) }
        fun saveVoice() { prefs.setVoice(provider, vKey.text.toString(), vId.text.toString()) }
        loadVoice()
        val providerBtn = Button(this).apply {
            text = "Provedor de voz: ${providerName()}"
            setOnClickListener {
                saveVoice()
                provider = if (provider == "fish") "eleven" else "fish"
                text = "Provedor de voz: ${providerName()}"
                loadVoice()
            }
        }
        val testBtn = Button(this).apply {
            text = "Testar voz"
            setOnClickListener {
                saveVoice()
                prefs.voiceProvider = provider
                Voice.speak(this@MainActivity, prefs, "Olá, eu sou a Aria. Esta é a minha voz.") { voiceError(it) }
            }
        }

        val crashBtn = Button(this).apply {
            text = "Ver último erro do app"
            setOnClickListener { showLastError() }
        }
        val notif = Button(this).apply {
            text = "Dar acesso às notificações (WhatsApp)"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        val access = Button(this).apply {
            text = "Ativar acessibilidade"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        box.addView(key); box.addView(city); box.addView(battery)
        box.addView(musicSwitch); box.addView(music); box.addView(loadSnd)
        box.addView(voiceSwitch); box.addView(providerBtn); box.addView(vKey); box.addView(vId); box.addView(testBtn)
        box.addView(notif); box.addView(crashBtn)
        box.addView(access)
        AlertDialog.Builder(this).setTitle("Configurações")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Salvar") { _, _ ->
                saveVoice()
                prefs.voiceProvider = provider
                prefs.apiKey = key.text.toString()
                prefs.city = city.text.toString()
            }
            .setNegativeButton("Fechar", null).show()
    }

    private fun reasonName(r: Int): String = when (r) {
        1 -> "saiu sozinho"
        2 -> "sinal do sistema"
        3 -> "pouca memória"
        4 -> "ERRO (crash)"
        5 -> "erro nativo"
        6 -> "travou (ANR)"
        7 -> "falha ao iniciar"
        8 -> "mudança de permissão"
        9 -> "uso excessivo de recursos"
        10 -> "fechado pelo usuário"
        11 -> "forçado a parar"
        12 -> "dependência caiu"
        13 -> "outro motivo"
        14 -> "congelado pelo sistema"
        else -> "código $r"
    }

    /** Mostra o erro que derrubou o app e os motivos das últimas vezes que ele fechou. */
    private fun showLastError() {
        val sb = StringBuilder()
        val f = java.io.File(filesDir, "crash.txt")
        sb.append(if (f.exists()) f.readText().take(2500) else "Nenhum erro registrado.")
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val am = getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                sb.append("\n\nÚltimas vezes que o app fechou:\n")
                for (r in am.getHistoricalProcessExitReasons(packageName, 0, 6)) {
                    val whenTxt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(r.timestamp))
                    sb.append(whenTxt).append("  ").append(reasonName(r.reason)).append("  ")
                        .append(r.description ?: "").append("\n")
                }
            } catch (e: Exception) {
                sb.append("\n(não consegui ler o histórico: ").append(e.message).append(")")
            }
        }
        val tv = TextView(this).apply {
            text = sb.toString()
            textSize = 12f
            setPadding(48, 24, 48, 0)
            setTextIsSelectable(true)
        }
        AlertDialog.Builder(this).setTitle("Último erro")
            .setView(ScrollView(this).apply { addView(tv) })
            .setPositiveButton("Fechar", null)
            .setNeutralButton("Limpar") { _, _ -> f.delete() }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        recognizer?.destroy()
        stopMusic()
        stopLoadSound()
        Voice.stop()
    }
}
