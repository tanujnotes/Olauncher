package app.olauncher.helper.usageStats

import android.app.usage.UsageEvents
import android.util.Log

/**
 * “…a diminutive Guardian who traveled backward through time…”
 *
 * Guards [EventLogWrapper] against Faulty unmatched close events (per
 * [the documentation](https://codeberg.org/fynngodau/usageDirect/wiki/Event-log-wrapper-scenarios))
 * by seeking backwards through time and scanning for the open event.
 */
internal class UnmatchedCloseEventGuardian(private val events: ForegroundEvents) {

    companion object {
        private const val SCAN_INTERVAL = 1000L * 60 * 60 * 24 // 24 hours
    }

    /**
     * @param event      Event to validate
     * @param queryStart Start of the original query
     * @return Whether the event is valid, or null if the history could not be read.
     */
    fun test(event: UsageEvents.Event, queryStart: Long): Boolean? {
        // Track whether the package is currently in foreground or background
        var open = false // Not open until opened
        // The package's last resumed activity. An app's previous activity is stopped after its next one
        // resumes, so only this activity's ACTIVITY_STOPPED means the package left the foreground
        var resumedClass: String? = null

        val complete = events.read(queryStart - SCAN_INTERVAL, queryStart) { e ->
            if (e.eventType == UsageEvents.Event.DEVICE_STARTUP) {
                // Consider all apps closed after startup according to docs
                open = false
            }

            // Only consider events concerning our package otherwise
            if (event.packageName == e.packageName) {
                when (e.eventType) {
                    // see EventLogWrapper
                    UsageEvents.Event.ACTIVITY_RESUMED, CONTINUE_PREVIOUS_DAY -> {
                        open = true
                        resumedClass = e.className
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED, END_OF_DAY -> {
                        if (e.timeStamp != event.timeStamp) {
                            // Don't flip to 'false' if we're looking at the original event itself
                            open = false
                        }
                    }
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        if (e.timeStamp != event.timeStamp && e.className == resumedClass) {
                            open = false
                        }
                    }
                }
            }
        }

        if (!complete) return null

        val result = if (open) "True" else "Faulty"
        Log.d("Guardian", "Scanned for package ${event.packageName} and determined event to be $result")

        // Event is valid if it was previously opened (within SCAN_INTERVAL)
        return open
    }
}
