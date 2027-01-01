package app.olauncher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperDimmerTest {
    @Test
    fun `dark backgrounds and the contrast threshold stay transparent`() {
        assertEquals(0, wallpaperDimAlpha(0f))
        assertEquals(0, wallpaperDimAlpha(0.15f))
        assertEquals(0, wallpaperDimAlpha(0.25f))
    }

    @Test
    fun `dimming increases gradually and never exceeds twenty percent`() {
        val alphas = (0..100).map { wallpaperDimAlpha(it / 100f) }
        assertTrue(alphas.zipWithNext().all { (lower, higher) -> lower <= higher })
        assertTrue(alphas[30] in 1..50)
        assertTrue(alphas[35] in (alphas[30] + 1)..50)
        assertEquals(51, alphas.last())
    }
}
