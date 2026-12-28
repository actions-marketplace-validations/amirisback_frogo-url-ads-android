package com.frogobox.urlads.internal.ui

import com.frogobox.urlads.internal.ui.BannerVisibilityTracker.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerVisibilityTrackerTest {

    private val tracker = BannerVisibilityTracker()

    @Test
    fun impressionNeedsOneContinuousVisibleSecondAndFiresOnce() {
        tracker.onAdDisplayed()

        assertNull(tracker.onTick(900L, isVisible = true, refreshMillis = 0L))
        assertNull("Leaving the screen restarts the second", tracker.onTick(250L, false, 0L))
        assertNull(tracker.onTick(900L, isVisible = true, refreshMillis = 0L))
        assertEquals(Event.IMPRESSION, tracker.onTick(100L, true, 0L))
        assertNull(tracker.onTick(5_000L, isVisible = true, refreshMillis = 0L))
        assertFalse(tracker.needsTicks(refreshMillis = 0L))
    }

    @Test
    fun refreshCountsOnlyVisibleTimeAndRepeats() {
        tracker.onAdDisplayed()
        assertEquals(Event.IMPRESSION, tracker.onTick(1_000L, true, 30_000L))
        assertNull("Hidden time must not count", tracker.onTick(60_000L, false, 30_000L))
        assertNull(tracker.onTick(28_000L, true, 30_000L))
        assertEquals(Event.REFRESH, tracker.onTick(1_000L, true, 30_000L))
        assertNull("The next attempt waits a full interval", tracker.onTick(29_000L, true, 30_000L))
        assertEquals(Event.REFRESH, tracker.onTick(1_000L, true, 30_000L))
        assertTrue(tracker.needsTicks(refreshMillis = 30_000L))
    }

    @Test
    fun pauseRestartsTheImpressionSecondButKeepsRefreshTime() {
        tracker.onAdDisplayed()
        assertNull(tracker.onTick(900L, isVisible = true, refreshMillis = 30_000L))
        tracker.onPaused()
        assertNull(tracker.onTick(900L, isVisible = true, refreshMillis = 30_000L))
        assertEquals(Event.IMPRESSION, tracker.onTick(100L, true, 30_000L))
        assertEquals("900 ms before the pause must count", Event.REFRESH, tracker.onTick(28_100L, true, 30_000L))
    }

    @Test
    fun emptySlotNeverReportsAnImpression() {
        tracker.clear()
        assertFalse(tracker.needsTicks(refreshMillis = 0L))
        assertNull(tracker.onTick(5_000L, true, 0L))
    }
}
