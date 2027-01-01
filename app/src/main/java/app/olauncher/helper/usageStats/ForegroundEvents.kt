package app.olauncher.helper.usageStats

import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.os.BadParcelableException
import android.os.Build

internal const val END_OF_DAY = 3
internal const val CONTINUE_PREVIOUS_DAY = 4

private fun UsageStatsManager.queryForegroundEvents(start: Long, end: Long): UsageEvents? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        return queryEvents(start, end)
    }

    // Limit the list transferred over Binder to the events used by both scans.
    // The SDK hides the two day rollover constants, but they are valid event types.
    @SuppressLint("WrongConstant")
    val query = UsageEventsQuery.Builder(start, end)
        .setEventTypes(
            UsageEvents.Event.ACTIVITY_RESUMED,
            UsageEvents.Event.ACTIVITY_PAUSED,
            UsageEvents.Event.ACTIVITY_STOPPED,
            END_OF_DAY,
            CONTINUE_PREVIOUS_DAY,
            UsageEvents.Event.DEVICE_SHUTDOWN,
            UsageEvents.Event.DEVICE_STARTUP
        )
        .build()
    return queryEvents(query)
}

internal typealias NextEvent = (UsageEvents.Event) -> Boolean

internal class ForegroundEvents(private val query: (Long, Long) -> NextEvent?) {
    constructor(manager: UsageStatsManager) : this({ start, end ->
        manager.queryForegroundEvents(start, end)?.let { it::getNextEvent }
    })

    // Android can fail to unmarshal the list during queryEvents or while reading an event.
    // A failed scan is different from an empty one. Discard any partial results.
    inline fun read(start: Long, end: Long, onEvent: (UsageEvents.Event) -> Unit): Boolean {
        try {
            val next = query(start, end) ?: return false
            val event = UsageEvents.Event()
            while (next(event)) onEvent(event)
            return true
        } catch (_: BadParcelableException) {
            return false
        } catch (_: SecurityException) {
            // Usage access was revoked after the permission check.
            return false
        }
    }
}
