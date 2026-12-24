package com.turbobrowser.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * Smooth Bezier touch-drawing pad for crisp government exam signatures.
 * Supports ink colors, stroke width, undo, clear, and whitespace auto-cropping.
 */
class SignaturePadView(context: Context) : View(context) {

    private data class Stroke(val path: Path, val paint: Paint)

    private val strokes = mutableListOf<Stroke>()
    private var currentPath: Path? = null
    private var currentPaint: Paint? = null
    private var lastX = 0f
    private var lastY = 0f

    var inkColor: Int = Color.BLACK
    var strokeWidthPx: Float = 8f
    var onStrokeChanged: ((hasSignature: Boolean) -> Unit)? = null

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    init {
        setBackgroundColor(Color.WHITE)
    }

    fun hasStrokes(): Boolean = strokes.isNotEmpty()

    fun clear() {
        strokes.clear()
        currentPath = null
        currentPaint = null
        invalidate()
        onStrokeChanged?.invoke(false)
    }

    fun undo() {
        if (strokes.isNotEmpty()) {
            strokes.removeAt(strokes.lastIndex)
            invalidate()
            onStrokeChanged?.invoke(strokes.isNotEmpty())
        }
    }

    private fun newPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        color = inkColor
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = strokeWidthPx
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.WHITE)
        // Subtle signature baseline guide (never exported to saved image)
        val baseY = height * 0.76f
        canvas.drawLine(width * 0.08f, baseY, width * 0.92f, baseY, guidePaint)
        for (s in strokes) {
            canvas.drawPath(s.path, s.paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val p = Path().apply { moveTo(x, y) }
                val paint = newPaint()
                currentPath = p
                currentPaint = paint
                strokes.add(Stroke(p, paint))
                lastX = x
                lastY = y
                invalidate()
                onStrokeChanged?.invoke(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val p = currentPath ?: return true
                val midX = (x + lastX) / 2f
                val midY = (y + lastY) / 2f
                p.quadTo(lastX, lastY, midX, midY)
                lastX = x
                lastY = y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                currentPath?.lineTo(x, y)
                currentPath = null
                currentPaint = null
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /**
     * Renders the signature onto a pure white Bitmap without the baseline guide,
     * auto-trimming extra blank margins for sharp govt exam form uploads.
     */
    fun exportTrimmedBitmap(): Bitmap? {
        if (strokes.isEmpty() || width < 10 || height < 10) return null
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        canvas.drawColor(Color.WHITE)
        for (s in strokes) {
            canvas.drawPath(s.path, s.paint)
        }

        val bounds = RectF()
        var found = false
        var minX = full.width
        var minY = full.height
        var maxX = 0
        var maxY = 0
        for (s in strokes) {
            s.path.computeBounds(bounds, true)
            val pad = (s.paint.strokeWidth * 1.4f).toInt().coerceAtLeast(8)
            minX = minOf(minX, (bounds.left - pad).toInt())
            minY = minOf(minY, (bounds.top - pad).toInt())
            maxX = maxOf(maxX, (bounds.right + pad).toInt())
            maxY = maxOf(maxY, (bounds.bottom + pad).toInt())
            found = true
        }
        if (!found) return full

        val safePad = 18
        val left = (minX - safePad).coerceIn(0, full.width - 1)
        val top = (minY - safePad).coerceIn(0, full.height - 1)
        val right = (maxX + safePad).coerceIn(left + 1, full.width)
        val bottom = (maxY + safePad).coerceIn(top + 1, full.height)
        val cropW = (right - left).coerceAtLeast(2)
        val cropH = (bottom - top).coerceAtLeast(2)
        return Bitmap.createBitmap(full, left, top, cropW, cropH)
    }
}
