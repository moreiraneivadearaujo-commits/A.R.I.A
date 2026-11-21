package com.ripmaximus.aria

import android.content.Context
import java.io.File

/** Memória local simples: um arquivo de texto com o histórico. Dá pra trocar por SQLite depois. */
class Memory(ctx: Context) {
    private val file = File(ctx.filesDir, "memoria.txt")

    fun add(line: String) { file.appendText(line.replace('\n', ' ') + "\n") }

    fun recent(n: Int): String =
        if (file.exists()) file.readLines().takeLast(n).joinToString("\n") else ""
}
