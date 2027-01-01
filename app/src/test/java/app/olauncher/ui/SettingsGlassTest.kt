package app.olauncher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsGlassTest {
    @Test
    fun `subtracts 12 dp from the reported pixel radius`() {
        assertEquals(68.5f, glassRadiusPx(100, 2.625f), 0.001f)
    }

    @Test
    fun `missing radius falls back to 32 dp`() {
        assertEquals(84f, glassRadiusPx(0, 2.625f), 0.001f)
    }

    @Test
    fun `panel radius just below 20 dp falls back to 32 dp`() {
        assertEquals(84f, glassRadiusPx(83, 2.625f), 0.001f)
    }

    @Test
    fun `panel radius of exactly 20 dp is preserved`() {
        assertEquals(52.5f, glassRadiusPx(84, 2.625f), 0.001f)
    }
}
