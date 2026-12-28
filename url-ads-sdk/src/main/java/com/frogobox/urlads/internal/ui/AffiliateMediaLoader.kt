package com.frogobox.urlads.internal.ui

import android.graphics.Bitmap
import com.frogobox.urlads.internal.engine.OpenGraphMetadataFetcher
import com.frogobox.urlads.internal.security.UrlSanitizer
import com.frogobox.urlads.model.AffiliateMetadata
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.UrlAdsConfig

/** Which family of layouts an affiliate ad uses. It decides which pictures are worth loading. */
internal enum class AffiliateCardKind { MARKETPLACE, PLAY_STORE, YOUTUBE_VIDEO, SOCIAL }

/** Texts and links for an ad: the developer's own values first, page metadata for what is missing. */
internal data class AffiliateMediaLinks(
    val fetchedTitle: String?,
    val fetchedDescription: String?,
    val imageUrl: String?,
    val avatarUrl: String?,
    val galleryUrls: List<String>,
    val videoUrl: String?
)

internal data class AffiliateBitmaps(
    val main: Bitmap? = null,
    val avatar: Bitmap? = null,
    val gallery: List<Bitmap> = emptyList(),
    val screenshotDeck: List<Bitmap> = emptyList(),
    val screenshot: Bitmap? = null
) {
    val isEmpty: Boolean
        get() = main == null && avatar == null && screenshot == null && gallery.isEmpty()

    /** Frees every bitmap once, although [avatar] and [screenshot] can be the same object as another one. */
    fun recycle(extra: Bitmap? = null) {
        val all = listOfNotNull(main, avatar, screenshot, extra) + gallery + screenshotDeck
        all.forEach { if (!it.isRecycled) it.recycle() }
    }
}

/** Loads the pictures and texts of one affiliate ad. Every call blocks, so it belongs on a background thread. */
internal class AffiliateMediaLoader(
    private val affiliate: AffiliateMetadata?,
    private val platform: AffiliatePlatform,
    private val kind: AffiliateCardKind,
    private val resolvedUrl: String,
    private val config: UrlAdsConfig,
    private val isStale: () -> Boolean
) {
    private val hasProfile = kind == AffiliateCardKind.SOCIAL || kind == AffiliateCardKind.YOUTUBE_VIDEO

    fun resolveLinks(needsTitle: Boolean): AffiliateMediaLinks {
        val explicitImage = affiliate?.imageUrl?.takeIf { it.isNotBlank() }
        val explicitVideo = affiliate?.videoUrl?.takeIf { it.isNotBlank() }
        val explicitGallery = affiliate?.galleryUrls.orEmpty()

        val needsMetadata = explicitImage == null || explicitVideo == null || needsTitle ||
            kind != AffiliateCardKind.MARKETPLACE || platform == AffiliatePlatform.OTHER
        val page = if (needsMetadata) {
            val candidates = listOfNotNull(affiliate?.productPageUrl?.takeIf { it.isNotBlank() }, resolvedUrl)
            OpenGraphMetadataFetcher.fetchBest(candidates, config)
        } else {
            null
        }

        return AffiliateMediaLinks(
            fetchedTitle = page?.title?.takeIf { needsTitle },
            fetchedDescription = page?.description,
            imageUrl = explicitImage ?: page?.imageUrl,
            avatarUrl = (explicitImage ?: page?.imageUrl).takeIf { kind == AffiliateCardKind.SOCIAL },
            galleryUrls = explicitGallery.ifEmpty { page?.screenshotUrls.orEmpty() },
            videoUrl = playableVideoUrl(explicitVideo ?: page?.videoUrl)
        )
    }

    /** [loadsDeck] is true when the layout shows several Play Store screenshots instead of one backdrop. */
    fun loadBitmaps(links: AffiliateMediaLinks, loadsDeck: Boolean): AffiliateBitmaps {
        val main = load(links.imageUrl)
        val gallery = if (hasProfile) loadAll(links.galleryUrls.take(MAX_GALLERY_TILES)) else emptyList()
        val isPlayStore = kind == AffiliateCardKind.PLAY_STORE
        val deck = if (isPlayStore && loadsDeck) loadAll(links.galleryUrls.take(MAX_DECK_CARDS)) else emptyList()
        return AffiliateBitmaps(
            main = main,
            avatar = if (links.avatarUrl == links.imageUrl) main else load(links.avatarUrl),
            gallery = gallery,
            screenshotDeck = deck,
            screenshot = if (isPlayStore) deck.firstOrNull() ?: load(links.galleryUrls.randomOrNull()) else null
        )
    }

    private fun load(url: String?): Bitmap? =
        if (url == null || isStale()) null else SafeImageLoader.loadBitmap(url, config)

    private fun loadAll(urls: List<String>): List<Bitmap> = urls.mapNotNull(::load)

    private fun playableVideoUrl(candidate: String?): String? =
        UrlSanitizer.normalizeOrNull(candidate, config)?.takeIf(UrlSanitizer::isLikelyDirectVideoUrl)

    private companion object {
        const val MAX_GALLERY_TILES = 3
        const val MAX_DECK_CARDS = 4
    }
}
