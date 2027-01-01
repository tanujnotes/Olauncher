package app.olauncher.helper

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class PopupLifecycleTest {
    private class SettingsView : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
    }

    @Test
    fun `destroying the view closes the menu and drops queued clicks after recreation`() {
        val oldView = SettingsView()
        var dismissals = 0
        val oldMenu = PopupLifecycle(oldView.lifecycle) { dismissals++ }
        oldView.lifecycle.currentState = Lifecycle.State.DESTROYED
        assertEquals(1, dismissals)

        val newView = SettingsView()
        val newMenu = PopupLifecycle(newView.lifecycle) {}
        var homeApps = 4
        newMenu.select { homeApps = 6 }
        oldMenu.select { homeApps = 8 }
        assertEquals(6, homeApps)
    }

    @Test
    fun `normal dismissal removes the observer and ignores later taps`() {
        val view = SettingsView()
        val menu = PopupLifecycle(view.lifecycle) { error("Already dismissed") }
        menu.onDismiss()
        assertEquals(0, view.lifecycle.observerCount)
        menu.select { error("Menu is closed") }
        view.lifecycle.currentState = Lifecycle.State.DESTROYED
    }

    @Test
    fun `stopped views ignore clicks while a visible menu can still select`() {
        val view = SettingsView()
        val menu = PopupLifecycle(view.lifecycle) {}
        view.lifecycle.currentState = Lifecycle.State.CREATED
        menu.select { error("View is stopped") }
        view.lifecycle.currentState = Lifecycle.State.RESUMED
        var selections = 0
        menu.select {
            menu.onDismiss()
            selections++
        }
        menu.select { selections++ }
        assertEquals(1, selections)
    }
}
