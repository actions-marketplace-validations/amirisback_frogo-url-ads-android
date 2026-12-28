package com.frogobox.urlads.internal.ui

/**
 * Pure-Kotlin accounting for one banner slot: decides when the current ad earned its impression and
 * when it is due for a refresh. Only time spent visible counts.
 */
internal class BannerVisibilityTracker {

    enum class Event { IMPRESSION, REFRESH }

    private var continuousVisibleMillis = 0L
    private var totalVisibleMillis = 0L
    private var impressionPending = false

    /** Starts over for a newly displayed ad. */
    fun onAdDisplayed() {
        continuousVisibleMillis = 0L
        totalVisibleMillis = 0L
        impressionPending = true
    }

    /** Restarts the impression second when ticking stops. Time towards the refresh is kept. */
    fun onPaused() {
        continuousVisibleMillis = 0L
    }

    fun clear() {
        onAdDisplayed()
        impressionPending = false
    }

    /** True while ticking can still produce an event. */
    fun needsTicks(refreshMillis: Long): Boolean = impressionPending || refreshMillis > 0L

    fun onTick(elapsedMillis: Long, isVisible: Boolean, refreshMillis: Long): Event? {
        if (!isVisible) {
            continuousVisibleMillis = 0L
            return null
        }
        continuousVisibleMillis += elapsedMillis
        totalVisibleMillis += elapsedMillis
        if (impressionPending && continuousVisibleMillis >= IMPRESSION_MILLIS) {
            impressionPending = false
            return Event.IMPRESSION
        }
        if (refreshMillis > 0L && totalVisibleMillis >= refreshMillis) {
            totalVisibleMillis = 0L
            return Event.REFRESH
        }
        return null
    }

    companion object {
        const val IMPRESSION_MILLIS = 1_000L
    }
}
