package com.ripmaximus.aria

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/** Tudo que a Aria sabe fazer. Pra criar uma habilidade nova: adiciona uma Action e um case em Tools.execute. */
sealed class Action {
    data class OpenApp(val name: String) : Action()
    data class Click(val text: String) : Action()
    data class Type(val text: String) : Action()
    data class Alarm(val hour: Int, val minute: Int) : Action()
    data class Say(val text: String) : Action()
    object Back : Action()
    object Home : Action()
    object ReadScreen : Action()
    data class Scroll(val down: Boolean) : Action()
    data class Search(val query: String) : Action()
    data class Ask(val question: String) : Action()
    object News : Action()
    data class Sequence(val steps: List<Action>) : Action()
    data class Whatsapp(val name: String, val text: String) : Action()
    data class Call(val who: String) : Action()
    data class Flashlight(val on: Boolean) : Action()
    data class Volume(val mode: String, val percent: Int = 0) : Action()
    data class Timer(val seconds: Int) : Action()
    object TimeNow : Action()
}

object Tools {
    fun execute(ctx: Context, a: Action): String {
        val svc = AriaAccessibilityService.instance
        val needsSvc = a is Action.Click || a is Action.Type || a is Action.Back ||
            a is Action.Home || a is Action.ReadScreen || a is Action.Scroll
        if (needsSvc && svc == null) return "Ative o serviço de acessibilidade da Aria primeiro."

        return when (a) {
            is Action.OpenApp -> openApp(ctx, a.name)
            is Action.Click -> if (svc!!.clickByText(a.text)) "Cliquei em ${a.text}" else "Não achei '${a.text}' na tela"
            is Action.Type -> if (svc!!.typeText(a.text)) "Digitei" else "Nenhum campo de texto em foco"
            is Action.Alarm -> setAlarm(ctx, a.hour, a.minute)
            is Action.Say -> a.text
            Action.Back -> { svc!!.back(); "Voltei" }
            Action.Home -> { svc!!.home(); "Fui pro início" }
            Action.ReadScreen -> svc!!.readScreen().ifBlank { "Tela sem texto" }.take(1500)
            is Action.Scroll -> { svc!!.scroll(a.down); if (a.down) "Rolei pra baixo" else "Rolei pra cima" }
            is Action.Whatsapp -> Phone.whatsapp(ctx, a.name, a.text)
            is Action.Call -> Phone.call(ctx, a.who)
            is Action.Flashlight -> Phone.flashlight(ctx, a.on)
            is Action.Volume -> Phone.volume(ctx, a.mode, a.percent)
            is Action.Timer -> Phone.timer(ctx, a.seconds)
            Action.TimeNow -> Phone.timeNow()
            is Action.Search, is Action.Ask, Action.News, is Action.Sequence -> "Ação tratada pelo orquestrador"
        }
    }

    private fun openApp(ctx: Context, name: String): String {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = pm.queryIntentActivities(main, 0).firstOrNull {
            it.loadLabel(pm).toString().contains(name, ignoreCase = true)
        } ?: return "Não achei o app '$name'"
        val intent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return "Não consegui abrir '$name'"
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        return "Abrindo ${match.loadLabel(pm)}"
    }

    private fun setAlarm(ctx: Context, h: Int, m: Int): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        return "Alarme marcado pras %02d:%02d".format(h, m)
    }
}
