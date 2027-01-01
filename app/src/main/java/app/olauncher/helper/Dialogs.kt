package app.olauncher.helper

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface.BUTTON_NEUTRAL
import android.content.DialogInterface.BUTTON_POSITIVE
import android.os.Bundle
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.TextView
import androidx.annotation.MenuRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.PopupMenu
import androidx.core.text.getSpans
import androidx.core.view.doOnLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import app.olauncher.R
import app.olauncher.data.Prefs
import app.olauncher.databinding.DialogTitleBinding
import kotlin.math.roundToInt

// Use the original anchor's view lifecycle so a queued click cannot target a recreated view.
internal fun View.trackPopup(dismiss: () -> Unit): PopupLifecycle? {
    val lifecycle = findViewTreeLifecycleOwner()?.lifecycle ?: return null
    if (!isAttachedToWindow || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return null
    return PopupLifecycle(lifecycle, dismiss)
}

internal class PopupLifecycle(
    private val lifecycle: Lifecycle,
    private val dismiss: () -> Unit
) : DefaultLifecycleObserver {
    private var dismissed = false

    init {
        lifecycle.addObserver(this)
    }

    fun onDismiss() {
        dismissed = true
        lifecycle.removeObserver(this)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        dismiss()
    }

    fun select(action: () -> Unit) {
        if (!dismissed && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) action()
    }
}

/**
 * Shows a popup menu hanging off the given edge of this view.
 * PeteOS fork: [gravity] and optional [menuRes] so home/folder menus can
 * anchor to the label edge and build items in code.
 */
fun View.showPopupMenu(
    @MenuRes menuRes: Int = 0,
    gravity: Int = Gravity.END,
    configure: (Menu) -> Unit = {},
    onItemClick: (MenuItem) -> Unit,
) {
    val popup = PopupMenu(context, this, gravity)
    val tracker = trackPopup(popup::dismiss) ?: return
    popup.setOnDismissListener { tracker.onDismiss() }
    if (menuRes != 0) popup.menuInflater.inflate(menuRes, popup.menu)
    configure(popup.menu)
    popup.setOnMenuItemClickListener { item ->
        tracker.select { onItemClick(item) }
        true
    }
    popup.show()
}

/** Native dialog that respects the launcher's status bar setting. */
class OlDialog(context: Context) : AlertDialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val resources = context.resources
        val config = resources.configuration
        // Allow more room for translated titles and paired actions at large font scales.
        val maxWidth = (364 * config.fontScale.coerceIn(1f, 1.4f)).roundToInt()
        val width = (config.screenWidthDp - 48).coerceIn(1, maxWidth)
        val widthPx = (width * resources.displayMetrics.density).roundToInt()
        window?.let { dialogWindow ->
            dialogWindow.setLayout(widthPx, WRAP_CONTENT)
            // Leave room for system insets even when the status bar is hidden after show().
            val maxHeight = (config.screenHeightDp * resources.displayMetrics.density * 0.85f).roundToInt()
            dialogWindow.decorView.doOnLayout { decor ->
                if (decor.height > maxHeight) dialogWindow.setLayout(widthPx, maxHeight)
            }
        }

        val buttons = listOfNotNull(getButton(BUTTON_NEUTRAL), getButton(BUTTON_POSITIVE))
            .filter { it.visibility == View.VISIBLE }
        val buttonSpace = (width - 32) * resources.displayMetrics.density -
            buttons.sumOf { it.paddingLeft + it.paddingRight }
        val textWidth = buttons.sumOf { it.paint.measureText(it.text.toString()).toDouble() }.toFloat()
        if (textWidth > buttonSpace && buttonSpace > 0) {
            for (button in buttons) {
                val size = button.textSize * buttonSpace / textWidth
                button.setTextSize(TypedValue.COMPLEX_UNIT_PX, maxOf(size, 14.dpToPx().toFloat()))
            }
        }

        findViewById<TextView>(android.R.id.message)?.apply {
            setTextAppearance(R.style.OlDialogMessage)
            setLineSpacing(3.dpToPx().toFloat(), 1f)
            setPadding(24.dpToPx(), 4.dpToPx(), 24.dpToPx(), 12.dpToPx())
            if ((text as? Spanned)?.getSpans<ClickableSpan>()?.isNotEmpty() == true) {
                movementMethod = LinkMovementMethod.getInstance()
            }
        }
    }

    fun showRespectingStatusBar() {
        val window = window
        if (window == null || Prefs(context).showStatusBar) {
            show()
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            show()
            window.hideStatusBar()
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        }
    }
}

/** Keep the close control in the title. Android owns the message, scrolling and actions. */
fun Context.createDialog(
    @StringRes title: Int,
    @StringRes action: Int,
    message: CharSequence? = null,
    @StringRes neutral: Int = 0,
    onNeutral: () -> Unit = {},
    onAction: () -> Unit = {},
): OlDialog {
    val dialog = OlDialog(this)
    val binding = DialogTitleBinding.inflate(dialog.layoutInflater)
    binding.tvTitle.setText(title)
    binding.ivClose.setOnClickListener { dialog.dismiss() }
    dialog.setCustomTitle(binding.root)
    dialog.setCanceledOnTouchOutside(true)
    if (message != null) dialog.setMessage(message)
    dialog.setButton(BUTTON_POSITIVE, getText(action)) { _, _ -> onAction() }
    if (neutral != 0) {
        dialog.setButton(BUTTON_NEUTRAL, getText(neutral)) { _, _ -> onNeutral() }
    }
    return dialog
}

/** Title with a close icon, a message and a single action. */
fun Context.showMessageDialog(
    @StringRes title: Int,
    @StringRes message: Int,
    @StringRes action: Int,
    onAction: () -> Unit,
): OlDialog {
    val dialog = createDialog(title, action, message = getText(message), onAction = onAction)
    dialog.showRespectingStatusBar()
    return dialog
}
