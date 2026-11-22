package com.ripmaximus.aria

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.net.URLEncoder
import kotlin.concurrent.thread

/** Liga tudo: pergunta pro cérebro, executa a ferramenta (ou o agente) e guarda na memória. */
class Orchestrator(
    private val ctx: Context,
    private val brain: Brain,
    private val memory: Memory,
    private val prefs: Prefs
) {
    private val main = Handler(Looper.getMainLooper())

    private val cancelRe = Regex("^(cancela\\w*|para tudo|pare tudo|para de fazer isso)[.!]?$")
    private val appThenSearch = Regex(
        "^(?:abr\\w*|entr\\w*)\\s+(?:no\\s+|na\\s+|o\\s+|a\\s+)?(.+?)\\s+e\\s+(?:pesquis|busc|procur|toc|coloc|reproduz|ouv)\\w*"
    )
    private val agentRe = Regex(
        "^(?:agora\\s+)?(?:(?:com|no|na)\\s+.{1,30}?\\s+aberto,?\\s*)?(?:abr\\w*|entr\\w*|toc\\w*|coloc\\w*|p[oõ]e|bot[ae]|reproduz\\w*|pesquis\\w*|busc\\w*|procur\\w*|clic\\w*)\\b"
    )

    /** Pedidos de app que não são o atalho do Google vão pro agente. */
    private fun wantsAgent(command: String, action: Action): Boolean {
        val low = command.trim().lowercase()
        appThenSearch.find(low)?.let { return !it.groupValues[1].contains("google") }
        return action is Action.Ask && agentRe.containsMatchIn(low)
    }

    /** Resolve em segundo plano e devolve o texto na thread principal. */
    fun handle(command: String, onResult: (String) -> Unit) {
        if (cancelRe.containsMatchIn(command.trim().lowercase())) {
            Agent.cancelled = true
            onResult("Cancelando...")
            return
        }
        thread {
            val screen = AriaAccessibilityService.instance?.readScreen().orEmpty().take(1500)
            val action = brain.decide(command, screen, memory.recent(10))
            val result = if (wantsAgent(command, action)) runAgent(command) else run(action)
            memory.add("$command -> $result")
            main.post { onResult(result) }
        }
    }

    private fun runAgent(goal: String): String =
        Agent.run(ctx, prefs.apiKey, goal) { step ->
            main.post { Toast.makeText(ctx, step, Toast.LENGTH_SHORT).show() }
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
