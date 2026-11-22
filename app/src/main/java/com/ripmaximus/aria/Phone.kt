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
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Atalhos do celular: WhatsApp, ligar, lanterna, volume, timer, hora. */
object Phone {

    private const val WA_VOICE = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"

    private class Contact(val name: String, val number: String)

    private fun askContactsPermission(ctx: Context) {
        (ctx as? Activity)?.runOnUiThread {
            ActivityCompat.requestPermissions(ctx, arrayOf(Manifest.permission.READ_CONTACTS), 2)
        }
    }

    private fun hasContacts(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** null = sem permissão de contatos. */
    private fun findContacts(ctx: Context, query: String): List<Contact>? {
        if (!hasContacts(ctx)) { askContactsPermission(ctx); return null }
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

    /** Toca num botão cujo texto é exatamente este (nunca bate em "Desligar"). */
    private fun clickExact(label: String): Boolean {
        val root = AriaAccessibilityService.instance?.rootInActiveWindow ?: return false
        for (n in root.findAccessibilityNodeInfosByText(label)) {
            val t = (n.text ?: n.contentDescription)?.toString() ?: continue
            if (!t.equals(label, ignoreCase = true)) continue
            var c: AccessibilityNodeInfo? = n
            while (c != null) {
                if (c.isClickable) return c.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                c = c.parent
            }
        }
        return false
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
        var sent = false
        for (i in 1..12) {
            Thread.sleep(500)
            if (i >= 4 && AriaAccessibilityService.instance?.clickByText("Enviar") == true) { sent = true; break }
        }
        return if (sent) "Mensagem enviada pra ${c.name}: \"$text\""
        else "Abri a conversa com ${c.name} com a mensagem pronta. Toque em enviar."
    }

    /** Contatos que têm WhatsApp (id, nome) e cujo nome contém a busca. null = sem permissão. */
    private fun findWhatsAppVoice(ctx: Context, who: String): List<Pair<Long, String>>? {
        if (!hasContacts(ctx)) { askContactsPermission(ctx); return null }
        val all = mutableListOf<Pair<Long, String>>()
        ctx.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME),
            "${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(WA_VOICE), null
        )?.use { c ->
            while (c.moveToNext()) all.add(Pair(c.getLong(0), c.getString(1) ?: ""))
        }
        val tries = listOf(who, who.replace(Regex("^(minha|meu)\\s+", RegexOption.IGNORE_CASE), "")).distinct()
        for (q in tries) {
            val hit = all.filter { it.second.contains(q, ignoreCase = true) }
            if (hit.isNotEmpty()) return hit
        }
        return emptyList()
    }

    private fun dial(ctx: Context, number: String, label: String, prefix: String = ""): String {
        ctx.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "${prefix}Abri a discagem pra $label. Toque em ligar."
    }

    fun call(ctx: Context, who: String): String {
        val onlyDigits = who.filter { it.isDigit() }
        if (onlyDigits.length >= 3 && who.all { it.isDigit() || it == ' ' || it == '-' }) {
            return dial(ctx, onlyDigits, onlyDigits)
        }

        val wa = findWhatsAppVoice(ctx, who)
            ?: return "Preciso da permissão de contatos. Autorize e repita o comando."
        if (wa.isNotEmpty()) {
            val short = who.replace(Regex("^(minha|meu)\\s+", RegexOption.IGNORE_CASE), "")
            val names = wa.map { it.second }.distinct()
            val chosen = wa.firstOrNull { it.second.equals(who, true) || it.second.equals(short, true) }
                ?: if (names.size == 1) wa.first() else null
            if (chosen == null) {
                return "Achei mais de um no WhatsApp: ${names.take(4).joinToString(", ")}. Fala o nome completo."
            }
            try {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse("content://com.android.contacts/data/${chosen.first}"), WA_VOICE)
                        .setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                return "Não consegui abrir o WhatsApp."
            }
            // se o WhatsApp pedir confirmação, toca em "Ligar"
            for (i in 1..6) { Thread.sleep(500); if (clickExact("Ligar")) break }
            return "Ligando pelo WhatsApp pra ${chosen.second}."
        }

        // não achou no WhatsApp: tenta a discagem normal
        val (c, problem) = pick(ctx, who)
        if (c == null) return problem
        return dial(ctx, c.number, c.name, "Esse contato não está no WhatsApp. ")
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
