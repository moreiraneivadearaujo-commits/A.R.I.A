package com.ripmaximus.aria

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Anel de partículas roxo que ondula. Fica mais agitado quando "level" sobe (microfone ouvindo). */
class AriaOrbView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private class P(val angle: Float, val layer: Int, val phase: Float, val size: Float)

    private val rnd = Random(7)
    private val parts = List(420) {
        P(rnd.nextFloat() * (2 * PI).toFloat(), rnd.nextInt(3), rnd.nextFloat() * 6.28f, 1.2f + rnd.nextFloat() * 2.2f)
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private var smooth = 0f

    /** 0 = repouso, 1 = ouvindo/trabalhando */
    var level = 0f

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val base = minOf(width, height) * 0.34f
        smooth += (level - smooth) * 0.08f
        t += 0.016f + smooth * 0.03f

        glow.shader = RadialGradient(cx, cy, base * 1.5f,
            intArrayOf(Color.argb((40 + smooth * 60).toInt(), 150, 60, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, base * 1.5f, glow)

        for (p in parts) {
            val wave = sin(p.angle * 3 + t * 1.4f + p.phase) * 0.06f +
                       sin(p.angle * 5 - t * 0.9f) * 0.04f
            val r = base * (1f + p.layer * 0.05f + wave * (1f + smooth * 2.2f))
            val a = p.angle + t * 0.05f * (p.layer + 1)
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            val alpha = (110 + p.layer * 50 + sin(t * 2 + p.phase) * 40).toInt().coerceIn(40, 255)
            paint.color = Color.argb(alpha, 170 + p.layer * 25, 90 + p.layer * 30, 255)
            c.drawCircle(x, y, p.size, paint)
        }

        // núcleo
        val pulse = 1f + sin(t * 2.2f) * 0.08f + smooth * 0.25f
        paint.color = Color.argb(60, 190, 120, 255)
        c.drawCircle(cx, cy, base * 0.16f * pulse, paint)
        paint.color = Color.argb(200, 220, 170, 255)
        c.drawCircle(cx, cy, base * 0.04f * pulse, paint)

        postInvalidateOnAnimation()
    }
}
