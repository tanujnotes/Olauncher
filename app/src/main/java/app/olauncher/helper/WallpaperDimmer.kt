package app.olauncher.helper

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.app.WallpaperManager.FLAG_SYSTEM
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.annotation.RequiresApi
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.pow
import kotlin.math.roundToInt

@RequiresApi(Build.VERSION_CODES.O_MR1)
class WallpaperDimmer(private val host: View) : DefaultLifecycleObserver {
    private val manager = WallpaperManager.getInstance(host.context)
    private var initialRead: Job? = null
    private val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
        if (which and FLAG_SYSTEM != 0) {
            // A wallpaper change supersedes any in-flight snapshot.
            initialRead?.cancel()
            applyColors(colors)
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        initialRead = owner.lifecycleScope.launch {
            val colors = withContext(Dispatchers.IO) { manager.getWallpaperColors(FLAG_SYSTEM) }
            applyColors(colors)
        }
    }

    private fun applyColors(colors: WallpaperColors?) {
        // Android exposes representative colors, not the pixels behind individual labels.
        val brightest = colors?.run {
            maxOf(primaryColor.luminance(), secondaryColor?.luminance() ?: 0f, tertiaryColor?.luminance() ?: 0f)
        } ?: 0f
        val alpha = wallpaperDimAlpha(brightest)
        if (alpha == 0) host.background = null
        else host.setBackgroundColor(Color.argb(alpha, 0, 0, 0))
    }

    override fun onDestroy(owner: LifecycleOwner) {
        manager.removeOnColorsChangedListener(listener)
    }
}

internal fun wallpaperDimAlpha(luminance: Float): Int {
    // White text has 3.5:1 contrast at relative luminance 0.25. Approximate sRGB
    // gamma to convert the required luminance reduction to black overlay opacity.
    if (luminance <= 0.25f) return 0
    val opacity = 1.0 - (0.25 / luminance).pow(1.0 / 2.2)
    return (255 * opacity.coerceAtMost(0.20)).roundToInt()
}
