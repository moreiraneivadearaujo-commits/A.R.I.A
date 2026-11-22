package com.ripmaximus.aria

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/** Abertura: logo A.R.I.A com brilho, círculo girando, barra de progresso e bolinhas. */
class SplashView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private val purple = Color.rgb(176, 96, 255)
    private val dim = Color.argb(60, 176, 96, 255)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var start = 0L

    var duration = 2800L
    var onDone: (() -> Unit)? = null
    private var finished = false

    override fun onDraw(c: Canvas) {
        if (start == 0L) start = System.currentTimeMillis()
        val el = System.currentTimeMillis() - start
        val prog = (el / duration.toFloat()).coerceIn(0f, 1f)
        val cx = width / 2f
        val cy = height / 2f

        // logo com brilho
        p.style = Paint.Style.FILL
        p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        p.textAlign = Paint.Align.CENTER
        p.textSize = width * 0.13f
        p.color = Color.argb(70, 176, 96, 255)
        p.setShadowLayer(40f, 0f, 0f, purple)
        c.drawText("A.R.I.A", cx, cy - height * 0.12f, p)
        p.setShadowLayer(0f, 0f, 0f, 0)
        p.color = purple
        p.setShadowLayer(18f, 0f, 0f, purple)
        c.drawText("A.R.I.A", cx, cy - height * 0.12f, p)
        p.setShadowLayer(0f, 0f, 0f, 0)

        p.textSize = width * 0.03f
        p.color = Color.argb(140, 200, 170, 255)
        c.drawText("ASSISTENTE INTELIGENTE PESSOAL", cx, cy - height * 0.12f + width * 0.07f, p)

        // círculo girando
        val r = width * 0.11f
        val box = RectF(cx - r, cy - r, cx + r, cy + r)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.color = dim
        c.drawCircle(cx, cy, r, p)
        p.color = purple
        c.drawArc(box, el * 0.35f, 250f, false, p)
        p.style = Paint.Style.FILL
        c.drawCircle(cx, cy, 5f, p)

        // texto de estado
        p.textSize = width * 0.035f
        p.color = Color.WHITE
        c.drawText(if (prog < 1f) "CALIBRANDO" else "PRONTA", cx, cy + r + height * 0.07f, p)

        // barra
        val bw = width * 0.62f
        val by = cy + r + height * 0.12f
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        p.color = dim
        c.drawLine(cx - bw / 2, by, cx + bw / 2, by, p)
        p.color = purple
        c.drawLine(cx - bw / 2, by, cx - bw / 2 + bw * prog, by, p)
        p.style = Paint.Style.FILL
        p.textSize = width * 0.028f
        p.color = Color.argb(160, 200, 170, 255)
        c.drawText("${(prog * 100).toInt()}%", cx, by + height * 0.035f, p)

        // bolinhas
        for (i in 0 until 6) {
            p.color = if (i <= (prog * 5.99f).toInt()) purple else dim
            c.drawCircle(cx + (i - 2.5f) * width * 0.045f, by + height * 0.07f, 6f, p)
        }

        if (prog >= 1f && !finished) {
            finished = true
            postDelayed({ onDone?.invoke() }, 350)
        }
        if (!finished) postInvalidateOnAnimation()
    }
}
