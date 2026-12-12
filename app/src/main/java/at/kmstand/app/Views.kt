package at.kmstand.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/** Dünner Fortschrittsbalken mit runden Enden. */
class BarView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(c, R.color.surface2) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var frac = 0f

    fun set(fraction: Float, color: Int) {
        frac = fraction.coerceIn(0f, 1f)
        fill.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        r.set(0f, 0f, width.toFloat(), h)
        canvas.drawRoundRect(r, h / 2, h / 2, track)
        if (frac > 0f) {
            r.set(0f, 0f, kotlin.math.max(h, width * frac), h)
            canvas.drawRoundRect(r, h / 2, h / 2, fill)
        }
    }
}

/** Fortschrittsring wie im Entwurf. */
class RingView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private val stroke = 14f * resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke
        color = ContextCompat.getColor(c, R.color.surface2)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND
    }
    private val r = RectF()
    private var frac = 0f

    fun set(fraction: Float, color: Int) {
        frac = fraction.coerceIn(0f, 1f)
        fill.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val half = stroke / 2
        r.set(half, half, width - half, height - half)
        canvas.drawArc(r, 0f, 360f, false, track)
        if (frac > 0f) canvas.drawArc(r, -90f, 360f * frac, false, fill)
    }
}
