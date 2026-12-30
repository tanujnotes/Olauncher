package app.olauncher.ui

/** Only a fresh edit can trigger auto-launch. Refreshing the list or resuming cannot. */
internal class DrawerSearch {
    var query = ""
        private set
    private var autoLaunchPending = false

    fun changeQuery(text: String, allowAutoLaunch: Boolean) {
        query = text
        autoLaunchPending = allowAutoLaunch && text.isNotBlank() &&
                !text.startsWith(" ") && !text.startsWith("!")
    }

    fun cancelAutoLaunch() {
        autoLaunchPending = false
    }

    // Consume even when there are multiple matches, before a refresh can narrow them.
    fun consumeAutoLaunch(resultQuery: String): Boolean {
        if (!autoLaunchPending || query != resultQuery) return false
        autoLaunchPending = false
        return true
    }
}
