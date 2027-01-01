package app.olauncher.ui

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.transition.TransitionValues
import android.transition.Visibility
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.annotation.Keep

@Keep
class SettingsMenuTransition(context: Context, attrs: AttributeSet) : Visibility(context, attrs) {
    override fun onAppear(
        sceneRoot: ViewGroup, view: View, startValues: TransitionValues?, endValues: TransitionValues?
    ): Animator = animateMenu(view, 0.93f, 1f, 0f, 1f, 180)

    override fun onDisappear(
        sceneRoot: ViewGroup, view: View, startValues: TransitionValues?, endValues: TransitionValues?
    ): Animator = animateMenu(view, 1f, 0.98f, 1f, 0f, 110)

    private fun animateMenu(
        view: View, fromScale: Float, toScale: Float, fromAlpha: Float, toAlpha: Float, durationMs: Long
    ): Animator {
        // PopupWindow supplies the anchor bounds relative to the popup, even when it opens above.
        epicenter?.let { anchor ->
            view.pivotX = anchor.exactCenterX().coerceIn(0f, view.width.toFloat())
            view.pivotY = anchor.exactCenterY().coerceIn(0f, view.height.toFloat())
        }
        return ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, fromScale, toScale),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, fromScale, toScale),
            PropertyValuesHolder.ofFloat(View.ALPHA, fromAlpha, toAlpha)
        ).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.5f)
        }
    }
}
