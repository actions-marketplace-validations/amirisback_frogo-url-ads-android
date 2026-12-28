package com.frogobox.urlads.model

/**
 * Banner formats supported by [com.frogobox.urlads.api.UrlBannerAdView].
 *
 * [STANDARD] and [LARGE] stretch to the width offered by the parent; [widthDp] is their minimum
 * recommended width. [MEDIUM_RECTANGLE] keeps its own width unless the parent sets one.
 */
enum class UrlBannerSize(val widthDp: Int, val heightDp: Int) {
    /** One-line strip, 320x50dp. */
    STANDARD(widthDp = 320, heightDp = 50),

    /** Two-line strip with a larger picture and the price, 320x100dp. */
    LARGE(widthDp = 320, heightDp = 100),

    /** Picture-led box for use between content, 300x250dp. */
    MEDIUM_RECTANGLE(widthDp = 300, heightDp = 250)
}
