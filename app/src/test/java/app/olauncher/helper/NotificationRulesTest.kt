package app.olauncher.helper

import android.app.Notification
import app.olauncher.data.ActiveNotification
import app.olauncher.data.Constants
import app.olauncher.data.FilteredNotification
import app.olauncher.data.NotificationContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRulesTest {

    private fun filtered(
        key: String = "key",
        title: String = "title",
        text: String = "text",
        postTime: Long = 0,
        groupKey: String = "group",
        isGroupSummary: Boolean = false,
        isProgress: Boolean = false,
    ) = FilteredNotification(key, groupKey, "app", "user", "App", title, text, postTime, isGroupSummary, isProgress)

    private fun active(key: String, postTime: Long, groupKey: String, isGroupSummary: Boolean = false) =
        ActiveNotification(key, groupKey, "app", "user", "App", "title", postTime, isGroupSummary, false)

    private fun safeToDismiss(
        isClearable: Boolean = true,
        isOngoing: Boolean = false,
        flags: Int = 0,
        category: String? = null,
        isMedia: Boolean = false,
        isTimer: Boolean = false,
    ) = isSafeToDismiss(isClearable, isOngoing, flags, category, isMedia, isTimer)

    @Test
    fun `only listed apps and calls are important`() {
        assertTrue(isImportantNotification("a", null, setOf("a")))
        assertFalse(isImportantNotification("b", Notification.CATEGORY_MESSAGE, setOf("a")))
        assertTrue(isImportantNotification("b", Notification.CATEGORY_CALL, setOf("a")))
    }

    @Test
    fun `ordinary notifications can be dismissed`() {
        assertTrue(safeToDismiss())
        assertTrue(safeToDismiss(flags = Notification.FLAG_AUTO_CANCEL, category = Notification.CATEGORY_SOCIAL))
    }

    @Test
    fun `protected notifications are never dismissed`() {
        assertFalse(safeToDismiss(isClearable = false))
        assertFalse(safeToDismiss(isOngoing = true))
        assertFalse(safeToDismiss(flags = Notification.FLAG_FOREGROUND_SERVICE))
        assertFalse(safeToDismiss(category = Notification.CATEGORY_ALARM))
        assertFalse(safeToDismiss(category = Notification.CATEGORY_TRANSPORT))
        assertFalse(safeToDismiss(category = "navigation"))
        assertFalse(safeToDismiss(isMedia = true))
        assertFalse(safeToDismiss(isTimer = true))
    }

    @Test
    fun `inbox is newest first and capped`() {
        var inbox = emptyList<FilteredNotification>()
        for (i in 1L..200L) inbox = inbox.withNotification(filtered(key = "$i", postTime = i))
        assertEquals(Constants.MAX_FILTERED_NOTIFICATIONS, inbox.size)
        assertEquals(200L, inbox.first().postTime)
        assertEquals(51L, inbox.last().postTime)
    }

    @Test
    fun `same key with new content is kept, a repost is not duplicated`() {
        val inbox = listOf(filtered(text = "one", postTime = 1))
        assertEquals(2, inbox.withNotification(filtered(text = "two", postTime = 2)).size)
        assertEquals(listOf(2L), inbox.withNotification(filtered(text = "one", postTime = 2)).map { it.postTime })
    }

    @Test
    fun `progress updates replace each other`() {
        val inbox = listOf(filtered(text = "10%", postTime = 1, isProgress = true))
        val updated = inbox.withNotification(filtered(text = "20%", postTime = 2, isProgress = true))
        assertEquals(listOf("20%"), updated.map { it.text })
    }

    @Test
    fun `the result replaces its progress, and new progress keeps earlier results`() {
        val done = listOf(filtered(text = "99%", postTime = 1, isProgress = true))
            .withNotification(filtered(text = "A done", postTime = 2))
        assertEquals(listOf("A done"), done.map { it.text })
        val next = done.withNotification(filtered(text = "1%", postTime = 3, isProgress = true))
        assertEquals(listOf("1%", "A done"), next.map { it.text })
    }

    @Test
    fun `summaries are skipped when empty or covered by children`() {
        val summary = filtered(key = "summary", postTime = 1_000, isGroupSummary = true)
        assertFalse(isRedundantSummary(summary, false, emptyList()))
        assertTrue(isRedundantSummary(summary, true, emptyList()))
        assertTrue(isRedundantSummary(summary.copy(title = "", text = ""), false, emptyList()))
        assertTrue(isRedundantSummary(summary, false, listOf(filtered(key = "child", postTime = 900))))
        assertFalse(isRedundantSummary(summary, false, listOf(filtered(key = "old", postTime = -60_000))))
    }

    @Test
    fun `a child replaces the summary posted just before it`() {
        val inbox = listOf(filtered(key = "summary", postTime = 1_000, isGroupSummary = true))
        assertEquals(listOf("child"), inbox.withNotification(filtered(key = "child", postTime = 1_100)).map { it.key })
        assertEquals(2, inbox.withNotification(filtered(key = "later", postTime = 60_000)).size)
    }

    @Test
    fun `active summaries are hidden only when their children are showing`() {
        val summary = active("summary", 3, "g1", isGroupSummary = true)
        val child = active("child", 2, "g1")
        val other = active("other", 1, "g2", isGroupSummary = true)
        assertEquals(listOf("child", "other"), listOf(other, summary, child).withoutRedundantSummaries().map { it.key })
    }

    private fun content(
        text: String = "",
        bigText: String = "",
        messages: List<String> = emptyList(),
        lines: List<String> = emptyList(),
    ) = getNotificationContent(text, bigText, messages, lines)

    @Test
    fun `expanded text is kept, with the short text only if it adds something`() {
        assertEquals(NotificationContent("short"), content(text = "short"))
        assertEquals(NotificationContent("New message\nHi Asha"), content(text = "New message", bigText = "Hi Asha"))
        assertEquals(NotificationContent("Hi\nAsha, are you in?"), content(text = "Hi Asha, are…", bigText = "Hi\nAsha, are you in?"))
        assertEquals(NotificationContent("2 new\none\ntwo"), content(text = "2 new", lines = listOf("one", "two")))
        assertEquals(NotificationContent("big"), content(bigText = "big"))
    }

    @Test
    fun `a conversation shows its latest message and keeps the history`() {
        assertEquals(NotificationContent("two", "one\ntwo"), content(text = "two", messages = listOf("one", "two")))
        assertEquals(NotificationContent("two", "one\ntwo"), content(messages = listOf("one", "two")))
        assertEquals(NotificationContent("Ben: two", "Asha: one\nBen: two"), content(text = "two", messages = listOf("Asha: one", "Ben: two")))
        assertEquals(NotificationContent("one"), content(text = "one", messages = listOf("one")))
        assertEquals(NotificationContent("Photo", "one\nPhoto"), content(text = "Photo", messages = listOf("one")))
    }

    @Test
    fun `a longer conversation replaces the shorter one, but nothing is lost when history is dropped`() {
        val first = listOf(filtered(text = "one", postTime = 1))
        val second = first.withNotification(filtered(text = "two", postTime = 2).copy(expandedText = "one\ntwo"))
        assertEquals(listOf("one\ntwo"), second.map { it.fullText })
        val third = second.withNotification(filtered(text = "three", postTime = 3))
        assertEquals(listOf("three", "one\ntwo"), third.map { it.fullText })
        // Only whole lines count
        assertEquals(2, first.withNotification(filtered(text = "one more", postTime = 2)).size)
    }
}
