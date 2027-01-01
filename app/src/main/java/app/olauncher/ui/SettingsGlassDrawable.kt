package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader.TileMode.CLAMP
import android.graphics.drawable.GradientDrawable

internal fun glassRadiusPx(screenRadiusPx: Int, density: Float): Float {
    val radius = screenRadiusPx - 12f * density
    val maxRadius = 32f * density
    return if (radius < 20f * density) maxRadius else radius.coerceAtMost(maxRadius)
}

/** Clear glass with matching highlights at the top left and bottom right. */
internal class SettingsGlassDrawable(context: Context) : GradientDrawable() {
    private val edge = RectF()
    private val outline = Path()
    private val stroke = Path()
    private var cachedRadius = -1f
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.resources.displayMetrics.density
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        cachedRadius = -1f
        if (bounds.isEmpty) return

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

    fun addOutlineTo(shade: Path, radius: Float) {
        if (cachedRadius != radius) {
            cachedRadius = radius
            edge.set(bounds)
            outline.setGlassShape(edge, radius)
            val inset = rim.strokeWidth / 2
            edge.inset(inset, inset)
            stroke.setGlassShape(edge, (radius - inset).coerceAtLeast(0f))
        }
        shade.addPath(outline)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(stroke, rim)
    }
}

private fun Path.setGlassShape(rect: RectF, radius: Float) {
    rewind()
    if (rect.isEmpty) return
    if (radius == 0f) {
        addRect(rect, Path.Direction.CW)
        return
    }

    // Two mirrored cubics per corner. The first two controls lie on the straight
    // edge for zero curvature there. The halves meet at 45° with equal curvature.
    val r = minOf(radius, rect.width() / 3f, rect.height() / 3f)
    val span = 1.5f * r
    val control = 1.17f * r
    val mid = 0.33f * r
    val tangent = 2f * mid
    val left = rect.left
    val top = rect.top
    val right = rect.right
    val bottom = rect.bottom

    moveTo(left + span, top)
    lineTo(right - span, top)
    cubicTo(right - control, top, right - tangent, top, right - mid, top + mid)
    cubicTo(right, top + tangent, right, top + control, right, top + span)
    lineTo(right, bottom - span)
    cubicTo(right, bottom - control, right, bottom - tangent, right - mid, bottom - mid)
    cubicTo(right - tangent, bottom, right - control, bottom, right - span, bottom)
    lineTo(left + span, bottom)
    cubicTo(left + control, bottom, left + tangent, bottom, left + mid, bottom - mid)
    cubicTo(left, bottom - tangent, left, bottom - control, left, bottom - span)
    lineTo(left, top + span)
    cubicTo(left, top + control, left, top + tangent, left + mid, top + mid)
    cubicTo(left + tangent, top, left + control, top, left + span, top)
    close()
}
