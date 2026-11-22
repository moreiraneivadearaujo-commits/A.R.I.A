package com.ripmaximus.aria

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Atalhos do celular: WhatsApp, ligar, lanterna, volume, timer, hora. */
object Phone {

    private class Contact(val name: String, val number: String)

    /** null = sem permissão de contatos. */
    private fun findContacts(ctx: Context, query: String): List<Contact>? {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            (ctx as? Activity)?.runOnUiThread {
                ActivityCompat.requestPermissions(ctx, arrayOf(Manifest.permission.READ_CONTACTS), 2)
            }
            return null
        }
        val out = mutableListOf<Contact>()
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$query%"), null
        )?.use { c ->
            while (c.moveToNext()) out.add(Contact(c.getString(0) ?: "", c.getString(1) ?: ""))
        }
        return out
    }

    /** Escolhe um contato só, ou devolve o texto do problema. */
    private fun pick(ctx: Context, query: String): Pair<Contact?, String> {
        val list = findContacts(ctx, query)
            ?: return Pair(null, "Preciso da permissão de contatos. Autorize e repita o comando.")
        if (list.isEmpty()) return Pair(null, "Não achei \"$query\" nos seus contatos.")
        val names = list.map { it.name }.distinct()
        val exact = list.firstOrNull { it.name.equals(query, ignoreCase = true) }
        if (exact != null) return Pair(exact, "")
        if (names.size == 1) return Pair(list.first(), "")
        return Pair(null, "Achei mais de um: ${names.take(4).joinToString(", ")}. Fala o nome completo.")
    }

    private fun waNumber(raw: String): String {
        val d = raw.filter { it.isDigit() }
        if (raw.trim().startsWith("+")) return d
        val t = d.trimStart('0')
        return if (t.length > 11) t else "55$t"
    }

    fun whatsapp(ctx: Context, name: String, text: String): String {
        val (c, problem) = pick(ctx, name)
        if (c == null) return problem
        val msg = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("whatsapp://send?phone=${waNumber(c.number)}&text=$msg"))
                    .setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            return "Não consegui abrir o WhatsApp."
        }
        // se a acessibilidade estiver ligada, toca em "Enviar" quando a conversa abrir
        var sent = false
        for (i in 1..12) {
            Thread.sleep(500)
            if (i >= 4 && AriaAccessibilityService.instance?.clickByText("Enviar") == true) { sent = true; break }
        }
        return if (sent) "Mensagem enviada pra ${c.name}: \"$text\""
        else "Abri a conversa com ${c.name} com a mensagem pronta. Toque em enviar."
    }

    fun call(ctx: Context, who: String): String {
        val onlyDigits = who.filter { it.isDigit() }
        val isNumber = onlyDigits.length >= 3 && who.all { it.isDigit() || it == ' ' || it == '-' }
        val number: String
        val label: String
        if (isNumber) {
            number = onlyDigits; label = onlyDigits
        } else {
            val (c, problem) = pick(ctx, who)
            if (c == null) return problem
            number = c.number; label = c.name
        }
        ctx.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Abri a discagem pra $label. Toque em ligar."
    }

    fun flashlight(ctx: Context, on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                val ch = cm.getCameraCharacteristics(it)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return "Este aparelho não tem lanterna."
            cm.setTorchMode(id, on)
            if (on) "Lanterna ligada." else "Lanterna desligada."
        } catch (e: Exception) {
            "Não consegui mexer na lanterna: ${e.message}"
        }
    }

    fun volume(ctx: Context, mode: String, percent: Int): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        when (mode) {
            "up" -> repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, if (it == 2) AudioManager.FLAG_SHOW_UI else 0) }
            "down" -> repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, if (it == 2) AudioManager.FLAG_SHOW_UI else 0) }
            "set" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * percent.coerceIn(0, 100) / 100f).toInt(), AudioManager.FLAG_SHOW_UI)
        }
        return "Volume em ${am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max}%."
    }

    fun timer(ctx: Context, seconds: Int): String {
        ctx.startActivity(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        val m = seconds / 60
        val s = seconds % 60
        return ("Timer de " + (if (m > 0) "$m min " else "") + (if (s > 0) "$s s" else "")).trim()
    }

    fun timeNow(): String {
        val now = Date()
        val loc = Locale("pt", "BR")
        val h = SimpleDateFormat("HH:mm", loc).format(now)
        val d = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", loc).format(now)
        return "Agora: $h. Hoje é $d."
    }
}
