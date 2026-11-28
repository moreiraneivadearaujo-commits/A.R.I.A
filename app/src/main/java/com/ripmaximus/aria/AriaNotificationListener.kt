package com.ripmaximus.aria

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

/** Lê as notificações do WhatsApp que estão na barra, pra Aria dizer quem mandou mensagem. */
class AriaNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile var instance: AriaNotificationListener? = null

        fun isEnabled(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        /** Resumo das mensagens do WhatsApp que ainda não foram lidas. */
        fun report(): String {
            val svc = instance
                ?: return "Ainda não consigo ver as notificações. Se você já liberou, desliga e liga o acesso da Aria de novo."
            val list = try {
                svc.activeNotifications?.toList() ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            val wa = list.filter {
                (it.packageName == "com.whatsapp" || it.packageName == "com.whatsapp.w4b") &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }
            if (wa.isEmpty()) return "Nenhuma mensagem nova no WhatsApp."

            val people = mutableListOf<String>()
            var groups = 0
            var groupMsgs = 0
            for (n in wa) {
                val ex = n.notification.extras
                val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
                val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim().take(90)
                if (title.isBlank()) continue
                val isGroup = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
                val count = maxOf(1, ex.getParcelableArray(Notification.EXTRA_MESSAGES)?.size ?: 1)
                if (isGroup) {
                    groups++
                    groupMsgs += count
                } else if (count > 1) {
                    people.add("$title, $count mensagens, a última: $text")
                } else {
                    people.add("$title: $text")
                }
            }
            if (people.isEmpty() && groups == 0) return "Nenhuma mensagem nova no WhatsApp."

            val sb = StringBuilder()
            if (people.isNotEmpty()) {
                sb.append("Mensagens de pessoas:\n")
                people.take(6).forEach { sb.append(it).append("\n") }
            }
            if (groups > 0) {
                sb.append("Nos grupos: ").append(groupMsgs).append(" mensagens em ").append(groups).append(" conversas.")
            }
            return sb.toString().trim()
        }
    }

    override fun onListenerConnected() { instance = this }
    override fun onListenerDisconnected() { instance = null }
}
