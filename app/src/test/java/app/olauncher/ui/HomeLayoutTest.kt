package app.olauncher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    @Test
    fun `preserves the selected size and normal spacing when there is room`() {
        assertEquals(HomeRow(12, 1f), fitHomeRow(90, 48f, 12))
    }

    @Test
    fun `removes padding before reducing text size`() {
        assertEquals(HomeRow(3, 1f), fitHomeRow(55, 48f, 12))
        assertEquals(HomeRow(0, 1f), fitHomeRow(48, 48f, 12))
    }

    @Test
    fun `all eight labels fit below the clock in a short window`() {
        val available = 411 - 190 - 48
        val row = fitHomeRow(available / 8, 56f, 12)
        assertEquals(0, row.padding)
        assertTrue(row.scale > 0 && 8 * (56 * row.scale + 2) <= available)
    }
}
