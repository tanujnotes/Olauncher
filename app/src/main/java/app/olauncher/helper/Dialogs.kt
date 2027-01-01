package app.olauncher.helper

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface.BUTTON_NEUTRAL
import android.content.DialogInterface.BUTTON_POSITIVE
import android.os.Bundle
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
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
import app.olauncher.R
import app.olauncher.data.Prefs
import app.olauncher.databinding.DialogTitleBinding
import kotlin.math.roundToInt

/**
 * Shows a popup menu hanging off the end edge of this view.
 * [configure] can tweak items before the menu is shown.
 */
fun View.showPopupMenu(
    @MenuRes menuRes: Int,
    configure: (Menu) -> Unit = {},
    onItemClick: (MenuItem) -> Unit,
): PopupMenu {
    val popup = PopupMenu(context, this, Gravity.END)
    popup.menuInflater.inflate(menuRes, popup.menu)
    configure(popup.menu)
    popup.setOnMenuItemClickListener { item ->
        onItemClick(item)
        true
    }
    popup.show()
    return popup
}

/** Native dialog that respects the launcher's status bar setting. */
class OlDialog(context: Context) : AlertDialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val resources = context.resources
        val width = (resources.configuration.screenWidthDp - 48).coerceIn(1, 364)
        window?.setLayout((width * resources.displayMetrics.density).roundToInt(), WRAP_CONTENT)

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
