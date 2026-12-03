package com.ripmaximus.aria

import java.util.Calendar
import kotlin.math.floorMod

/**
 * Sistema de 150.000 saudações:
 * 50.000 para manhã, 50.000 para tarde e 50.000 para noite.
 */
object Saudacoes {

    private data class Periodo(
        val aberturas: List<String>,
        val contextos: List<String>,
        val frases: List<String>,
        val fechamentos: List<String>
    )

    private val manha = Periodo(
        listOf(
            "Bom dia, senhor.",
            "Bom dia, senhor. É um prazer recebê-lo.",
            "Bom dia, senhor. Bem-vindo de volta.",
            "Bom dia, senhor. A ARIA está pronta.",
            "Bom dia, senhor. Todos os sistemas estão operando normalmente.",
            "Bom dia, senhor. Estou à sua disposição.",
            "Bom dia, senhor. Preparada para começar.",
            "Bom dia, senhor. Tudo pronto por aqui.",
            "Bom dia, senhor. A central está operacional.",
            "Bom dia, senhor. Podemos começar quando quiser."
        ),
        listOf(
            "Espero que tenha descansado bem.",
            "Espero que sua manhã esteja começando bem.",
            "Espero que esteja tudo bem por aí.",
            "Espero que tenha tido uma boa noite de descanso.",
            "É bom tê-lo de volta.",
            "A manhã começa com todos os sistemas operando normalmente.",
            "A central está pronta para acompanhar seu dia.",
            "Tenho tudo preparado para o que vier pela frente.",
            "Os sistemas estão estáveis e aguardando suas instruções.",
            "A oficina está pronta para os próximos projetos."
        ),
        listOf(
            "Vamos ver o que temos para hoje.",
            "Por onde gostaria de começar?",
            "Quando quiser, podemos iniciar.",
            "Estou pronta para suas próximas instruções.",
            "Podemos revisar suas prioridades primeiro.",
            "É só me dizer o que precisa.",
            "Tudo pronto para colocar o dia em movimento.",
            "Podemos começar pelo que for mais importante.",
            "A agenda está à sua espera.",
            "Seu próximo comando pode ser dado quando quiser."
        ),
        listOf(
            "Ao seu dispor.",
            "Como sempre, à sua disposição.",
            "Pronta quando o senhor estiver.",
            "Tudo sob controle.",
            "Aguardando suas ordens.",
            "No aguardo, senhor.",
            "Pode prosseguir.",
            "Estou pronta.",
            "É só chamar.",
            "Vamos começar."
        )
    )

    private val tarde = Periodo(
        listOf(
            "Boa tarde, senhor.",
            "Boa tarde, senhor. É um prazer recebê-lo.",
            "Boa tarde, senhor. Bem-vindo de volta.",
            "Boa tarde, senhor. A ARIA está pronta.",
            "Boa tarde, senhor. Todos os sistemas estão operando normalmente.",
            "Boa tarde, senhor. Estou à sua disposição.",
            "Boa tarde, senhor. Preparada para continuar.",
            "Boa tarde, senhor. Tudo pronto por aqui.",
            "Boa tarde, senhor. A central está operacional.",
            "Boa tarde, senhor. Podemos continuar quando quiser."
        ),
        listOf(
            "Espero que sua manhã tenha corrido bem.",
            "Espero que sua tarde esteja indo bem.",
            "Espero que esteja tudo bem por aí.",
            "Espero que o seu dia esteja seguindo como planejado.",
            "É bom tê-lo de volta.",
            "A tarde segue com todos os sistemas operando normalmente.",
            "A central continua pronta para acompanhar seu dia.",
            "Tenho tudo preparado para o restante do dia.",
            "Os sistemas estão estáveis e aguardando suas instruções.",
            "A oficina continua pronta para os próximos projetos."
        ),
        listOf(
            "Vamos ver o que temos pela frente.",
            "Por onde gostaria de continuar?",
            "Quando quiser, podemos prosseguir.",
            "Estou pronta para suas próximas instruções.",
            "Podemos revisar suas prioridades.",
            "É só me dizer o que precisa.",
            "Tudo pronto para continuar o trabalho.",
            "Podemos começar pelo que for mais importante.",
            "A agenda está à sua espera.",
            "Seu próximo comando pode ser dado quando quiser."
        ),
        listOf(
            "Ao seu dispor.",
            "Como sempre, à sua disposição.",
            "Pronta quando o senhor estiver.",
            "Tudo sob controle.",
            "Aguardando suas ordens.",
            "No aguardo, senhor.",
            "Pode prosseguir.",
            "Estou pronta.",
            "É só chamar.",
            "Vamos continuar."
        )
    )

    private val noite = Periodo(
        listOf(
            "Boa noite, senhor.",
            "Boa noite, senhor. É um prazer recebê-lo.",
            "Boa noite, senhor. Bem-vindo de volta.",
            "Boa noite, senhor. A ARIA está pronta.",
            "Boa noite, senhor. Todos os sistemas estão operando normalmente.",
            "Boa noite, senhor. Estou à sua disposição.",
            "Boa noite, senhor. Preparada para continuar.",
            "Boa noite, senhor. Tudo pronto por aqui.",
            "Boa noite, senhor. A central está operacional.",
            "Boa noite, senhor. Podemos continuar quando quiser."
        ),
        listOf(
            "Espero que seu dia tenha corrido bem.",
            "Espero que sua noite esteja tranquila.",
            "Espero que esteja tudo bem por aí.",
            "Espero que o seu dia tenha sido proveitoso.",
            "É bom tê-lo de volta.",
            "A noite chega com todos os sistemas operando normalmente.",
            "A central está pronta para acompanhar o restante da noite.",
            "Tenho tudo preparado para os próximos projetos.",
            "Os sistemas estão estáveis e aguardando suas instruções.",
            "A oficina está pronta para mais uma sessão de trabalho."
        ),
        listOf(
            "Vamos ver o que temos para esta noite.",
            "Por onde gostaria de começar?",
            "Quando quiser, podemos prosseguir.",
            "Estou pronta para suas próximas instruções.",
            "Podemos revisar o que ainda precisa ser feito.",
            "É só me dizer o que precisa.",
            "Tudo pronto para continuar.",
            "Podemos começar pelo que for mais importante.",
            "A central está à sua espera.",
            "Seu próximo comando pode ser dado quando quiser."
        ),
        listOf(
            "Ao seu dispor.",
            "Como sempre, à sua disposição.",
            "Pronta quando o senhor estiver.",
            "Tudo sob controle.",
            "Aguardando suas ordens.",
            "No aguardo, senhor.",
            "Pode prosseguir.",
            "Estou pronta.",
            "É só chamar.",
            "Vamos continuar."
        )
    )

    private const val COMBINACOES = 50_000

    fun gerarAgora(): String {
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val periodo = when {
            hora < 12 -> manha
            hora < 18 -> tarde
            else -> noite
        }

        val calendario = Calendar.getInstance()
        val ano = calendario.get(Calendar.YEAR)
        val dia = calendario.get(Calendar.DAY_OF_YEAR)

        // A saudação fica estável durante o dia e muda no dia seguinte.
        val seed = ano * 1000 + dia
        val indice = floorMod(seed, COMBINACOES)

        return combinar(periodo, indice)
    }

    private fun combinar(periodo: Periodo, indice: Int): String {
        var n = indice

        val fechamento = n % 10
        n /= 10

        val frase = n % 10
        n /= 10

        val contexto = n % 10
        n /= 10

        val abertura = n % 10

        val ordem = (indice / 10) % 5

        val a = periodo.aberturas[abertura]
        val c = periodo.contextos[contexto]
        val f = periodo.frases[frase]
        val d = periodo.fechamentos[fechamento]

        return when (ordem) {
            0 -> "$a $c $f $d"
            1 -> "$a $f $c $d"
            2 -> "$a $c $d $f"
            3 -> "$a $f $d $c"
            else -> "$a $d $c $f"
        }
    }
}
