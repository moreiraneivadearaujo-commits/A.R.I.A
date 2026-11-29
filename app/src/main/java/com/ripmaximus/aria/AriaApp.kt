package com.ripmaximus.aria

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Date

/** Guarda o erro que derrubou o app, pra dar pra ver o que aconteceu (Configurações > Ver último erro). */
class AriaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                File(filesDir, "crash.txt").writeText("${Date()}\nthread: ${t.name}\n$sw")
            } catch (x: Exception) {
            }
            old?.uncaughtException(t, e)
        }
    }
}
