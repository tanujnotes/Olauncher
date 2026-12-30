package app.olauncher.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerSearchTest {
    private val search = DrawerSearch()

    @Test
    fun `only a fresh edit can launch again after a list refresh`() {
        search.changeQuery("clo", true)
        assertTrue(search.consumeAutoLaunch("clo"))
        assertFalse(search.consumeAutoLaunch("clo"))
        search.changeQuery("", true)
        search.changeQuery("clo", true)
        assertTrue(search.consumeAutoLaunch("clo"))
    }

    @Test
    fun `late results cannot launch or consume a newer search`() {
        search.changeQuery("clo", true)
        search.changeQuery("cloud", true)
        assertFalse(search.consumeAutoLaunch("clo"))
        assertTrue(search.consumeAutoLaunch("cloud"))
    }

    @Test
    fun `leaving the drawer cancels pending launches and restoring text cannot rearm them`() {
        search.changeQuery("clock", true)
        search.cancelAutoLaunch()
        assertFalse(search.consumeAutoLaunch("clock"))
        search.changeQuery("clock", false)
        assertFalse(search.consumeAutoLaunch("clock"))
    }

    @Test
    fun `manual and web searches never auto-launch`() {
        for (text in listOf("", " ", " clock", "!clock")) {
            search.changeQuery(text, true)
            assertFalse(search.consumeAutoLaunch(text))
        }
    }
}
