package app.olauncher.ui

import android.view.Gravity
import app.olauncher.R
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsAlignmentTest {
    @Test
    fun `horizontal alignment gravities map to expected labels`() {
        assertEquals(R.string.left, SettingsFragment.alignmentLabelRes(Gravity.START))
        assertEquals(R.string.center, SettingsFragment.alignmentLabelRes(Gravity.CENTER))
        assertEquals(R.string.right, SettingsFragment.alignmentLabelRes(Gravity.END))
    }

    @Test
    fun `unexpected gravity falls back to left`() {
        assertEquals(R.string.left, SettingsFragment.alignmentLabelRes(Gravity.NO_GRAVITY))
    }
}
