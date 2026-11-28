package com.ripmaximus.aria

import java.util.Calendar
import kotlin.concurrent.thread

/** Resumo da manhã: clima, cotações e notícias. Chamar em thread de fundo. */
object Briefing {
    fun build(prefs: Prefs): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greet = when {
            h < 12 -> "Bom dia"
            h < 18 -> "Boa tarde"
            else -> "Boa noite"
        }
        var weather = ""
        var quotes = ""
        var news = ""
        val jobs = listOf(
            thread {
                weather = if (prefs.city.isBlank()) "defina a cidade nas configurações pra eu dar o clima."
                else Weather.report(prefs.city)
            },
            thread { quotes = Quotes.report() },
            thread { news = Gemini.news(prefs.apiKey) }
        )
        jobs.forEach { it.join() }
        return "$greet! Aqui vai o seu resumo.\n\nClima: $weather\n\nCotações: $quotes\n\nNotícias:\n$news"
    }
}
