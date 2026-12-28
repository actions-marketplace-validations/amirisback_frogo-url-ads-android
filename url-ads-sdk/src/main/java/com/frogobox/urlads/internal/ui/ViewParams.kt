package com.frogobox.urlads.internal.ui

import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Fills the parent [FrameLayout]. */
internal fun fillFrameParams(): FrameLayout.LayoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)

/** As wide as the parent [FrameLayout] and attached to its bottom edge. */
internal fun bottomFrameParams(): FrameLayout.LayoutParams =
    FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM)

/** One full-width item of a vertical [LinearLayout]. */
internal fun fullWidthParams(topMargin: Int = 0): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = topMargin }

/** An item of a [LinearLayout] that is only as large as its content. */
internal fun wrapParams(topMargin: Int = 0, marginStart: Int = 0, marginEnd: Int = 0): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also {
        it.topMargin = topMargin
        it.marginStart = marginStart
        it.marginEnd = marginEnd
    }
