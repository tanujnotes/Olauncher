package app.olauncher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsGlassTest {
    @Test
    fun `subtracts 12 dp from the reported pixel radius`() {
        assertEquals(68.5f, glassRadiusPx(100, 2.625f), 0.001f)
    }

    @Test
    fun `missing radius falls back to 24 dp`() {
        assertEquals(63f, glassRadiusPx(0, 2.625f), 0.001f)
    }

    @Test
    fun `small screen corners give square panels`() {
        assertEquals(0f, glassRadiusPx(16, 2f), 0.001f)
    }
}
