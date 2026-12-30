package app.olauncher.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * PeteOS fork feature: folders occupying a home-screen slot (1-8).
 * Stored as JSON in its own SharedPreferences file so upstream Prefs
 * stays untouched and existing settings are never migrated.
 */
data class FolderApp(
    val name: String,
    val packageName: String,
    val activityClassName: String,
    val user: String,
    val isShortcut: Boolean,
    val shortcutId: String,
)

data class HomeFolder(
    var name: String,
    val apps: MutableList<FolderApp> = mutableListOf(),
)

class HomeFolders(context: Context) {
    private val prefs = context.getSharedPreferences("peteos_folders", Context.MODE_PRIVATE)

    fun get(slot: Int): HomeFolder? {
        val json = prefs.getString("folder_$slot", null) ?: return null
        return try {
            val obj = JSONObject(json)
            val apps = mutableListOf<FolderApp>()
            val array = obj.optJSONArray("apps") ?: JSONArray()
            for (i in 0 until array.length()) {
                val a = array.getJSONObject(i)
                apps.add(
                    FolderApp(
                        name = a.optString("name"),
                        packageName = a.optString("package"),
                        activityClassName = a.optString("activity"),
                        user = a.optString("user"),
                        isShortcut = a.optBoolean("shortcut"),
                        shortcutId = a.optString("shortcutId"),
                    )
                )
            }
            HomeFolder(name = obj.optString("name", "Folder"), apps = apps)
        } catch (_: Exception) {
            null
        }
    }

    fun save(slot: Int, folder: HomeFolder?) {
        if (folder == null) {
            prefs.edit { remove("folder_$slot") }
            return
        }
        val array = JSONArray()
        folder.apps.forEach { a ->
            array.put(
                JSONObject()
                    .put("name", a.name)
                    .put("package", a.packageName)
                    .put("activity", a.activityClassName)
                    .put("user", a.user)
                    .put("shortcut", a.isShortcut)
                    .put("shortcutId", a.shortcutId)
            )
        }
        val json = JSONObject().put("name", folder.name).put("apps", array).toString()
        prefs.edit { putString("folder_$slot", json) }
    }

    fun swap(first: Int, second: Int) {
        if (first == second) return
        val firstFolder = get(first)
        save(first, get(second))
        save(second, firstFolder)
    }
}
