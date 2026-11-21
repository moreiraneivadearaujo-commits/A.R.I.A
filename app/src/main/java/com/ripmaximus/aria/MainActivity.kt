package com.ripmaximus.aria

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val orchestrator = Orchestrator(this, RuleBrain(), Memory(this))

        val log = TextView(this).apply { text = "Aria pronta. Ative a acessibilidade e mande um comando." }
        val input = EditText(this).apply { hint = "ex: abrir whatsapp" }
        val send = Button(this).apply { text = "Enviar" }
        val access = Button(this).apply { text = "Ativar acessibilidade" }

        send.setOnClickListener {
            val cmd = input.text.toString()
            if (cmd.isNotBlank()) {
                log.text = "> $cmd\n${orchestrator.handle(cmd)}\n\n${log.text}"
                input.text.clear()
            }
        }
        access.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(access); addView(input); addView(send); addView(log)
        })
    }
}
