package com.frogobox.urlads.internal.ui

import com.frogobox.urlads.internal.engine.PreparedAd
import com.frogobox.urlads.internal.security.UrlSanitizer
import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.UrlAdItem

/** Display-ready content of a banner, derived from a [PreparedAd] without touching Android views. */
internal data class BannerContent(
    val adItem: UrlAdItem,
    val platform: AffiliatePlatform,
    /** Null when the ad is a picture without a [UrlAdItem.clickUrl], so there is nothing to open. */
    val destinationUrl: String?,
    val title: String?,
    /** Shop name or, failing that, the platform or the destination host. */
    val sourceLabel: String,
    val price: String?,
    val soldCount: String?,
    /** The ad's own call to action, or null to use the default for its platform. */
    val ctaText: String?,
    val imageUrl: String?,
    /** The picture is the whole creative, rather than an illustration next to the text. */
    val isImageCreative: Boolean
) {
    companion object {
        fun from(prepared: PreparedAd): BannerContent {
            val item = prepared.adItem
            val affiliate = item.affiliate
            val isImageCreative = prepared.resolvedContentType == AdContentType.IMAGE
            val destination = item.clickUrl ?: prepared.resolvedUrl.takeUnless { isImageCreative }
            val platform = affiliate?.platform ?: AffiliatePlatform.detect(destination)
            val host = UrlSanitizer.extractHost(destination ?: prepared.resolvedUrl).orEmpty().removePrefix("www.")
            return BannerContent(
                adItem = item,
                platform = platform,
                destinationUrl = destination,
                title = item.title?.takeIf { it.isNotBlank() }
                    ?: AffiliatePlatform.extractHandle(destination, platform),
                sourceLabel = affiliate?.shopName?.takeIf { it.isNotBlank() }
                    ?: platform.takeIf { it != AffiliatePlatform.OTHER }?.displayName
                    ?: host,
                price = AffiliateCardView.formatPrice(affiliate?.price),
                soldCount = affiliate?.soldCount?.takeIf { it.isNotBlank() && it != "0" },
                ctaText = item.ctaText?.takeIf { it.isNotBlank() },
                imageUrl = if (isImageCreative) {
                    prepared.resolvedUrl
                } else {
                    affiliate?.imageUrl?.takeIf { it.isNotBlank() }
                },
                isImageCreative = isImageCreative
            )
        }
    }
}
