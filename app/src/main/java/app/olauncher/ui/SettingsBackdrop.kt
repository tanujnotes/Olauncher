package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.util.AttributeSet
import android.view.RoundedCorner
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import app.olauncher.R
import app.olauncher.helper.getColorFromAttr

class SettingsBackdrop(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    private val shadePath = Path()
    // Darken only the gaps over the 50% page shade in both themes.
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        val dark = context.getColorFromAttr(R.attr.primaryInverseColor) == Color.BLACK
        alpha = if (dark) 51 else 31 // 20% or 12%
    }
    val outsideShade: Int get() = shade.color
    private var panelRadius = glassRadiusPx(0, resources.displayMetrics.density)
    private var sections = emptyList<Pair<View, SettingsGlassDrawable>>()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Keep the shade edge to edge, but keep each setting close to its value on wide screens.
        val maxWidth = resources.getDimensionPixelSize(R.dimen.settings_max_width)
        val inset = ((MeasureSpec.getSize(widthMeasureSpec) - maxWidth) / 2).coerceAtLeast(0)
        if (paddingLeft != inset) setPadding(inset, paddingTop, inset, paddingBottom)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun setGlassSections(vararg panels: View) {
        setWillNotDraw(false)
        sections = panels.map { panel ->
            panel.background = null
            panel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> invalidate() }
            panel to SettingsGlassDrawable(context)
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sections.isNotEmpty()) {
            // Use one radius for every panel, even when only some corners are reported.
            val screenRadius = maxOf(
                insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0,
                insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0,
                insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
                insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
            )
            val radius = glassRadiusPx(screenRadius, resources.displayMetrics.density)
            if (panelRadius != radius) {
                panelRadius = radius
                invalidate()
            }
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (sections.isEmpty()) return

        shadePath.rewind()
        shadePath.fillType = Path.FillType.EVEN_ODD
        shadePath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        for ((panel, rim) in sections) {
            if (panel.visibility != VISIBLE) continue
            rim.setBounds(panel.left, panel.top, panel.right, panel.bottom)
            rim.addOutlineTo(shadePath, panelRadius)
        }
        canvas.drawPath(shadePath, shade)
        for ((panel, rim) in sections) {
            if (panel.visibility == VISIBLE) rim.draw(canvas)
        }
    }
}
