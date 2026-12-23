package com.turbobrowser.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Custom 3x3 (9-dot) Android Pattern Lock View.
 * Connects skipped midpoint dots automatically, provides haptic feedback,
 * and supports accent (active), emerald (success), and red (error) states.
 */
class PatternLockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onPatternComplete: ((List<Int>) -> Unit)? = null
    var isInputEnabled: Boolean = true

    private val selectedDots = mutableListOf<Int>()
    private val dotCenterX = FloatArray(9)
    private val dotCenterY = FloatArray(9)
    private var hitRadius = 0f

    private var currentTouchX = 0f
    private var currentTouchY = 0f
    private var isDragging = false

    private enum class VisualState { NORMAL, ERROR, SUCCESS }
    private var visualState = VisualState.NORMAL

    private val accentColor = ContextCompat.getColor(context, R.color.tb_accent)
    private val errorColor = Color.parseColor("#EF4444")
    private val successColor = Color.parseColor("#10B981")
    private val idleDotColor = Color.parseColor("#64748B")
    private val idleRingColor = Color.parseColor("#2A3548")

    private val linePath = Path()
    private val handlerMain = Handler(Looper.getMainLooper())
    private val autoResetRunnable = Runnable { reset() }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    init {
        isClickable = true
        isFocusable = true
        linePaint.strokeWidth = dp(5f)
        ringPaint.strokeWidth = dp(2f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val size = min(w, h).toFloat()
        val pad = size * 0.17f
        val step = (size - pad * 2f) / 2f
        val offsetX = (w - size) / 2f
        val offsetY = (h - size) / 2f
        hitRadius = step * 0.42f

        for (i in 0 until 9) {
            val row = i / 3
            val col = i % 3
            dotCenterX[i] = offsetX + pad + col * step
            dotCenterY[i] = offsetY + pad + row * step
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stateColor = when (visualState) {
            VisualState.ERROR -> errorColor
            VisualState.SUCCESS -> successColor
            VisualState.NORMAL -> accentColor
        }

        // Draw connecting pattern path
        if (selectedDots.isNotEmpty()) {
            linePath.reset()
            val first = selectedDots[0]
            linePath.moveTo(dotCenterX[first], dotCenterY[first])
            for (i in 1 until selectedDots.size) {
                val idx = selectedDots[i]
                linePath.lineTo(dotCenterX[idx], dotCenterY[idx])
            }
            if (isDragging) {
                linePath.lineTo(currentTouchX, currentTouchY)
            }
            linePaint.color = stateColor
            linePaint.alpha = 215
            canvas.drawPath(linePath, linePaint)
        }

        // Draw 3x3 dots
        val dotRadiusIdle = dp(6.5f)
        val dotRadiusSelected = dp(9f)
        val ringRadiusIdle = dp(20f)
        val ringRadiusSelected = dp(24f)

        for (i in 0 until 9) {
            val cx = dotCenterX[i]
            val cy = dotCenterY[i]
            val selected = selectedDots.contains(i)

            if (selected) {
                haloPaint.color = stateColor
                haloPaint.alpha = 48
                canvas.drawCircle(cx, cy, ringRadiusSelected + dp(3f), haloPaint)

                ringPaint.color = stateColor
                ringPaint.alpha = 230
                canvas.drawCircle(cx, cy, ringRadiusSelected, ringPaint)

                dotPaint.color = stateColor
                canvas.drawCircle(cx, cy, dotRadiusSelected, dotPaint)
            } else {
                ringPaint.color = idleRingColor
                ringPaint.alpha = 255
                canvas.drawCircle(cx, cy, ringRadiusIdle, ringPaint)

                dotPaint.color = idleDotColor
                canvas.drawCircle(cx, cy, dotRadiusIdle, dotPaint)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isInputEnabled) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handlerMain.removeCallbacks(autoResetRunnable)
                animate().cancel()
                translationX = 0f
                selectedDots.clear()
                visualState = VisualState.NORMAL
                isDragging = true
                currentTouchX = event.x
                currentTouchY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                trySelectDot(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) return false
                currentTouchX = event.x
                currentTouchY = event.y
                trySelectDot(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) return false
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                if (selectedDots.isNotEmpty()) {
                    val result = selectedDots.toList()
                    onPatternComplete?.invoke(result)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun trySelectDot(x: Float, y: Float) {
        val hit = findNearestDot(x, y) ?: return
        if (selectedDots.contains(hit)) return

        // Auto-select skipped midpoint dot (e.g. 0 -> 2 connects 1, 0 -> 8 connects 4)
        val last = selectedDots.lastOrNull()
        if (last != null) {
            val mid = findMidpointDot(last, hit)
            if (mid != null && !selectedDots.contains(mid)) {
                selectedDots.add(mid)
            }
        }

        selectedDots.add(hit)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun findNearestDot(x: Float, y: Float): Int? {
        for (i in 0 until 9) {
            if (hypot(x - dotCenterX[i], y - dotCenterY[i]) <= hitRadius) {
                return i
            }
        }
        return null
    }

    private fun findMidpointDot(a: Int, b: Int): Int? {
        val r1 = a / 3
        val c1 = a % 3
        val r2 = b / 3
        val c2 = b % 3
        val dr = abs(r2 - r1)
        val dc = abs(c2 - c1)
        if ((dr == 2 && dc == 0) || (dr == 0 && dc == 2) || (dr == 2 && dc == 2)) {
            val mr = (r1 + r2) / 2
            val mc = (c1 + c2) / 2
            return mr * 3 + mc
        }
        return null
    }

    fun showError(autoResetMs: Long = 850L) {
        handlerMain.removeCallbacks(autoResetRunnable)
        visualState = VisualState.ERROR
        isDragging = false
        invalidate()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        animate().translationX(dp(10f)).setDuration(45).withEndAction {
            animate().translationX(-dp(10f)).setDuration(45).withEndAction {
                animate().translationX(dp(6f)).setDuration(40).withEndAction {
                    animate().translationX(0f).setDuration(40).start()
                }.start()
            }.start()
        }.start()
        handlerMain.postDelayed(autoResetRunnable, autoResetMs)
    }

    fun showSuccess(autoResetMs: Long = 320L) {
        handlerMain.removeCallbacks(autoResetRunnable)
        visualState = VisualState.SUCCESS
        isDragging = false
        invalidate()
        handlerMain.postDelayed(autoResetRunnable, autoResetMs)
    }

    fun reset() {
        handlerMain.removeCallbacks(autoResetRunnable)
        animate().cancel()
        translationX = 0f
        selectedDots.clear()
        isDragging = false
        visualState = VisualState.NORMAL
        invalidate()
    }

    override fun onDetachedFromWindow() {
        handlerMain.removeCallbacks(autoResetRunnable)
        super.onDetachedFromWindow()
    }
}
