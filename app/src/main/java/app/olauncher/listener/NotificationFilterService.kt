package app.olauncher.listener

import android.app.Notification
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import app.olauncher.data.ActiveNotification
import app.olauncher.data.Constants
import app.olauncher.data.FilteredNotification
import app.olauncher.data.NotificationRepository
import app.olauncher.data.Prefs
import app.olauncher.helper.getNotificationAppName
import app.olauncher.helper.getNotificationContent
import app.olauncher.helper.getRedactedNotificationText
import app.olauncher.helper.isImportantNotification
import app.olauncher.helper.isSafeToDismiss
import app.olauncher.helper.mayBePrivateSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Leaves notifications from important apps, and all calls, alone. Moves the rest from the system shade to the
 * in-app inbox. Talks to the UI only through [NotificationRepository].
 *
 * A filtered notification is dismissed only once it is stored. These always stay in the shade:
 * - ongoing or non-clearable ones, calls, alarms, media, timers and navigation
 * - ones without readable text, or whose text the system has hidden, e.g. one-time codes on Android 15+
 * - ones from the private space, which are not stored either
 *
 * Runs only while the user has granted notification access, which is off by default. Notification contents
 * are never logged and never leave the device.
 */
class NotificationFilterService : NotificationListenerService() {

    // One thread, so notifications are handled in the order they arrive and file IO stays off the main thread
    private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + worker)
    private lateinit var prefs: Prefs

    // Only touched on the worker thread
    private val pendingDismissals = mutableMapOf<String, Job>()

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        scope.launch {
            NotificationRepository.init(applicationContext)
            // On its own dispatcher, as collecting never completes
            scope.launch(Dispatchers.Default) {
                NotificationRepository.importantApps.drop(1).collect { refreshActive() }
            }
        }
        scope.launch(Dispatchers.Default) {
            NotificationRepository.dismissRequests.collect { dismiss(it) }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Catch up on whatever was posted while the service was not running
        scope.launch {
            NotificationRepository.clearActive()
            getActive().forEach { process(it) }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        scope.launch { NotificationRepository.clearActive() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        scope.launch { process(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        scope.launch {
            pendingDismissals.remove(key)?.cancel()
            NotificationRepository.removeActive(key)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        worker.close()
        NotificationRepository.clearActive()
        super.onDestroy()
    }

    private fun process(sbn: StatusBarNotification) {
        try {
            pendingDismissals.remove(sbn.key)?.cancel()
            if (isIgnored(sbn)) return
            if (isImportant(sbn)) processImportant(sbn)
            else {
                // May have been important when it was first posted
                NotificationRepository.removeActive(sbn.key)
                processFiltered(sbn)
            }
        } catch (e: Exception) {
            // If anything goes wrong the notification simply stays in the system shade
            logFailure(e)
        }
    }

    // Private space contents must not be readable from the inbox once the space is locked
    private fun isIgnored(sbn: StatusBarNotification): Boolean =
        sbn.packageName == packageName
                || (sbn.user != Process.myUserHandle() && mayBePrivateSpace(this, sbn.user))

    private fun isImportant(sbn: StatusBarNotification): Boolean = isImportantNotification(
        sbn.packageName, sbn.notification.category, NotificationRepository.importantApps.value
    )

    private fun processImportant(sbn: StatusBarNotification) {
        val isCall = sbn.notification.category == Notification.CATEGORY_CALL
        if (sbn.isOngoing && !isCall) {
            NotificationRepository.removeActive(sbn.key)
            return
        }
        NotificationRepository.putActive(
            ActiveNotification(
                key = sbn.key,
                groupKey = sbn.groupKey,
                packageName = sbn.packageName,
                user = sbn.user.toString(),
                appName = getNotificationAppName(this, prefs, sbn.packageName, sbn.user),
                title = sbn.notification.getTitle(),
                postTime = sbn.postTime,
                isGroupSummary = sbn.isGroupSummary(),
                isAutoCancel = sbn.notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            ),
            sbn.notification.contentIntent
        )
        // If the service was destroyed meanwhile, nothing would remove this later
        if (!scope.isActive) NotificationRepository.removeActive(sbn.key)
    }

    // What can't be dismissed stays in the shade, so it isn't duplicated in the inbox
    private fun processFiltered(sbn: StatusBarNotification) {
        if (!isSafeToDismiss(sbn)) return

        val notification = sbn.notification
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        // The standard title of a group chat includes the latest sender, so it changes with every message
        val title = messagingStyle?.conversationTitle?.toString()?.trim().orEmpty()
            .take(Constants.MAX_NOTIFICATION_TITLE_LENGTH)
            .ifBlank { notification.getTitle() }
        val shortText = notification.getText(Notification.EXTRA_TEXT)
        val bigText = notification.getText(Notification.EXTRA_BIG_TEXT)
        val lines = notification.getTextLines()
        val messages = messagingStyle?.messages.orEmpty().filterNot { it.text.isNullOrBlank() }

        val redactedText = getRedactedNotificationText(this)
        val allTexts = listOf(shortText, bigText) + lines + messages.map { it.text.toString().trim() }
        if (redactedText != null && redactedText.trim() in allTexts) return

        val content = getNotificationContent(
            text = shortText,
            bigText = bigText,
            messages = messages.map { message ->
                val text = message.text.toString().trim()
                // Messages without a sender are the user's own
                val sender = (message.person ?: messagingStyle?.user)?.name?.toString().orEmpty()
                if (sender.isBlank() || sender == title) text else "$sender: $text"
            },
            lines = lines,
        )
        // Without readable content, e.g. a custom layout or a hidden one-time code, dismissing would lose it
        if (!sbn.isGroupSummary() && title.isBlank() && content.text.isBlank()) return
        // Too long to store in full, so dismissing would lose the rest
        if (maxOf(content.text.length, content.expandedText.length) > Constants.MAX_NOTIFICATION_TEXT_LENGTH) return

        val isProgress = notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0
        val stored = NotificationRepository.addToInbox(
            FilteredNotification(
                key = sbn.key,
                groupKey = sbn.groupKey,
                packageName = sbn.packageName,
                user = sbn.user.toString(),
                appName = getNotificationAppName(this, prefs, sbn.packageName, sbn.user),
                title = title,
                text = content.text,
                postTime = sbn.postTime,
                isGroupSummary = sbn.isGroupSummary(),
                isProgress = isProgress,
                expandedText = content.expandedText,
            ),
            contentIntent = notification.contentIntent,
            hasActiveChildren = getActiveChildren(sbn).isNotEmpty(),
        )
        if (!stored) return
        if (isProgress) dismissFiltered(sbn) else dismissWhenSettled(sbn)
    }

    private fun getActiveChildren(sbn: StatusBarNotification): List<StatusBarNotification> =
        if (sbn.isGroupSummary()) getActive().filter { it.groupKey == sbn.groupKey && !it.isGroupSummary() }
        else emptyList()

    // Dismissing a summary also dismisses its children, so keep it while any of them must stay or isn't in
    // the inbox, e.g. one posted while the app was still important
    private fun dismissFiltered(sbn: StatusBarNotification) {
        val inbox = NotificationRepository.inbox.value
        val canDismiss = getActiveChildren(sbn).all { child ->
            !isImportant(child) && isSafeToDismiss(child)
                    && inbox.any { it.key == child.key && it.postTime == child.postTime }
        }
        if (canDismiss) dismiss(sbn.key)
    }

    // Dismissing works by key, so it would also drop an update that is on its way but not delivered yet.
    // Chat apps post such updates in bursts, so wait for a short pause first
    private fun dismissWhenSettled(sbn: StatusBarNotification) {
        pendingDismissals[sbn.key] = scope.launch {
            delay(Constants.NOTIFICATION_DISMISS_DELAY_MS)
            pendingDismissals.remove(sbn.key)
            dismissFiltered(sbn)
        }
    }

    private fun isSafeToDismiss(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification.extras
        return isSafeToDismiss(
            isClearable = sbn.isClearable,
            isOngoing = sbn.isOngoing,
            flags = sbn.notification.flags,
            category = sbn.notification.category,
            isMedia = extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
            isTimer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER),
        )
    }

    // The important apps changed: update what home shows, without touching what's already in the shade
    private fun refreshActive() {
        scope.launch {
            NotificationRepository.clearActive()
            getActive().forEach {
                try {
                    if (!isIgnored(it) && isImportant(it)) processImportant(it)
                } catch (e: Exception) {
                    logFailure(e)
                }
            }
        }
    }

    // Both calls throw if the listener has just been disconnected

    private fun getActive(): List<StatusBarNotification> = try {
        activeNotifications?.filterNotNull().orEmpty()
    } catch (e: Exception) {
        e.printStackTrace()
        emptyList()
    }

    private fun dismiss(key: String) {
        try {
            cancelNotification(key)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun StatusBarNotification.isGroupSummary(): Boolean =
        notification.flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun Notification.getTitle(): String =
        getText(Notification.EXTRA_TITLE).take(Constants.MAX_NOTIFICATION_TITLE_LENGTH)

    private fun Notification.getText(key: String): String =
        extras.getCharSequence(key)?.toString()?.trim().orEmpty()

    private fun Notification.getTextLines(): List<String> =
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty()
            .mapNotNull { line: CharSequence? -> line?.toString()?.trim()?.takeIf { it.isNotEmpty() } }

    // Not the exception itself, as its message could quote the notification
    private fun logFailure(e: Exception) {
        Log.w("NotificationFilter", "Unable to process notification: ${e.javaClass.simpleName}")
    }
}
