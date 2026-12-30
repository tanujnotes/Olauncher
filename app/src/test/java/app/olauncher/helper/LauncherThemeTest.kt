package app.olauncher.helper

import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherThemeTest {
    private val day = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_NO
    private val night = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_YES

    @Test
    fun `light stays light when Android switches to night mode`() {
        assertFalse(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_NO, day))
        assertFalse(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_NO, night))
    }

    @Test
    fun `dark stays dark when Android switches to day mode`() {
        assertTrue(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_YES, night))
        assertTrue(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_YES, day))
    }

    @Test
    fun `system follows the night bit regardless of ui mode type`() {
        assertFalse(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, day))
        assertTrue(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, night))
        val car = Configuration.UI_MODE_TYPE_CAR or Configuration.UI_MODE_NIGHT_YES
        assertTrue(usesDarkTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, car))
    }
}
