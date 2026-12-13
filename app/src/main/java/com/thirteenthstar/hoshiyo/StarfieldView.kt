package com.thirteenthstar.hoshiyo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class StarfieldView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class StarNode(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val radius: Float,
        val phase: Float,
        val isCyan: Boolean
    )

    private val stars = mutableListOf<StarNode>()
    private var frameTick = 0f
    private var energyBoost = 1f

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val lineGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        strokeCap = Paint.Cap.ROUND
    }

    private val lineCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
        strokeCap = Paint.Cap.ROUND
    }

    fun setBeatEnergy(active: Boolean) {
        energyBoost = if (active) 1.35f else 1.0f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        stars.clear()
        val rng = Random(1313)
        val count = 46
        for (i in 0 until count) {
            stars.add(
                StarNode(
                    x = rng.nextFloat() * w,
                    y = rng.nextFloat() * h,
                    vx = (rng.nextFloat() - 0.5f) * 1.15f,
                    vy = (rng.nextFloat() - 0.5f) * 1.15f,
                    radius = 2.2f + rng.nextFloat() * 2.6f,
                    phase = rng.nextFloat() * 6.28f,
                    isCyan = i % 3 != 0
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        frameTick += 0.045f * energyBoost

        // Update positions
        for (s in stars) {
            s.x += s.vx * energyBoost
            s.y += s.vy * energyBoost
            if (s.x < 0f) s.x += w else if (s.x > w) s.x -= w
            if (s.y < 0f) s.y += h else if (s.y > h) s.y -= h
        }

        // Draw neon constellation filaments between close stars
        val maxDist = w * 0.28f
        for (i in stars.indices) {
            val a = stars[i]
            for (j in i + 1 until stars.size) {
                val b = stars[j]
                val dist = hypot(a.x - b.x, a.y - b.y)
                if (dist < maxDist) {
                    val ratio = 1f - (dist / maxDist)
                    val glowAlpha = (ratio * 75f * energyBoost).toInt().coerceIn(0, 140)
                    val coreAlpha = (ratio * 190f).toInt().coerceIn(0, 230)

                    lineGlowPaint.color = if (a.isCyan) {
                        Color.argb(glowAlpha, 0, 240, 255)
                    } else {
                        Color.argb(glowAlpha, 168, 85, 247)
                    }
                    lineCorePaint.color = Color.argb(coreAlpha, 224, 242, 254)

                    canvas.drawLine(a.x, a.y, b.x, b.y, lineGlowPaint)
                    canvas.drawLine(a.x, a.y, b.x, b.y, lineCorePaint)
                }
            }
        }

        // Draw multi-layered neon stars
        for (s in stars) {
            val pulse = 0.78f + 0.22f * sin(frameTick + s.phase)
            val haloRadius = s.radius * 5.2f * pulse * energyBoost
            val neonColor = if (s.isCyan) Color.rgb(0, 240, 255) else Color.rgb(192, 132, 252)

            haloPaint.shader = RadialGradient(
                s.x, s.y, haloRadius,
                intArrayOf(
                    Color.argb((175 * pulse).toInt().coerceIn(40, 220), Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor)),
                    Color.argb((55 * pulse).toInt(), Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(s.x, s.y, haloRadius, haloPaint)

            // Crisp white-cyan star core
            corePaint.color = Color.WHITE
            canvas.drawCircle(s.x, s.y, s.radius * pulse, corePaint)
        }

        postInvalidateOnAnimation()
    }
}
