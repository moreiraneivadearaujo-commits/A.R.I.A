package com.ripmaximus.aria

/** O cérebro decide a ação. Trocar por um LLM local depois não mexe no resto do app. */
interface Brain {
    fun decide(command: String, screen: String, memory: String): Action
}

/** Versão 0: entende comandos simples por regras, sem modelo. Já funciona no A22. */
class RuleBrain : Brain {
    override fun decide(command: String, screen: String, memory: String): Action {
        val c = command.trim().lowercase()
        return when {
            c.startsWith("abr") -> Action.OpenApp(c.substringAfter(" ").trim().removePrefix("o ").removePrefix("a "))
            c.startsWith("clic") || c.startsWith("toc") -> Action.Click(c.substringAfter(" em ", c.substringAfter(" ")).trim())
            c.startsWith("digit") || c.startsWith("escrev") -> Action.Type(command.substringAfter(" ").trim())
            c.contains("volt") -> Action.Back
            c.contains("início") || c.contains("inicio") || c.contains("home") -> Action.Home
            c.contains("ler a tela") || c.contains("o que tem na tela") -> Action.ReadScreen
            c.contains("rola") && c.contains("cima") -> Action.Scroll(false)
            c.contains("rola") -> Action.Scroll(true)
            c.contains("alarme") -> {
                val m = Regex("(\\d{1,2})\\s*(?:[:h]\\s*(\\d{2}))?").find(c)
                if (m != null) Action.Alarm(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt())
                else Action.Say("Pra que horas?")
            }
            else -> Action.Say("Ainda não entendi: \"$command\"")
        }
    }
}

// Próximo passo: class LocalLlmBrain : Brain, usando MediaPipe LLM Inference com um modelo
// pequeno (Gemma 1B / Qwen 0.5B quantizado). Ele recebe command+screen+memory e devolve a Action.
