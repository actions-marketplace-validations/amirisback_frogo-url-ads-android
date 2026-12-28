package com.frogobox.urlads.internal.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.frogobox.urlads.R
import com.frogobox.urlads.internal.lifecycle.MainThreadDispatcher
import com.frogobox.urlads.internal.lifecycle.UrlAdsRuntime
import com.frogobox.urlads.internal.security.UrlAdsLogger
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlAdsConfig
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pure Android View coordinator rendering a full-screen, edge-to-edge native promo surface
 * for Shopee, TikTok Shop, Google Play Store, and Social/Creator interstitial ads inside
 * [UrlInterstitialActivity].
 *
 * Randomly selects among 5 distinct Shopee/marketplace UI variations ([ShopeeCardVariant]),
 * 5 distinct Google Play Store UI variations ([PlayStoreCardVariant]), or 5 distinct
 * Social/Creator UI variations ([SocialCardVariant]) on each impression. Ads with a TikTok video
 * use [TikTokVideoCardRenderer] instead.
 */
internal class AffiliateCardView(context: Context) : FrameLayout(context) {

    private var mediaTask: Future<*>? = null
    private val released = AtomicBoolean(false)
    private val bindGeneration = AtomicInteger(0)
    private val rootLayer: FrameLayout
    private val ambientBackdropView: ImageView
    private val ambientScrimView: View
    private val contentLayer: FrameLayout
    private var activeHandles: RenderedVariantHandles? = null
    private var ambientBitmapRef: Bitmap? = null
    private var boundInsetsTop: Int = 0
    private var boundInsetsBottom: Int = 0
    private var boundInsetsLeft: Int = 0
    private var boundInsetsRight: Int = 0
    private var boundLandscapeCompact: Boolean = false

    init {
        val backdropColor = ContextCompat.getColor(context, R.color.urlads_backdrop_canvas)
        setBackgroundColor(backdropColor)

        rootLayer = FrameLayout(context).apply {
            layoutParams = fillFrameParams()
        }

        ambientBackdropView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0f
            visibility = View.GONE
            layoutParams = fillFrameParams()
        }
        rootLayer.addView(ambientBackdropView)

        ambientScrimView = View(context).apply {
            background = buildAmbientScrim()
            alpha = 0f
            visibility = View.GONE
            layoutParams = fillFrameParams()
        }
        rootLayer.addView(ambientScrimView)

        contentLayer = FrameLayout(context).apply {
            // Only the CTA opens the ad, so a tap that misses the close button is not a click.
            filterTouchesWhenObscured = true
            layoutParams = fillFrameParams()
        }
        rootLayer.addView(contentLayer)
        addView(rootLayer)
    }

    fun bind(
        adItem: UrlAdItem,
        config: UrlAdsConfig,
        resolvedUrl: String,
        onCtaClicked: (targetUrl: String) -> Unit
    ) {
        release()
        val generation = bindGeneration.incrementAndGet()
        released.set(false)
        contentLayer.removeAllViews()
        activeHandles = null

        val affiliate = adItem.affiliate
        val platform = affiliate?.platform ?: AffiliatePlatform.detect(resolvedUrl)
        val palette = AffiliateUiPrimitives.resolvePalette(context, platform)
        val destinationUrl = adItem.clickUrl ?: resolvedUrl
        val tikTokVideoId = TikTokEmbedPlayer.resolveVideoId(affiliate, resolvedUrl, config)
        val kind = resolveKind(platform, resolvedUrl, hasTikTokVideo = tikTokVideoId != null)

        rootLayer.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(palette.heroStartColor, palette.heroEndColor)
        )

        val opensTikTokVideo = AffiliatePlatform.extractTikTokVideoId(destinationUrl) != null
        val rawCta = adItem.ctaText?.takeIf { it.isNotBlank() }
            ?: AffiliateUiPrimitives.defaultCtaText(context, platform, resolvedUrl, destinationUrl)
        val bindData = AffiliateBindData(
            adItem = adItem,
            platform = platform,
            palette = palette,
            destinationUrl = destinationUrl,
            initialTitle = adItem.title?.takeIf { it.isNotBlank() }
                ?: if (opensTikTokVideo) AffiliatePlatform.extractHandle(destinationUrl) else null,
            formattedPrice = formatPrice(affiliate?.price),
            soldText = affiliate?.soldCount?.takeIf { it.isNotBlank() && it != "0" },
            shopText = affiliate?.shopName?.takeIf { it.isNotBlank() },
            ctaLabel = context.getString(R.string.urlads_affiliate_cta_format, rawCta),
            onCtaClicked = onCtaClicked
        )

        val handles = when {
            tikTokVideoId != null ->
                TikTokVideoCardRenderer.render(context, contentLayer, bindData, tikTokVideoId, config)
            kind == AffiliateCardKind.PLAY_STORE -> {
                val variant = AffiliateVariantRandomizer.nextPlayStoreVariant()
                UrlAdsLogger.d("Rendering Play Store ad variant: $variant")
                PlayStoreVariantRenderer.render(context, contentLayer, variant, bindData)
            }
            kind != AffiliateCardKind.MARKETPLACE -> {
                val variant = AffiliateVariantRandomizer.nextSocialVariant()
                UrlAdsLogger.d("Rendering social/creator ad variant: $variant (platform=$platform)")
                SocialCreatorVariantRenderer.render(context, contentLayer, variant, bindData, resolvedUrl)
            }
            else -> {
                val variant = AffiliateVariantRandomizer.nextShopeeVariant()
                UrlAdsLogger.d("Rendering marketplace ad variant: $variant (platform=$platform)")
                ShopeeVariantRenderer.render(context, contentLayer, variant, bindData)
            }
        }
        activeHandles = handles

        val loader = AffiliateMediaLoader(affiliate, platform, kind, resolvedUrl, config) { isStale(generation) }
        mediaTask = try {
            UrlAdsRuntime.mediaExecutor.submit { loadMedia(loader, bindData, handles, kind, generation) }
        } catch (e: RejectedExecutionException) {
            UrlAdsLogger.w("Affiliate media executor rejected load task", e)
            hideLoadingRow(handles)
            null
        }

        applyInsets(boundInsetsTop, boundInsetsBottom, boundInsetsLeft, boundInsetsRight, boundLandscapeCompact)
    }

    private fun resolveKind(
        platform: AffiliatePlatform,
        resolvedUrl: String,
        hasTikTokVideo: Boolean
    ): AffiliateCardKind = when {
        platform == AffiliatePlatform.PLAY_STORE -> AffiliateCardKind.PLAY_STORE
        hasTikTokVideo || !platform.isSocialOrCreator -> AffiliateCardKind.MARKETPLACE
        platform == AffiliatePlatform.YOUTUBE && AffiliatePlatform.extractYouTubeVideoId(resolvedUrl) != null ->
            AffiliateCardKind.YOUTUBE_VIDEO
        else -> AffiliateCardKind.SOCIAL
    }

    /** Runs on a background thread and shows each part as soon as it is there: texts, pictures, then video. */
    private fun loadMedia(
        loader: AffiliateMediaLoader,
        bindData: AffiliateBindData,
        handles: RenderedVariantHandles,
        kind: AffiliateCardKind,
        generation: Int
    ) {
        if (isStale(generation)) return
        val links = loader.resolveLinks(needsTitle = bindData.initialTitle == null)
        postIfCurrent(generation) { showTexts(handles, links) }

        val bitmaps = loader.loadBitmaps(links, loadsDeck = handles.onScreenshotsReady != null)
        if (bitmaps.isEmpty) {
            postIfCurrent(generation) { hideLoadingRow(handles) }
        } else {
            val ambient = backdropSource(kind, bitmaps)?.let(::buildAmbientBackdropBitmap)
            postIfCurrent(generation, otherwise = { bitmaps.recycle(ambient) }) {
                showPictures(handles, kind, bitmaps, ambient)
            }
        }

        if (links.videoUrl != null) {
            postIfCurrent(generation) {
                handles.videoView?.play(links.videoUrl.toUri()) { handles.placeholderView?.visibility = View.GONE }
            }
        }
    }

    private fun postIfCurrent(generation: Int, otherwise: () -> Unit = {}, action: () -> Unit) {
        MainThreadDispatcher.post { if (isStale(generation)) otherwise() else action() }
    }

    private fun showTexts(handles: RenderedVariantHandles, links: AffiliateMediaLinks) {
        links.fetchedTitle?.let { handles.titleView.text = it }
        if (!links.fetchedDescription.isNullOrBlank()) {
            handles.subtitleView?.let { subtitle ->
                subtitle.text = links.fetchedDescription
                subtitle.visibility = View.VISIBLE
            }
        }
    }

    /** The picture to blur behind the card, or null when a sharp picture or none is used. */
    private fun backdropSource(kind: AffiliateCardKind, bitmaps: AffiliateBitmaps): Bitmap? = when {
        kind == AffiliateCardKind.MARKETPLACE -> null
        bitmaps.screenshot != null || bitmaps.gallery.isNotEmpty() -> null
        else -> bitmaps.main ?: bitmaps.avatar
    }

    private fun showPictures(
        handles: RenderedVariantHandles,
        kind: AffiliateCardKind,
        bitmaps: AffiliateBitmaps,
        ambient: Bitmap?
    ) {
        handles.placeholderView?.let { placeholder ->
            placeholder.animate().alpha(0f).setDuration(200L)
                .withEndAction { placeholder.visibility = View.GONE }
                .start()
        }
        when (kind) {
            AffiliateCardKind.PLAY_STORE -> showPlayStorePictures(handles, bitmaps, ambient)
            AffiliateCardKind.YOUTUBE_VIDEO, AffiliateCardKind.SOCIAL ->
                showProfilePictures(handles, kind, bitmaps, ambient)
            AffiliateCardKind.MARKETPLACE -> bitmaps.main?.let { fadeIn(handles.productImageView, it) }
        }
    }

    private fun showPlayStorePictures(handles: RenderedVariantHandles, bitmaps: AffiliateBitmaps, ambient: Bitmap?) {
        if (bitmaps.screenshot != null) {
            applyScreenshotBackdrop(bitmaps.screenshot, ownForRecycle = bitmaps.screenshotDeck.isEmpty())
        } else {
            applyAmbientBackdrop(ambient)
        }
        val deck = bitmaps.screenshotDeck.ifEmpty { listOfNotNull(bitmaps.main) }
        if (deck.isNotEmpty()) handles.onScreenshotsReady?.invoke(deck)
        if (bitmaps.main != null) {
            handles.appIconImageView?.setImageBitmap(bitmaps.main)
            reveal(handles.iconRevealView)
        }
    }

    private fun showProfilePictures(
        handles: RenderedVariantHandles,
        kind: AffiliateCardKind,
        bitmaps: AffiliateBitmaps,
        ambient: Bitmap?
    ) {
        val latestPost = bitmaps.gallery.firstOrNull()
        if (latestPost != null) {
            applyScreenshotBackdrop(latestPost, ownForRecycle = false)
        } else {
            applyAmbientBackdrop(ambient)
        }
        if (kind == AffiliateCardKind.YOUTUBE_VIDEO && bitmaps.main != null) {
            handles.productImageView?.setImageBitmap(bitmaps.main)
            reveal(handles.iconRevealView)
        }
        bitmaps.avatar?.let { fadeIn(handles.appIconImageView, it) }
        if (bitmaps.gallery.isNotEmpty() && handles.galleryImageViews.isNotEmpty()) {
            handles.galleryImageViews.forEachIndexed { index, tile ->
                val picture = bitmaps.gallery.getOrNull(index)
                if (picture != null) tile.setImageBitmap(picture)
                (tile.parent as? View)?.visibility = if (picture != null) View.VISIBLE else View.GONE
            }
            fadeIn(handles.galleryContainer)
        }
    }

    private fun fadeIn(target: ImageView?, picture: Bitmap) {
        target?.setImageBitmap(picture)
        fadeIn(target)
    }

    private fun fadeIn(target: View?) {
        if (target == null) return
        target.visibility = View.VISIBLE
        target.animate().alpha(1f).setDuration(REVEAL_MILLIS).start()
    }

    private fun reveal(target: View?) {
        if (target == null) return
        target.visibility = View.VISIBLE
        target.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(REVEAL_MILLIS).start()
    }

    private fun hideLoadingRow(handles: RenderedVariantHandles) {
        handles.placeholderView
            ?.findViewWithTag<View>(AffiliateUiPrimitives.TAG_LOADING_ROW)
            ?.visibility = View.GONE
    }

    private fun isStale(generation: Int): Boolean =
        released.get() || bindGeneration.get() != generation

    private fun replaceAmbientBitmapRef(newOwned: Bitmap?) {
        val previous = ambientBitmapRef
        ambientBitmapRef = newOwned
        if (previous != null && previous !== newOwned && !previous.isRecycled) {
            previous.recycle()
        }
    }

    /** Always returns a separate bitmap: scaling to the same size gives back [source], which other views still show. */
    private fun buildAmbientBackdropBitmap(source: Bitmap): Bitmap? = try {
        source.scale(AMBIENT_SIZE_PX, AMBIENT_SIZE_PX, filter = true)
            .let { scaled -> if (scaled === source) source.copy(Bitmap.Config.ARGB_8888, false) else scaled }
    } catch (e: OutOfMemoryError) {
        UrlAdsLogger.w("OutOfMemoryError building the ambient backdrop", e)
        null
    }

    private fun applyAmbientBackdrop(ambientCopy: Bitmap?) {
        if (ambientCopy == null) return
        ambientScrimView.background = buildAmbientScrim()
        showBackdrop(ambientCopy, ownedBitmap = ambientCopy, backdropAlpha = 0.65f)
    }

    private fun buildAmbientScrim(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(
            ContextCompat.getColor(context, R.color.urlads_ambient_tint),
            ContextCompat.getColor(context, R.color.urlads_backdrop_canvas)
        )
    )

    /** [ownedBitmap] is recycled when the backdrop changes. Pass null when other views show it too. */
    private fun showBackdrop(picture: Bitmap, ownedBitmap: Bitmap?, backdropAlpha: Float) {
        ambientBackdropView.setImageBitmap(picture)
        replaceAmbientBitmapRef(ownedBitmap)
        ambientBackdropView.visibility = View.VISIBLE
        ambientScrimView.visibility = View.VISIBLE
        ambientBackdropView.animate().alpha(backdropAlpha).setDuration(320L).start()
        ambientScrimView.animate().alpha(1f).setDuration(320L).start()
    }

    private fun applyScreenshotBackdrop(screenshot: Bitmap, ownForRecycle: Boolean) {
        ambientScrimView.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                0x590B0D12,
                0x730B0D12,
                0xCC0B0D12.toInt(),
                0xF20B0D12.toInt()
            )
        )
        showBackdrop(screenshot, ownedBitmap = screenshot.takeIf { ownForRecycle }, backdropAlpha = 1f)
    }

    fun applyInsets(topPx: Int, bottomPx: Int, leftPx: Int, rightPx: Int, landscapeCompact: Boolean) {
        boundInsetsTop = topPx
        boundInsetsBottom = bottomPx
        boundInsetsLeft = leftPx
        boundInsetsRight = rightPx
        boundLandscapeCompact = landscapeCompact
        activeHandles?.applyInsets?.invoke(topPx, bottomPx, leftPx, rightPx, landscapeCompact)
    }

    fun onHostResume() {
        activeHandles?.onHostResume?.invoke()
        activeHandles?.videoView?.onHostResume()
    }

    fun onHostPause() {
        activeHandles?.onHostPause?.invoke()
        activeHandles?.videoView?.onHostPause()
    }

    fun release() {
        bindGeneration.incrementAndGet()
        if (released.compareAndSet(false, true)) {
            mediaTask?.cancel(true)
            mediaTask = null
            ambientBackdropView.animate().cancel()
            ambientScrimView.animate().cancel()
            ambientBackdropView.setImageDrawable(null)
            ambientBackdropView.visibility = View.GONE
            ambientBackdropView.alpha = 0f
            ambientScrimView.visibility = View.GONE
            ambientScrimView.alpha = 0f
            replaceAmbientBitmapRef(null)
            activeHandles?.onRelease?.invoke()
            activeHandles?.videoView?.release()
            activeHandles = null
        }
    }

    override fun onDetachedFromWindow() {
        release()
        super.onDetachedFromWindow()
    }

    companion object {
        private const val AMBIENT_SIZE_PX = 18
        private const val REVEAL_MILLIS = 280L

        /** Adds `Rp` to a bare number. Text such as `€5`, `IDR 10.000` or `Gratis` is shown as written. */
        internal fun formatPrice(rawPrice: String?): String? {
            val trimmed = rawPrice?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return if (trimmed.first().isDigit()) "Rp$trimmed" else trimmed
        }
    }
}
