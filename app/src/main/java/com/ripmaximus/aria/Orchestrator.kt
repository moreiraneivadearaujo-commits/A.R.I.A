package com.ripmaximus.aria

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Liga tudo: pergunta pro cérebro, executa a ferramenta (ou o agente) e guarda na memória. */
class Orchestrator(
    private val ctx: Context,
    private val brain: Brain,
    private val memory: Memory,
    private val prefs: Prefs
) {
    private val main = Handler(Looper.getMainLooper())
    private val history = History(prefs)

    // "manda mensagem pra mãe" -> pergunta o que dizer e usa a próxima fala como mensagem
    @Volatile private var pendingTo: String? = null
    @Volatile private var pendingAt = 0L

    fun awaitingMessage(): Boolean =
        pendingTo != null && System.currentTimeMillis() - pendingAt < 20000

    private val cancelRe = Regex("^(cancela\\w*|para tudo|pare tudo|para de fazer isso)[.!]?$")
    private val forgetRe = Regex("^(?:esquece\\w*|apaga\\w*|limpa\\w*)\\s+(?:tudo|a conversa|a mem[óo]ria|o hist[óo]rico)[.!]?$")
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

    // clima: "como está o clima em Recife", "vai chover amanhã?"
    private val weatherWords = listOf(
        "clima", "previsão do tempo", "previsao do tempo", "temperatura", "vai chover",
        "está chovendo", "tá chovendo", "como está o tempo", "como esta o tempo"
    )
    private val cityRe = Regex(
        "\\b(?:em|de|do|da|no|na|para)\\s+([\\p{L}][\\p{L}\\s'.-]*?)(?:\\s+(?:hoje|agora|amanh[ãa]|aí|ai)\\b.*)?$"
    )
    private val notCities = setOf("hoje", "agora", "amanhã", "amanha", "manhã", "tarde", "noite", "aqui", "aí", "ai")

    // "quem me mandou mensagem?" e cotações
    private val notifRe = Regex(
        "quem (?:me )?(?:mandou|enviou|chamou)|alguma mensagem|tenho mensagem|mensagens? (?:nova|novas|n[ãa]o lidas?)|notifica[çc][õo]es do whatsapp|mensagens? do whatsapp"
    )
    private val quotesRe = Regex("cota[çc][ãa]o|cota[çc][õo]es|d[óo]lar|\\beuro\\b|bitcoin")

    private fun isWeather(low: String) = weatherWords.any { low.contains(it) }

    /** Resposta de verdade (não é mensagem de erro)? Só essas entram na memória. */
    private fun good(r: String) =
        !(r.startsWith("Erro ") || r.startsWith("Não consegui") || r.startsWith("Chave") ||
            r.startsWith("Cole sua") || r.startsWith("Falta"))

    /** Pedidos de app que não são o atalho do Google vão pro agente. */
    private fun wantsAgent(command: String, action: Action): Boolean {
        val low = command.trim().lowercase()
        appThenSearch.find(low)?.let { return !it.groupValues[1].contains("google") }
        return action is Action.Ask && agentRe.containsMatchIn(low)
    }

    /** Na primeira mensagem de cada dia, manda o resumo da manhã antes da resposta. */
    fun handle(command: String, onResult: (String) -> Unit) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val low = command.trim().lowercase()
        val first = prefs.lastBriefDay != today && !awaitingMessage() && !cancelRe.containsMatchIn(low)
        if (!first) {
            handleInner(command, onResult)
            return
        }
        prefs.lastBriefDay = today
        thread {
            val brief = try { Briefing.build(prefs) } catch (e: Throwable) { "" }
            main.post {
                handleInner(command) { answer ->
                    onResult(if (brief.isBlank()) answer else brief + "\n\nAgora, sobre o que você pediu: " + answer)
                }
            }
        }
    }

    /** Resolve em segundo plano e devolve o texto na thread principal. */
    private fun handleInner(command: String, onResult: (String) -> Unit) {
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
                    val r = try { Phone.whatsapp(ctx, to, command.trim()) } catch (e: Throwable) { "Não consegui enviar a mensagem." }
                    main.post { onResult(r) }
                }
                return
            }
        }
        if (forgetRe.containsMatchIn(low)) {
            history.clear()
            onResult("Pronto, esqueci a nossa conversa.")
            return
        }
        if (isWeather(low)) {
            val raw = low.trimEnd('.', '!', '?')
            val c = cityRe.find(raw)?.groupValues?.get(1)?.trim().orEmpty()
            val city = if (c.isBlank() || c in notCities) prefs.city else c
            val tomorrow = low.contains("amanhã") || low.contains("amanha")
            thread {
                val r = try { Weather.report(city, tomorrow) } catch (e: Throwable) { "Não consegui buscar o clima." }
                if (good(r)) history.add(command, r)
                main.post { onResult(r) }
            }
            return
        }
        if (notifRe.containsMatchIn(low) && !low.startsWith("mand") && !low.startsWith("envi")) {
            thread {
                val r = try {
                    if (!AriaNotificationListener.isEnabled(ctx)) {
                        ctx.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        "Preciso do acesso às notificações. Abri a tela: liga a Aria na lista e repete o pedido."
                    } else {
                        AriaNotificationListener.report()
                    }
                } catch (e: Throwable) {
                    "Não consegui ler as notificações."
                }
                main.post { onResult(r) }
            }
            return
        }
        if (quotesRe.containsMatchIn(low)) {
            thread {
                val r = try { Quotes.report() } catch (e: Throwable) { "Não consegui buscar as cotações." }
                if (good(r)) history.add(command, r)
                main.post { onResult(r) }
            }
            return
        }
        thread {
            try {
                // o cérebro não precisa ler a tela: isso só atrasava a resposta
                val action = brain.decide(command, "", memory.recent(10))

                val ask = if (action is Action.Ask)
                    askMsgRe.find(command.trim().trimEnd('.', '!', '?')) else null
                if (ask != null) {
                    val name = ask.groupValues[1].trim()
                    pendingTo = name
                    pendingAt = System.currentTimeMillis()
                    main.post { onResult("O que eu digo pra $name? Fale a mensagem.") }
                    return@thread
                }

                val result = if (wantsAgent(command, action)) runAgent(command) else run(action)
                memory.add("$command -> $result")
                if (action is Action.Ask && good(result)) history.add(command, result)
                main.post { onResult(result) }
            } catch (e: Throwable) {
                // um erro aqui derrubaria o app inteiro (e a acessibilidade junto)
                main.post { onResult("Erro inesperado: " + e.javaClass.simpleName + " " + (e.message ?: "")) }
            }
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
        is Action.Ask -> Gemini.chat(prefs.apiKey, history.recent(), a.question)
        Action.News -> Gemini.news(prefs.apiKey)
        is Action.Sequence -> a.steps.joinToString("\n") { run(it) }
        else -> Tools.execute(ctx, a)
    }
}
