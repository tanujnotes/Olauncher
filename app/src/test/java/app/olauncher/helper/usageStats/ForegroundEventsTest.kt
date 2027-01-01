package app.olauncher.helper.usageStats

import android.app.usage.UsageEvents
import android.content.ContextWrapper
import android.os.BadParcelableException
import android.os.DeadObjectException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

class ForegroundEventsTest {
    @Test
    fun `a Binder failure is distinct from a successful empty retry`() {
        val empty: NextEvent = { false }
        var attempts = 0
        val events = ForegroundEvents { _, _ ->
            if (attempts++ == 0) throw BadParcelableException(DeadObjectException())
            empty
        }
        val wrapper = EventLogWrapper(ContextWrapper(null), events)
        assertNull(wrapper.getForegroundStatsByTimestamps(0, 100))
        assertTrue(events.read(0, 100) { error("No events expected") })
    }

    @Test
    fun `a failed lookback cannot classify an unmatched close`() {
        val midnight = 86_400_000L
        val events = ForegroundEvents { start, end ->
            assertEquals(0L, start)
            assertEquals(midnight, end)
            throw BadParcelableException(DeadObjectException())
        }
        val guardian = UnmatchedCloseEventGuardian(events)
        assertNull(guardian.test(UsageEvents.Event(), midnight))
    }

    @Test
    fun `failure during iteration invalidates the partial scan`() {
        var count = 0
        val next: NextEvent = {
            if (count > 0) throw BadParcelableException("Unreadable event")
            true
        }
        val events = ForegroundEvents { _, _ -> next }
        assertFalse(events.read(0, 100) { count++ })
        assertEquals(1, count)
    }

    @Test
    fun `missing history and revoked access are unavailable`() {
        val missing = ForegroundEvents { _, _ -> null }
        val revoked = ForegroundEvents { _, _ -> throw SecurityException() }
        assertFalse(missing.read(0, 100) {})
        assertFalse(revoked.read(0, 100) {})
    }

    @Test(expected = CancellationException::class)
    fun `cancellation still propagates`() {
        val events = ForegroundEvents { _, _ -> throw CancellationException() }
        events.read(0, 100) {}
    }
}
