package com.frogobox.urlads

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup

/** This view and everything below it, parents first. */
internal fun View.withDescendants(): Sequence<View> = sequence {
    yield(this@withDescendants)
    val group = this@withDescendants as? ViewGroup ?: return@sequence
    for (index in 0 until group.childCount) {
        yieldAll(group.getChildAt(index).withDescendants())
    }
}

internal fun pollUntil(timeoutMs: Long, intervalMs: Long = 50L, condition: () -> Boolean): Boolean {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (SystemClock.elapsedRealtime() < deadline) {
        if (condition()) return true
        SystemClock.sleep(intervalMs)
    }
    return condition()
}
