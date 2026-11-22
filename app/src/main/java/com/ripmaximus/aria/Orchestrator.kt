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

    // "manda mensagem pra mãe" -> pergunta o que dizer e usa a próxima fala como mensagem
    @Volatile private var pendingTo: String? = null
    @Volatile private var pendingAt = 0L

    fun awaitingMessage(): Boolean =
        pendingTo != null && System.currentTimeMillis() - pendingAt < 20000

    private val cancelRe = Regex("^(cancela\\w*|para tudo|pare tudo|para de fazer isso)[.!]?$")
    private val askMsgRe = Regex(
        "^(?:mand\\w*|envi\\w*)\\s+(?:uma?\\s+)?(?:mensagem|msg|zap)\\s+(?:no\\s+(?:whatsapp|zap)\\s+)?(?:pr[oa]|para)\\s+(?:o\\s+|a\\s+)?(.+)$",
        RegexOption.IGNORE_CASE
    )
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
        val low = command.trim().lowercase()
        if (cancelRe.containsMatchIn(low)) {
            Agent.cancelled = true
            pendingTo = null
            onResult("Cancelando...")
            return
        }
        val to = pendingTo
        if (to != null) {
            pendingTo = null
            if (System.currentTimeMillis() - pendingAt < 20000) {
                thread {
                    val r = Phone.whatsapp(ctx, to, command.trim())
                    main.post { onResult(r) }
                }
                return
            }
        }
        thread {
            val screen = AriaAccessibilityService.instance?.readScreen().orEmpty().take(1500)
            val action = brain.decide(command, screen, memory.recent(10))

            val ask = if (action is Action.Ask)
                askMsgRe.find(command.trim().trimEnd('.', '!', '?')) else null
            if (ask != null) {
                val name = ask.groupValues[1].trim()
                pendingTo = name
                pendingAt = System.curr
