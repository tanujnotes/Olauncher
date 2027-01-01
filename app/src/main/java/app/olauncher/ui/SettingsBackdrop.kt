package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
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
    private var sections = emptyList<Pair<View, SettingsGlassDrawable>>()

    fun setGlassSections(vararg panels: View) {
        setWillNotDraw(false)
        sections = panels.map { panel ->
            panel.background = null
            panel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> invalidate() }
            panel to SettingsGlassDrawable(context)
        }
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
            val radius = rim.cornerRadius
            shadePath.addRoundRect(
                panel.left.toFloat(), panel.top.toFloat(), panel.right.toFloat(), panel.bottom.toFloat(),
                radius, radius, Path.Direction.CW
            )
        }
        canvas.drawPath(shadePath, shade)
        for ((panel, rim) in sections) {
            if (panel.visibility == VISIBLE) rim.draw(canvas)
        }
    }
}
