package com.frogobox.urlads.api

import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdItem

/**
 * Callback interface for [UrlBannerAdView]. With auto-refresh on, the callbacks repeat for each new ad.
 * All methods are guaranteed to be invoked on the Android Main Thread.
 */
interface UrlBannerListener {
    /** A new ad is now drawn in the banner. */
    fun onAdLoaded(adItem: UrlAdItem)

    /** No ad could be loaded. An ad that was already displayed stays in place. */
    fun onAdFailedToLoad(error: UrlAdError)

    /** At least half of the banner has been on screen for one second. Fires once per loaded ad. */
    fun onAdImpression(adItem: UrlAdItem)

    fun onAdClicked(adItem: UrlAdItem, targetUrl: String)

    /** The displayed ad was tapped, but its destination was blocked or could not be opened. */
    fun onAdError(adItem: UrlAdItem, error: UrlAdError)
}
