package com.frogobox.sample

import android.content.Context
import androidx.compose.foundation.lazy.items
import com.frogobox.urlads.api.AffiliateCsvParser
import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliateMetadata
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.UrlAdItem

internal class PlaygroundPreset(
    val label: String,
    val allowedDomains: Collection<String> = emptyList(),
    val reason: (itemCount: Int) -> String = { "Preset: $label" },
    val items: (Context) -> List<UrlAdItem>
)

internal val DEFAULT_PRESET = PlaygroundPreset(
    label = "Web Valid (3)",
    reason = { "Preset: Web Valid (3 URL)" },
    items = { presetWebValid() }
)

internal val PLAYGROUND_PRESETS: List<PlaygroundPreset> = listOf(
    PlaygroundPreset(
        label = "Shopee CSV (19)",
        allowedDomains = AffiliatePlatform.ALL_DOMAINS,
        reason = { count -> "Preset: Shopee CSV ($count)" },
        items = ::loadPresetShopeeCsv
    ),
    PlaygroundPreset(
        label = "Play Store",
        allowedDomains = AffiliatePlatform.PLAY_STORE.defaultDomains,
        items = { presetPlayStore() }
    ),
    PlaygroundPreset(
        label = "Social & Creator (6)",
        allowedDomains = AffiliatePlatform.ALL_DOMAINS,
        items = { presetSocialCreator() }
    ),
    PlaygroundPreset(
        label = "Affiliate Mix",
        allowedDomains = AffiliatePlatform.ALL_DOMAINS,
        items = ::presetAffiliateMix
    ),
    PlaygroundPreset(
        label = "Tokopedia & TikTok (6)",
        allowedDomains = AffiliatePlatform.ALL_DOMAINS,
        items = { presetTokopediaTikTok() }
    ),
    DEFAULT_PRESET,
    PlaygroundPreset(label = "Hybrid Image", items = { presetHybridImage() }),
    PlaygroundPreset(
        label = "Fallback 404",
        reason = { "Preset: Fallback 404 -> Valid" },
        items = { presetFallback404() }
    ),
    PlaygroundPreset(label = "Security Mix", items = { presetSecurityMix() })
)

private fun loadPresetShopeeCsv(context: Context): List<UrlAdItem> = try {
    context.assets.open("shopee_affiliate_sample.csv").use { stream ->
        AffiliateCsvParser.parse(stream, defaultPlatform = AffiliatePlatform.SHOPEE)
    }
} catch (_: Exception) {
    emptyList()
}

internal fun presetPlayStore(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "playstore_beatpulsetile",
        url = "https://play.google.com/store/apps/details?id=com.cocopocinki.piano.tiles.game.beatpulsetilepianorhythm",
        title = "Beat Pulse Tile: Piano Rhythm",
        ctaText = AffiliatePlatform.PLAY_STORE.defaultCtaText,
        clickUrl = "https://play.google.com/store/apps/details?id=com.cocopocinki.piano.tiles.game.beatpulsetilepianorhythm",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(
            platform = AffiliatePlatform.PLAY_STORE,
            productId = "com.cocopocinki.piano.tiles.game.beatpulsetilepianorhythm",
            price = "Gratis",
            shopName = "Google Play"
        )
    )
)

internal fun presetSocialCreator(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "youtube_video_sample",
        url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        title = "Contoh Video YouTube",
        clickUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.YOUTUBE)
    ),
    UrlAdItem(
        id = "youtube_channel_sample",
        url = "https://www.youtube.com/@GoogleDevelopers",
        title = "Google for Developers",
        clickUrl = "https://www.youtube.com/@GoogleDevelopers",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.YOUTUBE)
    ),
    UrlAdItem(
        id = "tiktok_account_sample",
        url = "https://www.tiktok.com/@tiktok",
        title = "TikTok Official",
        clickUrl = "https://www.tiktok.com/@tiktok",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.TIKTOK_ACCOUNT)
    ),
    UrlAdItem(
        id = "instagram_account_sample",
        url = "https://www.instagram.com/instagram/",
        title = "Instagram",
        clickUrl = "https://www.instagram.com/instagram/",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.INSTAGRAM)
    ),
    UrlAdItem(
        id = "x_account_sample",
        url = "https://x.com/android",
        title = "Android",
        clickUrl = "https://x.com/android",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.X)
    ),
    UrlAdItem(
        id = "lynkid_sample",
        url = "https://lynk.id/frogobox",
        title = "FrogoBox Digital Store",
        clickUrl = "https://lynk.id/frogobox",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(
            platform = AffiliatePlatform.LYNK_ID,
            price = "Gratis"
        )
    )
)

private fun presetAffiliateMix(context: Context): List<UrlAdItem> {
    val shopeeItems = loadPresetShopeeCsv(context).take(2)
    val tiktokSample = UrlAdItem(
        id = "tiktok_sample_1",
        url = "https://shop-id.tokopedia.com",
        title = "Contoh Kartu Iklan TikTok Shop Affiliate (ganti URL dengan link vt.tiktok.com Anda)",
        ctaText = AffiliatePlatform.TIKTOK.defaultCtaText,
        clickUrl = "https://shop-id.tokopedia.com",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(
            platform = AffiliatePlatform.TIKTOK,
            price = "49,9RB",
            soldCount = "2RB+",
            shopName = "TikTok Shop Demo"
        )
    )
    return shopeeItems + tiktokSample + presetPlayStore()
}

/** One sample per link type. Replace the URLs with your own product, store, profile, and affiliate links. */
internal fun presetTokopediaTikTok(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "tokopedia_product_sample",
        url = "https://www.tokopedia.com",
        title = "Contoh Produk Tokopedia (ganti dengan link produk Anda)",
        clickUrl = "https://www.tokopedia.com",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(
            platform = AffiliatePlatform.TOKOPEDIA,
            price = "49,9RB",
            soldCount = "2RB+",
            shopName = "Toko Demo"
        )
    ),
    UrlAdItem(
        id = "tokopedia_store_sample",
        url = "https://www.tokopedia.com/samsung-digital",
        title = "Contoh Toko Tokopedia",
        clickUrl = "https://www.tokopedia.com/samsung-digital",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.TOKOPEDIA_STORE)
    ),
    UrlAdItem(
        id = "tiktok_profile_sample",
        url = "https://www.tiktok.com/@tiktok",
        title = "TikTok Official",
        clickUrl = "https://www.tiktok.com/@tiktok",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.TIKTOK_ACCOUNT)
    ),
    UrlAdItem(
        id = "tiktok_product_sample",
        url = "https://shop-id.tokopedia.com",
        title = "Contoh Produk TikTok Shop (ganti dengan link produk Anda)",
        clickUrl = "https://shop-id.tokopedia.com",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(
            platform = AffiliatePlatform.TIKTOK_PRODUCT,
            price = "49,9RB",
            soldCount = "2RB+",
            shopName = "TikTok Shop Demo"
        )
    ),
    UrlAdItem(
        id = "tiktok_affiliate_sample",
        url = "https://shop-id.tokopedia.com",
        title = "Contoh Affiliate TikTok (ganti dengan link vt.tiktok.com Anda)",
        clickUrl = "https://shop-id.tokopedia.com",
        contentType = AdContentType.AFFILIATE_CARD,
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER,
        affiliate = AffiliateMetadata(
            platform = AffiliatePlatform.TIKTOK,
            price = "49,9RB",
            soldCount = "2RB+",
            shopName = "TikTok Shop Demo"
        )
    ),
    UrlAdItem(
        id = "tiktok_video_sample",
        url = "https://www.tiktok.com/@scout2015/video/6718335390845095173",
        title = "Contoh Video TikTok (ganti dengan link video Anda)",
        clickBehavior = ClickBehavior.EXTERNAL_BROWSER
    )
)

internal fun presetWebValid(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "web-example",
        url = "https://example.com",
        title = "Example Promo Page",
        ctaText = "Visit Site",
        clickUrl = "https://example.com",
        weight = 3
    ),
    UrlAdItem(
        id = "web-android",
        url = "https://developer.android.com",
        title = "Android Developers",
        ctaText = "Explore Docs",
        clickUrl = "https://developer.android.com",
        weight = 2
    ),
    UrlAdItem(
        id = "web-wikipedia",
        url = "https://www.wikipedia.org",
        title = "Wikipedia Portal",
        weight = 1
    )
)

internal fun presetHybridImage(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "img-kotlin",
        url = "https://developer.android.com/static/images/social/android-developers.png",
        title = "Direct Image Creative",
        ctaText = "Learn More",
        clickUrl = "https://developer.android.com",
        contentType = AdContentType.IMAGE,
        weight = 2
    ),
    UrlAdItem(
        id = "web-fallback",
        url = "https://example.com",
        title = "Landing Page Companion",
        ctaText = "Open Page",
        weight = 1
    )
)

internal fun presetFallback404(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "broken-404",
        url = "https://example.com/this-path-does-not-exist-404",
        title = "Broken 404 Candidate"
    ),
    UrlAdItem(
        id = "healthy-fallback",
        url = "https://example.com",
        title = "Healthy Fallback Page",
        ctaText = "Open Offer"
    )
)

internal fun presetSecurityMix(): List<UrlAdItem> = listOf(
    UrlAdItem(
        id = "safe-https",
        url = "https://example.com",
        title = "Valid HTTPS Item"
    ),
    UrlAdItem(
        id = "cleartext-http",
        url = "http://example.com",
        title = "Cleartext HTTP"
    ),
    UrlAdItem(
        id = "xss-js",
        url = "javascript:alert(1)",
        title = "Blocked JS Scheme"
    ),
    UrlAdItem(
        id = "local-file",
        url = "file:///etc/hosts",
        title = "Blocked File Scheme"
    )
)
