package com.ripmaximus.aria

import kotlin.concurrent.thread

/** Resumo diário: saudação, clima, cotações e notícias. */
object Briefing {
    fun build(prefs: Prefs): String {
        var weather = ""
        var quotes = ""
        var news = ""

        val jobs = listOf(
            thread {
                weather = if (prefs.city.isBlank()) {
                    "defina a cidade nas configurações pra eu dar o clima."
                } else {
                    Weather.report(prefs.city)
                }
            },
            thread { quotes = Quotes.report() },
            thread { news = Gemini.news(prefs.apiKey) }
        )

        jobs.forEach { it.join() }

        // A saudação vem antes do resumo.
        // Voice.speak() já reproduz o texto em sequência, então o resumo
        // só começa depois que a saudação termina.
        val saudacao = Saudacoes.gerarAgora()

        return "$saudacao\n\nAqui vai o seu resumo.\n\nClima: $weather\n\nCotações: $quotes\n\nNotícias:\n$news"
    }
}
