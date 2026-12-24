package app.olauncher.helper

import android.app.Notification
import app.olauncher.data.ActiveNotification
import app.olauncher.data.Constants
import app.olauncher.data.FilteredNotification
import app.olauncher.data.NotificationContent
import kotlin.math.abs

// Framework constants added after minSdk
private const val CATEGORY_NAVIGATION = "navigation"
private const val CATEGORY_STOPWATCH = "stopwatch"

private const val PROTECTED_FLAGS =
    Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR

private val PROTECTED_CATEGORIES = setOf(
    Notification.CATEGORY_CALL,
    Notification.CATEGORY_ALARM,
    Notification.CATEGORY_TRANSPORT,
    CATEGORY_NAVIGATION,
    CATEGORY_STOPWATCH,
)

// A group summary and its children are posted together, so anything further apart is a separate event
private const val GROUP_WINDOW_MS = 5_000L

/** Calls are always important, whichever app they come from. */
fun isImportantNotification(packageName: String, category: String?, importantApps: Set<String>): Boolean =
    category == Notification.CATEGORY_CALL || packageName in importantApps

/** False for anything the user may be relying on right now: services, media, calls, alarms, timers, navigation. */
fun isSafeToDismiss(
    isClearable: Boolean,
    isOngoing: Boolean,
    flags: Int,
    category: String?,
    isMedia: Boolean,
    isTimer: Boolean,
): Boolean = isClearable
        && !isOngoing
        && flags and PROTECTED_FLAGS == 0
        && category !in PROTECTED_CATEGORIES
        && !isMedia
        && !isTimer

/**
 * Combines the short text with what the expanded notification shows. The short text is kept if the expanded
 * one doesn't include it. A collapsed conversation shows its latest message, so its history is kept apart.
 */
fun getNotificationContent(
    text: String,
    bigText: String,
    messages: List<String>,
    lines: List<String>,
): NotificationContent {
    if (messages.isNotEmpty()) {
        val history = messages.joinToString("\n")
        val full = if (history.includes(text)) history else "$history\n$text"
        // The message itself also names the sender
        val latest = if (messages.last().endsWith(text)) messages.last() else text
        return NotificationContent(latest, if (full == latest) "" else full)
    }
    val expanded = bigText.ifBlank { lines.joinToString("\n") }
    return NotificationContent(
        when {
            expanded.isBlank() -> text
            expanded.includes(text) -> expanded
            else -> "$text\n$expanded"
        }
    )
}

// The short text is often the start of the full one, on a single line and cut off with an ellipsis
private fun String.includes(shortText: String): Boolean {
    val whitespace = Regex("\\s+")
    return replace(whitespace, " ").contains(shortText.replace(whitespace, " ").trim().trimEnd('.', '…'))
}

/** True if a group summary adds nothing to the inbox: it is empty, or its children are already covered. */
fun isRedundantSummary(
    summary: FilteredNotification,
    hasActiveChildren: Boolean,
    inbox: List<FilteredNotification>,
): Boolean = summary.isGroupSummary && (
        hasActiveChildren
                || (summary.title.isBlank() && summary.text.isBlank())
                || inbox.any { !it.isGroupSummary && it.isSameGroupEvent(summary) })

/**
 * Newest first, capped at [Constants.MAX_FILTERED_NOTIFICATIONS]. A repost of the same content replaces the
 * old entry, and so does an update that still includes all of it, e.g. a conversation with one more message.
 * Other content under the same key is kept separately, except that a progress update is replaced by whatever
 * follows it.
 */
fun List<FilteredNotification>.withNotification(new: FilteredNotification): List<FilteredNotification> {
    val kept = filterNot { old ->
        val isRepost = old.key == new.key &&
                (old.isProgress || old.id == new.id || (old.title == new.title && new.includesLinesOf(old)))
        val isSupersededSummary = old.isGroupSummary && !new.isGroupSummary && old.isSameGroupEvent(new)
        isRepost || isSupersededSummary
    }
    return (kept + new)
        .sortedByDescending { it.postTime }
        .take(Constants.MAX_FILTERED_NOTIFICATIONS)
}

/** Newest first, without summaries whose children are also showing. */
fun Collection<ActiveNotification>.withoutRedundantSummaries(): List<ActiveNotification> {
    val groupsWithChildren = filterNot { it.isGroupSummary }.map { it.groupKey }.toSet()
    return filterNot { it.isGroupSummary && (it.title.isBlank() || it.groupKey in groupsWithChildren) }
        .sortedByDescending { it.postTime }
}

private fun FilteredNotification.includesLinesOf(old: FilteredNotification): Boolean =
    fullText == old.fullText
            || (old.fullText.isNotBlank() && "\n$fullText\n".contains("\n${old.fullText}\n"))

private fun FilteredNotification.isSameGroupEvent(other: FilteredNotification): Boolean =
    groupKey == other.groupKey && abs(postTime - other.postTime) <= GROUP_WINDOW_MS
