package com.ripmaximus.aria

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

/** Agente: lê a tela, pergunta pro Gemini qual o próximo toque, executa e repete. */
object Agent {
    @Volatile var cancelled = false

    private const val MAX_STEPS = 15
    private val BLOCKED = listOf(
        "enviar", "pagar", "pagamento", "comprar", "finalizar compra", "transferir",
        "pix", "excluir", "apagar", "deletar", "send", "pay", "buy", "delete"
    )

    private class El(val node: AccessibilityNodeInfo, val label: String, val kind: String)

    private fun descText(n: AccessibilityNodeInfo, out: MutableList<String>, depth: Int = 0) {
        if (out.size >= 2 || depth > 5) return
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            val t = (c.text ?: c.contentDescription)?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) out.add(t.take(30))
            descText(c, out, depth + 1)
            if (out.size >= 2) return
        }
    }

    private fun snapshot(root: AccessibilityNodeInfo): List<El> {
        val els = mutableListOf<El>()
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || els.size >= 60 || depth > 30) return
            if (n.isVisibleToUser) {
                var label = (n.text ?: n.contentDescription ?: n.hintText)?.toString()?.trim().orEmpty().take(50)
                val kind = when {
                    n.isEditable -> "campo"
                    n.isClickable -> "botão"
                    label.isNotEmpty() -> "texto"
                    else -> ""
                }
                if (kind == "botão" && label.isEmpty()) {
                    val parts = mutableListOf<String>()
                    descText(n, parts)
                    label = parts.joinToString(" / ")
                    if (label.isEmpty()) label = n.viewIdResourceName?.substringAfterLast('/').orEmpty()
                }
                if (kind.isNotEmpty() && (label.isNotEmpty() || kind != "texto")) els.add(El(n, label, kind))
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return els
    }

    private fun clickUp(n: AccessibilityNodeInfo): Boolean {
        var c: AccessibilityNodeInfo? = n
        while (c != null) {
            if (c.isClickable) return c.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            c = c.parent
        }
        return false
    }

    private fun typeInto(n: AccessibilityNodeInfo, text: String): Boolean {
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun pressEnter(root: AccessibilityNodeInfo?): Boolean {
        val f = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return if (Build.VERSION.SDK_INT >= 30)
            f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        else false
    }

    private fun parse(reply: String): JSONObject? {
        val a = reply.indexOf('{')
        val b = reply.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        return try { JSONObject(reply.substring(a, b + 1)) } catch (e: Exception) { null }
    }

    private fun prompt(goal: String, pkg: String, log: List<String>, screen: String): String {
        val done = if (log.isEmpty()) "(nenhum)" else log.takeLast(8).joinToString("\n")
        return """
Você controla um celular Android, um toque por vez, para cumprir o objetivo do usuário.
OBJETIVO: $goal
App aberto agora: $pkg
Passos já feitos:
$done

Elementos na tela (número entre colchetes):
$screen

Responda SOMENTE com um objeto JSON, escolhendo UMA ação:
{"acao":"abrir_app","app":"nome do app"}
{"acao":"clicar","n":NUMERO}
{"acao":"digitar","n":NUMERO,"texto":"..."}
{"acao":"enter"}
{"acao":"rolar","dir":"baixo"}
{"acao":"voltar"}
{"acao":"fim","msg":"o que foi feito"}

Regras:
- Se o app do objetivo não estiver aberto, use abrir_app primeiro.
- Pra pesquisar: clique na lupa ou no campo de busca, digite o texto e depois use enter.
- Se o objetivo já foi cumprido, use fim.
- Se não achar o caminho depois de algumas tentativas, use fim explicando o problema.
- Nunca clique em enviar, pagar, comprar, transferir ou excluir.
"""
    }

    fun run(ctx: Context, apiKey: String, goal: String, say: (String) -> Unit): String {
        val svc = AriaAccessibilityService.instance
            ?: return "Ative o serviço de acessibilidade da Aria primeiro."
        if (apiKey.isBlank()) return "Cole sua chave do Google nas configurações primeiro."
        cancelled = false
        val log = mutableListOf<String>()
        var lastKey = ""
        var repeats = 0

        for (step in 1..MAX_STEPS) {
            if (cancelled) return "Cancelado.\n" + log.joinToString("\n")
            Thread.sleep(1500)
            val root = svc.rootInActiveWindow
            val els = if (root != null) snapshot(root) else emptyList()
            val pkg = root?.packageName?.toString() ?: "?"
            val screen = if (els.isEmpty()) "(nada legível)"
            else els.mapIndexed { i, e -> "[$i] ${e.kind}: ${e.label}" }.joinToString("\n")

            say("Passo $step: pensando...")
            val reply = Gemini.ask(apiKey, prompt(goal, pkg, log, screen))
            val cmd = parse(reply) ?: return "Não entendi a resposta do Gemini: ${reply.take(150)}"
            if (cancelled) return "Cancelado.\n" + log.joinToString("\n")

            val key = cmd.toString()
            if (key == lastKey) repeats++ else repeats = 0
            lastKey = key
            if (repeats >= 2) return "Parece que travei repetindo o mesmo passo. Parei.\n" + log.joinToString("\n")

            val desc: String = when (cmd.optString("acao")) {
                "abrir_app" -> Tools.execute(ctx, Action.OpenApp(cmd.optString("app")))
                "clicar" -> {
                    val el = els.getOrNull(cmd.optInt("n", -1))
                    if (el == null) "Elemento inexistente"
                    else if (BLOCKED.any { el.label.lowercase().contains(it) })
                        return "Parei: não clico sozinha em \"${el.label}\".\n" + log.joinToString("\n")
                    else if (clickUp(el.node)) "Cliquei em ${el.label}"
                    else "Não consegui clicar em ${el.label}"
                }
                "digitar" -> {
                    val text = cmd.optString("texto")
                    val target = els.getOrNull(cmd.optInt("n", -1))?.node
                        ?: svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    if (target != null && typeInto(target, text)) "Digitei \"$text\"" else "Não consegui digitar"
                }
                "enter" -> if (pressEnter(svc.rootInActiveWindow)) "Apertei enter" else "Não consegui apertar enter"
                "rolar" -> { svc.scroll(cmd.optString("dir") != "cima"); "Rolei a tela" }
                "voltar" -> { svc.back(); "Voltei" }
                "fim" -> return cmd.optString("msg", "Pronto.")
                else -> "Ação desconhecida"
            }
            log.add("$step. $desc")
            say(desc)
        }
        return "Cheguei no limite de $MAX_STEPS passos sem terminar.\n" + log.joinToString("\n")
    }
}
