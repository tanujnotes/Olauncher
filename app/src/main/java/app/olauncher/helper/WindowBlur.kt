package app.olauncher.helper

import android.animation.ValueAnimator
import android.os.Build
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.olauncher.R

/**
 * Apply blur to the launcher's background independently of any dialog's dim layer.
 * Android handles changes in blur availability while Settings is visible.
 */
@RequiresApi(Build.VERSION_CODES.S)
class WindowBlur(private val window: Window) : DefaultLifecycleObserver {

    private val resources = window.context.resources
    private val radius = resources.getDimensionPixelSize(R.dimen.settings_wallpaper_blur_radius)
    private var currentRadius = 0
    private var animator: ValueAnimator? = null

    fun setSettingsVisible(visible: Boolean) {
        animator?.cancel()
        val target = if (visible) radius else 0
        if (currentRadius == target) return
        if (window.context.isSystemAnimationsDisabled()) {
            setRadius(target)
            return
        }
        animator = ValueAnimator.ofInt(currentRadius, target).apply {
            duration = resources.getInteger(android.R.integer.config_shortAnimTime).toLong()
            addUpdateListener { setRadius(it.animatedValue as Int) }
            start()
        }
    }

    private fun setRadius(radius: Int) {
        currentRadius = radius
        window.setBackgroundBlurRadius(radius)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        animator?.cancel()
        // Android can reuse the decor view when a settings change recreates the activity.
        setRadius(0)
    }
}
