package com.ripmaximus.aria

/** O cérebro decide a ação. Trocar por um LLM local depois não mexe no resto do app. */
interface Brain {
    fun decide(command: String, screen: String, memory: String): Action
}

/** Entende comandos por regras. Tudo que não reconhece vira pergunta pro Gemini. */
class RuleBrain : Brain {

    private val ic = RegexOption.IGNORE_CASE
    private val compRe = Regex("^(?:abr\\w*|abre)\\s+(?:o |a )?(.+?)\\s+e\\s+(?:pesquis\\w*|busc\\w*|procur\\w*)(?:\\s+por)?\\s+(.+)$")
    private val msgRe = Regex("^(?:mand\\w*|envi\\w*)\\s+(?:uma?\\s+)?(?:mensagem|msg|zap)\\s+(?:no\\s+(?:whatsapp|zap)\\s+)?(?:pr[oa]|para)\\s+(?:o\\s+|a\\s+)?(.+?)\\s+(?:dizendo|falando|escrevendo|com a mensagem)(?:\\s+que)?\\s+(.+)$", ic)
    private val callRe = Regex("^(?:lig\\w*|cham\\w*)\\s+(?:pr[oa]|para)\\s+(?:o\\s+|a\\s+)?(.+)$", ic)
    private val volSetRe = Regex("volume.*?(\\d{1,3})")

    private fun timerSeconds(c: String): Int {
        var total = 0
        for (m in Regex("(\\d+)\\s*(segundo|minuto|hora)").findAll(c)) {
            val n = m.groupValues[1].toInt()
            total += when (m.groupValues[2]) { "hora" -> n * 3600; "minuto" -> n * 60; else -> n }
        }
        if (c.contains("meia hora")) total += 1800
        return total
    }

    override fun decide(command: String, screen: String, memory: String): Action {
        val raw = command.trim().trimEnd('.', '!', '?')
        val c = raw.lowercase()

        compRe.find(c)?.let { return Action.Sequence(listOf(Action.Search(it.groupValues[2].trim()))) }
        msgRe.find(raw)?.let { return Action.Whatsapp(it.groupValues[1].trim(), it.groupValues[2].trim()) }
        callRe.find(raw)?.let { return Action.Call(it.groupValues[1].trim()) }

        return when {
            c.contains("lanterna") ->
                Action.Flashlight(!(c.contains("desliga") || c.contains("apag") || c.contains("desativ")))
            c.contains("volume") -> {
                val n = volSetRe.find(c)?.groupValues?.get(1)?.toIntOrNull()
                when {
                    n != null -> Action.Volume("set", n)
                    c.contains("máximo") || c.contains("maximo") -> Action.Volume("set", 100)
                    c.contains("mínimo") || c.contains("minimo") || c.contains("mudo") -> Action.Volume("set", 0)
                    c.contains("diminu") || c.contains("abaix") || c.contains("baix") -> Action.Volume("down")
                    else -> Action.Volume("up")
                }
            }
            c.contains("timer") || c.contains("temporizador") || c.contains("cronômetro") || c.contains("me avis") -> {
                val s = timerSeconds(c)
                if (s > 0) Action.Timer(s) else Action.Say("Quanto tempo? Ex: timer de 10 minutos")
            }
            c.contains("que horas") || c.contains("que dia é hoje") || c.contains("que dia e hoje") -> Action.TimeNow
            c.contains("notícia") || c.contains("noticia") -> Action.News
            Regex("^(pesquis\\w*|busc\\w*|procur\\w*)(\\s+por)?\\s+").containsMatchIn(c) ->
                Action.Search(c.replace(Regex("^(pesquis\\w*|busc\\w*|procur\\w*)(\\s+por)?\\s+"), "").trim())
            c.startsWith("abr") -> Action.OpenApp(c.substringAfter(" ").trim().removePrefix("o ").removePrefix("a "))
            c.startsWith("clic") || c.startsWith("toc") -> Action.Click(c.substringAfter(" em ", c.substringAfter(" ")).trim())
            c.startsWith("digit") || c.startsWith("escrev") -> Action.Type(raw.substringAfter(" ").trim())
            c.contains("volt") -> Action.Back
            c.contains("início") || c.contains("inicio") || c == "home" -> Action.Home
            c.contains("ler a tela") || c.contains("o que tem na tela") -> Action.ReadScreen
            c.contains("rola") && c.contains("cima") -> Action.Scroll(false)
            c.contains("rola") -> Action.Scroll(true)
            c.contains("alarme") -> {
                val m = Regex("(\\d{1,2})\\s*(?:[:h]\\s*(\\d{2}))?").find(c)
                if (m != null) Action.Alarm(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt())
                else Action.Say("Pra que horas?")
            }
            else -> Action.Ask(command)
        }
    }
}
