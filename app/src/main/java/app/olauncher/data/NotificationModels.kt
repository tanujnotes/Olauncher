package app.olauncher.data

/** A notification that was held back from the system shade and stored in the in-app inbox. */
data class FilteredNotification(
    val key: String,
    val groupKey: String,
    val packageName: String,
    val user: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val isGroupSummary: Boolean = false,
    val isProgress: Boolean = false,
    // Only set when there is more to read than [text], e.g. the earlier messages of a conversation
    val expandedText: String = "",
) {
    val fullText: String get() = expandedText.ifBlank { text }

    // Apps reuse the same key for unrelated notifications, so the key alone is not unique in the inbox
    val id: String get() = "$key|$postTime"
}

/** What a collapsed inbox row shows, and the full text if that is different. */
data class NotificationContent(
    val text: String,
    val expandedText: String = "",
)

/** An important notification that is currently showing in the system shade. */
data class ActiveNotification(
    val key: String,
    val groupKey: String,
    val packageName: String,
    val user: String,
    val appName: String,
    val title: String,
    val postTime: Long,
    val isGroupSummary: Boolean,
    val isAutoCancel: Boolean,
)

data class NotificationApp(
    val packageName: String,
    val label: String,
)
