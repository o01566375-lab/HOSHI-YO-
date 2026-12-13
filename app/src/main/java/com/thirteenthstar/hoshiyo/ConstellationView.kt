package com.thirteenthstar.hoshiyo

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class ConstellationView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var nodes: List<LyricNode> = emptyList()
    private var currentPositionMs: Long = 0L
    private var camX = 0f
    private var camY = 0f

    private val bgPaint = Paint().apply { color = Color.parseColor("#06040C") }
    private val borderGlowPaint = Paint().apply {
        color = Color.parseColor("#382854")
        style = Paint.Style.STROKE
        strokeWidth = 6f
        maskFilter = BlurMaskFilter(24f, BlurMaskFilter.Blur.NORMAL)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7E6B9E")
        strokeWidth = 3f
        style = Paint.Style.STROKE
    }
    private val activeStarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C7B8FF")
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.SOLID)
    }
    private val dimStarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#584B70")
        style = Paint.Style.FILL
    }
    private val activeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EFEAFF")
        textSize = 68f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val dimTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6E6285")
        textSize = 28f
        textAlign = Paint.Align.CENTER
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setConstellation(newNodes: List<LyricNode>) {
        nodes = newNodes
        camX = newNodes.firstOrNull()?.x ?: 0f
        camY = newNodes.firstOrNull()?.y ?: 0f
        invalidate()
    }

    fun updatePlaybackTime(positionMs: Long) {
        currentPositionMs = positionMs
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()

        canvas.drawRect(0f, 0f, w, h, bgPaint)
        canvas.drawRect(8f, 8f, w - 8f, h - 8f, borderGlowPaint)

        if (nodes.isEmpty()) return

        var activeIndex = -1
        for (i in nodes.indices) {
            if (currentPositionMs >= nodes[i].timestampMs) activeIndex = i else break
        }
        if (activeIndex < 0) return

        val target = nodes[activeIndex]
        camX += (target.x - camX) * 0.14f
        camY += (target.y - camY) * 0.14f

        canvas.save()
        canvas.translate(w / 2f - camX, h / 2f - camY)

        for (i in 0 until activeIndex) {
            canvas.drawLine(nodes[i].x, nodes[i].y, nodes[i + 1].x, nodes[i + 1].y, linePaint)
        }

        for (i in 0..activeIndex) {
            val node = nodes[i]
            val isActive = (i == activeIndex)
            drawFourPointStar(
                canvas,
                node.x,
                node.y,
                if (isActive) 24f else 9f,
                if (isActive) activeStarPaint else dimStarPaint
            )
            canvas.drawText(
                node.word,
                node.x,
                node.y + if (isActive) 82f else 44f,
                if (isActive) activeTextPaint else dimTextPaint
            )
        }
        canvas.restore()
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val inner = r * 0.30f
        val path = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + inner, cy - inner)
            lineTo(cx + r, cy)
            lineTo(cx + inner, cy + inner)
            lineTo(cx, cy + r)
            lineTo(cx - inner, cy + inner)
            lineTo(cx - r, cy)
            lineTo(cx - inner, cy - inner)
            close()
        }
        canvas.drawPath(path, paint)
    }
}
