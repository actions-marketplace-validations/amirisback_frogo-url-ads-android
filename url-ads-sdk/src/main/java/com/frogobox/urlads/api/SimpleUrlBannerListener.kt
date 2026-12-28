package com.frogobox.urlads.api

import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdItem

/**
 * Convenience adapter class for Java and Kotlin callers who only want to override
 * a subset of [UrlBannerListener] callbacks.
 */
abstract class SimpleUrlBannerListener : UrlBannerListener {
    override fun onAdLoaded(adItem: UrlAdItem) {}
    override fun onAdFailedToLoad(error: UrlAdError) {}
    override fun onAdImpression(adItem: UrlAdItem) {}
    override fun onAdClicked(adItem: UrlAdItem, targetUrl: String) {}
    override fun onAdError(adItem: UrlAdItem, error: UrlAdError) {}
}
