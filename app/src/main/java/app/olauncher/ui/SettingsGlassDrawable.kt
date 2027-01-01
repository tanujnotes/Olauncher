package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader.TileMode.CLAMP
import android.graphics.drawable.GradientDrawable

/** Clear glass with matching highlights at the top left and bottom right. */
internal class SettingsGlassDrawable(context: Context) : GradientDrawable() {
    private val dp = context.resources.displayMetrics.density
    private val edge = RectF()
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp
    }

    init {
        cornerRadius = 32f * dp
        setColor(Color.TRANSPARENT)
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        edge.set(bounds)
        edge.inset(rim.strokeWidth / 2, rim.strokeWidth / 2)
        if (edge.isEmpty) return

        // Mirror the bottom-right falloff along a 45-degree diagonal.
        val reach = (bounds.width() + bounds.height()) / 2f
        val corner = Color.argb(97, 255, 255, 255)
        val middle = Color.argb(27, 255, 255, 255)
        rim.shader = LinearGradient(
            bounds.left.toFloat(), bounds.top.toFloat(), bounds.left + reach, bounds.top + reach,
            intArrayOf(corner, middle, middle, corner),
            floatArrayOf(0f, 0.45f, 0.55f, 1f), CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val radius = cornerRadius - rim.strokeWidth / 2
        canvas.drawRoundRect(edge, radius, radius, rim)
    }
}
