package com.ripmaximus.aria

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/** Tela de carregamento no estilo "JARVIS start up", nas cores da Aria, com checagens reais. */
class SplashView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private val bg = Color.rgb(8, 5, 16)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var startNs = 0L
    private var doneAt = -1f
    private var finished = false

    /** Chamado quando a tela termina de carregar. */
    var onDone: (() -> Unit)? = null

    private val labels = arrayOf("MICROFONE", "INTERNET", "CHAVE GOOGLE", "ACESSIBILIDADE")
    private val results = arrayOfNulls<String>(4)
    private val oks = BooleanArray(4)

    init { isClickable = true } // segura os toques: só dá pra conversar depois que carrega

    /** Resultado real de cada checagem. Pode ser chamado de qualquer thread. */
    fun report(i: Int, text: String, ok: Boolean) {
        if (i in labels.indices) { oks[i] = ok; results[i] = text }
    }

    private fun ease(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t)
    }

    private fun glowPath(c: Canvas, path: Path) {
        p.style = Paint.Style.STROKE
        p.shader = null
        p.strokeWidth = 8f
        p.color = Color.argb(60, 176, 96, 255)
        c.drawPath(path, p)
        p.strokeWidth = 2f
        p.color = Color.rgb(232, 205, 255)
        c.drawPath(path, p)
    }

    private fun glowLine(c: Canvas, x0: Float, y: Float, x1: Float) {
        p.style = Paint.Style.STROKE
        p.shader = null
        p.strokeWidth = 8f
        p.color = Color.argb(60, 176, 96, 255)
        c.drawLine(x0, y, x1, y, p)
        p.strokeWidth = 2f
        p.color = Color.rgb(232, 205, 255)
        c.drawLine(x0, y, x1, y, p)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(bg)
        val now = System.nanoTime()
        if (startNs == 0L) startNs = now
        val t = (now - startNs) / 1_000_000_000f
        val w = width.toFloat()
        val h = height.toFloat()
        val fh = w * 0.20f
        val h0 = h * 0.30f
        val midY = h0 + fh * 0.45f
        val botY = h0 + fh
        val timedOut = t > 8.5f
        val allDone = timedOut || results.all { it != null }
        val done = doneAt >= 0f

        // moldura
        val reveal = ease((t - 0.2f) / 0.6f)
        c.save()
        c.clipRect(0f, 0f, w * reveal, h)
        val upper = Path().apply {
            moveTo(0f, h0 + fh * 0.30f)
            lineTo(w * 0.09f, h0 + fh * 0.30f)
            lineTo(w * 0.14f, h0)
            lineTo(w * 0.80f, h0)
            lineTo(w * 0.86f, h0 + fh * 0.22f)
            lineTo(w, h0 + fh * 0.22f)
        }
        val lower = Path().apply {
            moveTo(0f, botY)
            lineTo(w * 0.28f, botY)
            lineTo(w * 0.33f, botY - fh * 0.22f)
            lineTo(w * 0.88f, botY - fh * 0.22f)
            lineTo(w * 0.93f, botY)
            lineTo(w, botY)
        }
        glowPath(c, upper)
        glowPath(c, lower)
        glowLine(c, 0f, midY, w)
        c.restore()

        // clarão que corre pela linha central
        if (t in 0.2f..1.2f) {
            val k = (t - 0.2f) / 1.0f
            val head = w * ease(k * 2f)
            val a = (255 * (1f - k).coerceIn(0f, 1f)).toInt()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 5f
            p.shader = LinearGradient(
                head - w * 0.6f, 0f, head, 0f,
                intArrayOf(Color.TRANSPARENT, Color.argb(a, 232, 205, 255)), null, Shader.TileMode.CLAMP
            )
            c.drawLine(maxOf(0f, head - w * 0.6f), midY, head, midY, p)
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(
                head, midY, w * 0.16f,
                intArrayOf(Color.argb((a * 0.8f).toInt(), 190, 120, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
            c.drawCircle(head, midY, w * 0.16f, p)
            p.shader = null
        }

        // título com cursor piscando
        val titleAlpha = ease((t - 0.7f) / 0.4f)
        if (titleAlpha > 0f) {
            p.style = Paint.Style.FILL
            p.shader = null
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textAlign = Paint.Align.LEFT
            p.textSize = (midY - h0) * 0.42f
            p.letterSpacing = 0.12f
            val dots = ".".repeat((t * 3f).toInt() % 4 + 1)
            val title = if (done) "A.R.I.A CARREGADA" else "INICIANDO A.R.I.A$dots"
            val full = if (done) title else "INICIANDO A.R.I.A...."
            val x = w * 0.47f - p.measureText(full) / 2f
            val y = h0 + (midY - h0) * 0.68f
            p.color = Color.argb((255 * titleAlpha).toInt(), 232, 205, 255)
            c.drawText(title, x, y, p)
            if (!done && (t * 4f).toInt() % 2 == 0) {
                val cx = x + p.measureText(title) + 10f
                c.drawRect(cx, y - p.textSize * 0.85f, cx + p.textSize * 0.5f, y, p)
            }
            p.letterSpacing = 0f
        }

        // checagens de verdade
        p.style = Paint.Style.FILL
        p.shader = null
        p.typeface = Typeface.MONOSPACE
        p.textSize = fh * 0.16f
        for (i in labels.indices) {
            val at = 0.8f + 0.3f * i
            if (t < at) continue
            val a = (255 * ease((t - at) / 0.25f)).toInt()
            val y = botY + fh * 0.42f + fh * 0.26f * i
            val x0 = w * 0.08f
            val x1 = w * 0.92f
            val res = results[i] ?: if (timedOut) "SEM RESPOSTA" else null
            val shown = res ?: ".".repeat((t * 4f).toInt() % 3 + 1)
            p.textAlign = Paint.Align.LEFT
            p.color = Color.argb(a, 200, 160, 255)
            c.drawText(labels[i], x0, y, p)
            p.textAlign = Paint.Align.RIGHT
            p.color = when {
                res == null -> Color.argb(a, 200, 160, 255)
                oks[i] -> Color.argb(a, 232, 205, 255)
                else -> Color.argb(a, 255, 120, 170)
            }
            c.drawText(shown, x1, y, p)
            val lx0 = x0 + p.measureText(labels[i]) + 16f
            val lx1 = x1 - p.measureText(shown) - 16f
            if (lx1 > lx0) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1f
                p.color = Color.argb(a / 4, 176, 96, 255)
                c.drawLine(lx0, y - p.textSize * 0.3f, lx1, y - p.textSize * 0.3f, p)
                p.style = Paint.Style.FILL
            }
        }

        // barra segmentada
        val barStart = 2.1f
        if (t >= barStart - 0.1f) {
            val timeProg = ((t - barStart) / 1.1f).coerceIn(0f, 1f)
            val prog = if (allDone) timeProg else minOf(timeProg, 0.9f)
            val n = 18
            val bx0 = w * 0.04f
            val bx1 = w * 0.96f
            val gap = w * 0.008f
            val bw = (bx1 - bx0 - gap * (n - 1)) / n
            val by0 = h0 + fh * 0.52f
            val by1 = h0 + fh * 0.72f
            val filled = prog * n
            val show = ease((t - (barStart - 0.1f)) / 0.2f)
            p.style = Paint.Style.FILL
            p.shader = null
            for (k in 0 until n) {
                val l = bx0 + k * (bw + gap)
                val f = (filled - k).coerceIn(0f, 1f)
                p.color = Color.argb((40 * show).toInt(), 176, 96, 255)
                c.drawRect(l, by0, l + bw, by1, p)
                if (f > 0f) {
                    p.color = Color.argb((70 * f * show).toInt(), 176, 96, 255)
                    c.drawRect(l - 3f, by0 - 3f, l + bw + 3f, by1 + 3f, p)
                    p.color = Color.argb((255 * f * show).toInt(), 226, 190, 255)
                    c.drawRect(l, by0, l + bw, by1, p)
                }
            }
            if (prog >= 1f && doneAt < 0f) doneAt = t
        }

        if (doneAt >= 0f && t >= doneAt + 0.9f && !finished) {
            finished = true
            onDone?.invoke()
        }
        if (!finished) postInvalidateOnAnimation()
    }
}
