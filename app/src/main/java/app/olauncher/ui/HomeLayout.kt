package app.olauncher.ui

import android.content.Context
import android.graphics.Paint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import app.olauncher.R

/** Keep home slots between the clock and the bottom controls on short displays. */
class HomeLayout(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private val apps by lazy { findViewById<LinearLayout>(R.id.homeAppsLayout) }
    private val topViews by lazy {
        listOf(findViewById<View>(R.id.dateTimeLayout), findViewById(R.id.tvScreenTime))
    }
    private val bottomViews by lazy {
        listOf(findViewById<View>(R.id.firstRunTips), findViewById(R.id.setDefaultLauncher))
    }
    private val originalTop by lazy { apps.paddingTop }
    private val originalBottom by lazy { apps.paddingBottom }
    private val textSize = resources.getDimension(R.dimen.text_large)
    private val line by lazy {
        val metrics = Paint((apps.getChildAt(0) as TextView).paint).apply {
            textSize = this@HomeLayout.textSize
        }.fontMetricsInt
        (metrics.bottom - metrics.top).toFloat()
    }
    private val padding = resources.getDimensionPixelSize(R.dimen.home_app_padding_vertical)
    private val gap = (8 * resources.displayMetrics.density).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val slots = apps.children.filterIsInstance<TextView>().filter { it.isVisible }.toList()
        if (slots.isEmpty()) return

        val top = topViews.maxOf {
            if (it.isVisible) (it.layoutParams as LayoutParams).topMargin + it.measuredHeight + gap else 0
        }
        val bottom = bottomViews.maxOf {
            if (it.isVisible) (it.layoutParams as LayoutParams).bottomMargin + it.measuredHeight + gap else 0
        }
        val bottomInset = maxOf(originalBottom, bottom, gap * 4)
        val topInset = maxOf(originalTop, top)
        val available = (measuredHeight - topInset - bottomInset).coerceAtLeast(0) / slots.size
        val row = fitHomeRow(available, line, padding)
        val size = textSize * row.scale
        if (apps.paddingTop == topInset && apps.paddingBottom == bottomInset &&
            slots.all { it.paddingTop == row.padding && it.textSize == size && it.maxLines == 1 }
        ) return

        apps.updatePadding(top = topInset, bottom = bottomInset)
        for (label in slots) {
            if (label.maxLines != 1) {
                label.maxLines = 1
                label.ellipsize = TextUtils.TruncateAt.END
            }
            label.updatePadding(top = row.padding, bottom = row.padding)
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

internal data class HomeRow(val padding: Int, val scale: Float)

internal fun fitHomeRow(available: Int, lineHeight: Float, padding: Int): HomeRow {
    // Remove spare padding before scaling text. Allow two pixels for font metric rounding.
    if (available >= lineHeight) {
        return HomeRow(minOf(padding, ((available - lineHeight) / 2).toInt()), 1f)
    }
    return HomeRow(0, ((available - 2) / lineHeight).coerceAtLeast(0.1f))
}
