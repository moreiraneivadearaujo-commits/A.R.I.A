package com.ripmaximus.aria

import android.content.Context

/** Liga tudo: lê a tela, pergunta pro cérebro, executa a ferramenta, guarda na memória. */
class Orchestrator(private val ctx: Context, private val brain: Brain, private val memory: Memory) {
    fun handle(command: String): String {
        val screen = AriaAccessibilityService.instance?.readScreen().orEmpty().take(1500)
        val action = brain.decide(command, screen, memory.recent(10))
        val result = Tools.execute(ctx, action)
        memory.add("$command -> $result")
        return result
    }
}
