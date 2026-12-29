package app.olauncher.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.view.Gravity
import app.olauncher.helper.isPrivateSpaceProfile
import org.json.JSONArray
import org.json.JSONObject

/** Read-only, same-device handoff to Pro's first-run setup. No preference file is shared. */
class SetupProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "setup.v1") return null
        val app = context ?: return null
        // Android validates callingPackage against the Binder UID. Do this before clearing it.
        if (callingPackage != "app.prolauncher" || !canShareWithPro(app)) return null
        val token = Binder.clearCallingIdentity()
        return try {
            val prefs = Prefs(app)
            if (prefs.firstOpen) return null
            val snapshot = setup(app, prefs).toString()
            if (snapshot.length > 120_000) return null
            Bundle().apply { putString("setup", snapshot) }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun canShareWithPro(app: Context): Boolean {
        val pm = app.packageManager
        if (pm.checkSignatures(Process.myUid(), Binder.getCallingUid()) == PackageManager.SIGNATURE_MATCH) {
            return true
        }
        // Play can sign the two apps with different keys. Only trust an install initiated
        // by the system Play Store, never a caller-supplied package or installer-of-record.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            val source = pm.getInstallSourceInfo("app.prolauncher")
            source.initiatingPackageName == "com.android.vending" &&
                pm.getApplicationInfo("com.android.vending", 0).flags and ApplicationInfo.FLAG_SYSTEM != 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun setup(app: Context, prefs: Prefs): JSONObject = with(prefs) {
        val current = Process.myUserHandle().toString()
        val profiles = app.getSystemService(UserManager::class.java).userProfiles
            .filterNot { isPrivateSpaceProfile(app, it) }
        val users = profiles.map { it.toString() }.toSet()
        val launcher = app.getSystemService(LauncherApps::class.java)
        val names = JSONObject()
        for (profile in profiles) {
            val activities = try {
                launcher.getActivityList(null, profile)
            } catch (_: SecurityException) {
                continue
            }
            for (activity in activities) {
                val pkg = activity.componentName.packageName
                val name = getAppRenameLabel(pkg)
                if (name.isNotBlank()) names.put(pkg, name.take(200))
            }
        }
        val hidden = hiddenApps.map { if ('|' in it) it else "$it|$current" }
            .filter { it.substringAfter('|') in users }

        fun target(pkg: String, activity: String?, user: String): JSONObject? {
            val profile = user.ifBlank { current }
            if (pkg.isBlank() || profile !in users) return null
            return JSONObject().put("pkg", pkg).put("activity", activity.orEmpty()).put("user", profile)
        }
        val home = JSONArray()
        for (slot in 1..homeAppsNum.coerceIn(0, 8)) {
            if (getIsShortcut(slot)) continue
            val item = target(getAppPackage(slot), getAppActivityClassName(slot), getAppUser(slot))
                ?: continue
            home.put(item.put("name", getAppName(slot).take(200)))
        }

        JSONObject()
            .put("version", 1)
            .put("home", home)
            .put("hidden", JSONArray(hidden))
            .put("names", names)
            .put("alignment", when (homeAlignment) {
                Gravity.END -> "right"
                Gravity.CENTER -> "center"
                else -> "left"
            })
            .put("dateTime", dateTimeVisibility)
            .put("statusBar", showStatusBar)
            .put("keyboard", autoShowKeyboard)
            .put("clock", target(clockAppPackage, clockAppClassName, clockAppUser))
            .put("calendar", target(calendarAppPackage, calendarAppClassName, calendarAppUser))
            .put("screenTime", target(screenTimeAppPackage, screenTimeAppClassName, screenTimeAppUser))
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
