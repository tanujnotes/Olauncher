package app.olauncher.data

import android.app.PendingIntent
import android.content.Context
import android.telecom.TelecomManager
import android.util.AtomicFile
import android.util.Log
import app.olauncher.helper.isRedundantSummary
import app.olauncher.helper.withNotification
import app.olauncher.helper.withoutRedundantSummaries
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * The only link between NotificationFilterService and the UI. Holds data only, never a service,
 * activity or fragment. Functions that touch the inbox do file IO, so call them off the main thread.
 *
 * The inbox is a single file in the app's private noBackupFilesDir, so it is left out of backups and device
 * transfers. It keeps the newest [Constants.MAX_FILTERED_NOTIFICATIONS] entries. Nothing here uses the network
 * or logs notification contents.
 */
object NotificationRepository {

    private const val INBOX_FILENAME = "filtered_notifications.json"

    private val lock = Any()
    private var inboxFile: AtomicFile? = null
    private lateinit var prefs: Prefs

    // Pending intents can't be stored on disk. After a restart, opening falls back to launching the app
    private val inboxIntents = mutableMapOf<String, PendingIntent>()
    private val activeIntents = mutableMapOf<String, PendingIntent>()
    private val activeByKey = mutableMapOf<String, ActiveNotification>()

    private val _inbox = MutableStateFlow<List<FilteredNotification>>(emptyList())
    val inbox: StateFlow<List<FilteredNotification>> = _inbox.asStateFlow()

    private val _activeImportant = MutableStateFlow<List<ActiveNotification>>(emptyList())
    val activeImportant: StateFlow<List<ActiveNotification>> = _activeImportant.asStateFlow()

    private val _importantApps = MutableStateFlow<Set<String>>(emptySet())
    val importantApps: StateFlow<Set<String>> = _importantApps.asStateFlow()

    // Keys of opened notifications, for the service to clear from the system shade
    private val _dismissRequests =
        MutableSharedFlow<String>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val dismissRequests: SharedFlow<String> = _dismissRequests.asSharedFlow()

    /** Loads stored state once per process. Safe to call repeatedly. */
    fun init(context: Context) = synchronized(lock) {
        if (inboxFile != null) return@synchronized
        val appContext = context.applicationContext
        prefs = Prefs(appContext)
        if (!prefs.importantAppsInitialized) {
            // Seeded even when not installed, so that installing e.g. WhatsApp later works as expected
            prefs.importantApps = Constants.DEFAULT_IMPORTANT_APPS.toSet()
            prefs.importantAppsInitialized = true
        }
        // Can change later, e.g. when restored on another phone. Added once, so it can still be filtered
        val dialer = getDefaultDialer(appContext)
        if (dialer != null && dialer != prefs.importantDialer) {
            prefs.importantApps += dialer
            prefs.importantDialer = dialer
        }
        _importantApps.value = prefs.importantApps

        // Message contents must not end up in cloud backups or device transfers
        val file = AtomicFile(File(appContext.noBackupFilesDir, INBOX_FILENAME))
        _inbox.value = readInbox(file)
        inboxFile = file
    }

    private fun getDefaultDialer(context: Context): String? = try {
        (context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }

    fun setImportant(packageName: String, important: Boolean) = synchronized(lock) {
        val updated = if (important) prefs.importantApps + packageName else prefs.importantApps - packageName
        prefs.importantApps = updated
        _importantApps.value = updated
    }

    // Inbox

    /** Returns true once the notification is safely on disk (or adds nothing), so it can be dismissed. */
    fun addToInbox(
        notification: FilteredNotification,
        contentIntent: PendingIntent?,
        hasActiveChildren: Boolean,
    ): Boolean = synchronized(lock) {
        val current = _inbox.value
        if (isRedundantSummary(notification, hasActiveChildren, current)) return true
        val updated = current.withNotification(notification)
        // Older than everything in a full inbox, so there is no room for it
        if (updated.none { it.id == notification.id }) return false
        if (!updateInbox(updated)) return false
        if (contentIntent != null) inboxIntents[notification.id] = contentIntent
        true
    }

    fun removeFromInbox(id: String) = synchronized(lock) {
        updateInbox(_inbox.value.filterNot { it.id == id })
    }

    fun clearInbox() = synchronized(lock) {
        updateInbox(emptyList())
    }

    fun getInboxIntent(id: String): PendingIntent? = synchronized(lock) { inboxIntents[id] }

    private fun updateInbox(notifications: List<FilteredNotification>): Boolean {
        val file = inboxFile ?: return false
        if (!writeInbox(file, notifications)) return false
        _inbox.value = notifications
        inboxIntents.keys.retainAll(notifications.map { it.id }.toSet())
        return true
    }

    // Active important notifications

    fun putActive(notification: ActiveNotification, contentIntent: PendingIntent?) = synchronized(lock) {
        activeByKey[notification.key] = notification
        if (contentIntent != null) activeIntents[notification.key] = contentIntent
        else activeIntents.remove(notification.key)
        publishActive()
    }

    fun removeActive(key: String) = synchronized(lock) {
        activeIntents.remove(key)
        if (activeByKey.remove(key) != null) publishActive()
    }

    fun clearActive() = synchronized(lock) {
        activeByKey.clear()
        activeIntents.clear()
        publishActive()
    }

    fun getActiveIntent(key: String): PendingIntent? = synchronized(lock) { activeIntents[key] }

    fun requestDismiss(key: String) {
        _dismissRequests.tryEmit(key)
    }

    private fun publishActive() {
        _activeImportant.value = activeByKey.values.withoutRedundantSummaries()
    }

    // Storage

    private fun readInbox(file: AtomicFile): List<FilteredNotification> {
        return try {
            val array = JSONArray(String(file.readFully(), Charsets.UTF_8))
            List(array.length()) { array.getJSONObject(it).toNotification() }
        } catch (e: FileNotFoundException) {
            // Nothing stored yet. Not checked up front, as only reading recovers an interrupted write
            emptyList()
        } catch (e: Exception) {
            // Not the exception itself, as JSON errors quote the file, which holds message contents
            Log.w("NotificationRepository", "Unable to read inbox: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    private fun writeInbox(file: AtomicFile, notifications: List<FilteredNotification>): Boolean {
        val array = JSONArray()
        notifications.forEach { array.put(it.toJson()) }
        val stream = try {
            file.startWrite()
        } catch (e: IOException) {
            e.printStackTrace()
            return false
        }
        return try {
            stream.write(array.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
            true
        } catch (e: IOException) {
            e.printStackTrace()
            file.failWrite(stream)
            false
        }
    }

    private fun FilteredNotification.toJson() = JSONObject()
        .put("key", key)
        .put("groupKey", groupKey)
        .put("packageName", packageName)
        .put("user", user)
        .put("appName", appName)
        .put("title", title)
        .put("text", text)
        .put("postTime", postTime)
        .put("isGroupSummary", isGroupSummary)
        .put("isProgress", isProgress)
        .put("expandedText", expandedText)

    private fun JSONObject.toNotification() = FilteredNotification(
        key = getString("key"),
        groupKey = getString("groupKey"),
        packageName = getString("packageName"),
        user = getString("user"),
        appName = getString("appName"),
        title = getString("title"),
        text = getString("text"),
        postTime = getLong("postTime"),
        isGroupSummary = optBoolean("isGroupSummary"),
        isProgress = optBoolean("isProgress"),
        expandedText = optString("expandedText"),
    )
}
