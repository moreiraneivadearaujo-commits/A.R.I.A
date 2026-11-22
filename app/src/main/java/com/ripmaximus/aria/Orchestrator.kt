package com.ripmaximus.aria

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.net.URLEncoder
import kotlin.concurrent.thread

/** Liga tudo: lê a tela, pergunta pro cérebro, executa a ferramenta, guarda na memória. */
class Orchestrator(
    private val ctx: Context,
    private val brain: Brain,
    private val memory: Memory,
    private val prefs: Prefs
) {
    private val main = Handler(Looper.getMainLooper())

    /** Resolve em segundo plano e devolve o texto na thread principal. */
    fun handle(command: String, onResult: (String) -> Unit) {
        thread {
            val screen = AriaAccessibilityService.instance?.readScreen().orEmpty().take(1500)
            val action = brain.decide(command, screen, memory.recent(10))
            val result = run(action)
            memory.add("$command -> $result")
            main.post { onResult(result) }
        }
    }

    private fun run(a: Action): String = when (a) {
        is Action.Search -> {
            val q = URLEncoder.encode(a.query, "UTF-8")
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            "Pesquisando \"${a.query}\" no Google"
        }
        is Action.Ask -> Gemini.ask(prefs.apiKey, a.question)
        Action.News -> Gemini.news(prefs.apiKey)
        is Action.Sequence -> a.steps.joinToString("\n") { run(it) }
        else -> Tools.execute(ctx, a)
    }
}
