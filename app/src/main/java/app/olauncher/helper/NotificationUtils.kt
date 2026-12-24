package app.olauncher.helper

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.LocaleManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.provider.Telephony
import androidx.core.app.NotificationManagerCompat
import app.olauncher.R
import app.olauncher.data.Constants
import app.olauncher.data.NotificationApp
import app.olauncher.data.Prefs
import java.text.Collator

fun Context.isNotificationAccessGranted(): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

fun Context.openNotificationAccessSettings() {
    try {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    } catch (e: Exception) {
        e.printStackTrace()
        showToast(R.string.unable_to_open_app)
    }
}

fun getNotificationAppName(
    context: Context,
    prefs: Prefs,
    packageName: String,
    user: UserHandle = Process.myUserHandle(),
): String {
    prefs.getAppRenameLabel(packageName).takeIf { it.isNotBlank() }?.let { return it }
    val packageManager = context.packageManager
    return try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (e: Exception) {
        // Not installed for this user, e.g. a work profile app
        try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                packageManager.getApplicationLabel(launcherApps.getApplicationInfo(packageName, 0, user)).toString()
            else launcherApps.getActivityList(packageName, user).first().label.toString()
        } catch (e: Exception) {
            packageName
        }
    }
}

/**
 * True unless the profile is known not to be the private space. The system hides the private space from
 * apps that aren't the default launcher, so a profile it tells nothing about has to be treated as private.
 */
fun mayBePrivateSpace(context: Context, user: UserHandle): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
    return try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcherApps.getLauncherUserInfo(user) == null || isPrivateSpaceProfile(context, user)
    } catch (e: Exception) {
        e.printStackTrace()
        true
    }
}

/**
 * Since Android 15 the system replaces the text of sensitive notifications, e.g. one-time codes, with a
 * placeholder before listeners get them. Returns that placeholder, or null if there is none.
 */
// The locale is only used to look up a system string, not to change the language of the app
@SuppressLint("DiscouragedApi", "AppBundleLocaleChanges")
fun getRedactedNotificationText(context: Context): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
    return try {
        // The system uses its own language, which can differ from the one set for this app
        val systemLocales = context.getSystemService(LocaleManager::class.java).systemLocales
        val resources = context
            .createConfigurationContext(Configuration().apply { setLocales(systemLocales) })
            .resources
        val id = resources.getIdentifier("redacted_notification_message", "string", "android")
        if (id == 0) null else resources.getString(id).takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

/** Opens what the notification points to, or just its app if that's gone. Returns false if neither works. */
fun openNotification(context: Context, contentIntent: PendingIntent?, packageName: String, userString: String): Boolean {
    if (contentIntent != null) {
        try {
            contentIntent.send(context, 0, null, null, null, null, getPendingIntentOptions())
            return true
        } catch (e: PendingIntent.CanceledException) {
            e.printStackTrace()
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }
    return launchPackage(context, packageName, getUserHandleFromString(context, userString))
}

// Since Android 14 the sender has to explicitly allow a pending intent to start an activity
private fun getPendingIntentOptions(): Bundle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
    @Suppress("DEPRECATION")
    return ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        .toBundle()
}

private fun launchPackage(context: Context, packageName: String, user: UserHandle): Boolean {
    try {
        if (user == Process.myUserHandle()) {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val activity = launcherApps.getActivityList(packageName, user).firstOrNull() ?: return false
            launcherApps.startMainActivity(activity.componentName, user, null, null)
        }
        return true
    } catch (e: Exception) {
        e.printStackTrace()
        return false
    }
}

/**
 * All launchable apps, plus installed ones without a launcher icon that matter here: call and
 * messaging apps, and [extraPackages]. Important apps first, then alphabetical.
 */
fun getNotificationApps(
    context: Context,
    prefs: Prefs,
    importantApps: Set<String>,
    extraPackages: Set<String>,
): List<NotificationApp> {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val labels = mutableMapOf<String, String>()
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    val profiles = userManager.userProfiles.filterNot { isPrivateSpaceProfile(context, it) }
    for (profile in profiles) {
        try {
            for (app in launcherApps.getActivityList(null, profile)) {
                val packageName = app.applicationInfo.packageName
                if (packageName in labels) continue
                labels[packageName] = prefs.getAppRenameLabel(packageName).ifBlank { app.label.toString() }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    val defaultSmsApp = try {
        Telephony.Sms.getDefaultSmsPackage(context)
    } catch (e: Exception) {
        null
    }
    for (packageName in Constants.DEFAULT_IMPORTANT_APPS.toSet() + importantApps + extraPackages + setOfNotNull(defaultSmsApp)) {
        if (packageName in labels) continue
        val profile = profiles.firstOrNull { isPackagePresent(context, launcherApps, packageName, it) } ?: continue
        labels[packageName] = getNotificationAppName(context, prefs, packageName, profile)
    }

    val collator = Collator.getInstance()
    return labels
        .filterKeys { it != context.packageName }
        .map { NotificationApp(it.key, it.value) }
        .sortedWith(compareByDescending<NotificationApp> { it.packageName in importantApps }
            .thenBy(collator) { it.label })
}

private fun isPackagePresent(
    context: Context,
    launcherApps: LauncherApps,
    packageName: String,
    user: UserHandle,
): Boolean = try {
    if (user == Process.myUserHandle()) context.packageManager.getApplicationInfo(packageName, 0).enabled
    else Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && launcherApps.getApplicationInfo(packageName, 0, user).enabled
} catch (e: Exception) {
    false
}
