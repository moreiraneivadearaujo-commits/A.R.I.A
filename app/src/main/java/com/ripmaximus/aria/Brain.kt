package com.ripmaximus.aria

/** O cérebro decide a ação. Trocar por um LLM local depois não mexe no resto do app. */
interface Brain {
    fun decide(command: String, screen: String, memory: String): Action
}

/** Entende comandos por regras. Tudo que não reconhece vira pergunta pro Gemini. */
class RuleBrain : Brain {

    override fun decide(command: String, screen: String, memory: String): Action {
        val c = command.trim().lowercase().trimEnd('.', '!', '?')

        // Composto: "abra o google e pesquise roblox"
        // Mantém as duas ações: primeiro abre o app e depois faz a pesquisa.
        val comp = Regex(
            "^(?:abr\w*|abre)\s+(?:o |a )?(.+?)\s+e\s+" +
            "(?:pesquis\w*|busc\w*|procur\w*)(?:\s+por)?\s+(.+)$"
        ).find(c)

        if (comp != null) {
            val app = comp.groupValues[1].trim()
            val q = comp.groupValues[2].trim()

            return Action.Sequence(
                listOf(
                    Action.OpenApp(app),
                    Action.Search(q)
                )
            )
        }

        return when {
            c.contains("notícia") || c.contains("noticia") -> Action.News

            Regex("^(pesquis\w*|busc\w*|procur\w*)(\s+por)?\s+")
                .containsMatchIn(c) ->
                Action.Search(
                    c.replace(
                        Regex("^(pesquis\w*|busc\w*|procur\w*)(\s+por)?\s+"),
                        ""
                    ).trim()
                )

            c.startsWith("abr") ->
                Action.OpenApp(
                    c.substringAfter(" ")
                        .trim()
                        .removePrefix("o ")
                        .removePrefix("a ")
                )

            c.startsWith("clic") || c.startsWith("toc") ->
                Action.Click(
                    c.substringAfter(" em ", c.substringAfter(" ")).trim()
                )

            c.startsWith("digit") || c.startsWith("escrev") ->
                Action.Type(command.substringAfter(" ").trim())

            c.contains("volt") -> Action.Back

            c.contains("início") || c.contains("inicio") || c == "home" ->
                Action.Home

            c.contains("ler a tela") || c.contains("o que tem na tela") ->
                Action.ReadScreen

            c.contains("rola") && c.contains("cima") ->
                Action.Scroll(false)

            c.contains("rola") ->
                Action.Scroll(true)

            c.contains("alarme") -> {
                val m = Regex("(\d{1,2})\s*(?:[:h]\s*(\d{2}))?").find(c)

                if (m != null) {
                    Action.Alarm(
                        m.groupValues[1].toInt(),
                        m.groupValues[2].ifEmpty { "0" }.toInt()
                    )
                } else {
                    Action.Say("Pra que horas?")
                }
            }

            else -> Action.Ask(command)
        }
    }
}
