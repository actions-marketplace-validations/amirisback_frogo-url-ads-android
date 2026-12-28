package com.frogobox.urlads.api

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import com.frogobox.urlads.R
import com.frogobox.urlads.internal.engine.FallbackLoadCoordinator
import com.frogobox.urlads.internal.engine.LoadOutcome
import com.frogobox.urlads.internal.engine.OpenGraphMetadataFetcher
import com.frogobox.urlads.internal.lifecycle.MainThreadDispatcher
import com.frogobox.urlads.internal.lifecycle.UrlAdsRuntime
import com.frogobox.urlads.internal.security.ExternalLaunchResult
import com.frogobox.urlads.internal.security.ExternalUrlLauncher
import com.frogobox.urlads.internal.security.UrlValidationResult
import com.frogobox.urlads.internal.ui.AffiliateUiPrimitives
import com.frogobox.urlads.internal.ui.BannerContent
import com.frogobox.urlads.internal.ui.BannerRenderer
import com.frogobox.urlads.internal.ui.BannerVisibilityTracker
import com.frogobox.urlads.internal.ui.RenderedBanner
import com.frogobox.urlads.internal.ui.SafeImageLoader
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdErrorCode
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlAdsConfig
import com.frogobox.urlads.model.UrlBannerSize
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException

/**
 * Inline banner showing ads from the same pool as [UrlInterstitialAd], drawn with native views only.
 *
 * Place it in a layout or a Compose `AndroidView`, call [load], and call [destroy] with the screen.
 * The view keeps the height of its [bannerSize] at all times, so content around it does not jump when
 * an ad arrives. Tapping anywhere on the ad opens it.
 *
 * Banners neither count towards nor wait for `cooldownSeconds` and `maxImpressionsPerSession`, which
 * apply to interstitials. Use every member from the main thread.
 */
@MainThread
class UrlBannerAdView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private class DisplayedAd(var content: BannerContent, val config: UrlAdsConfig, var bitmap: Bitmap?)

    private val visibilityTracker = BannerVisibilityTracker()
    private val visibleRect = Rect()
    private val ticker = Runnable { onTick() }
    private var tickerRunning = false
    private var lastTickAtMillis = 0L

    private var displayedAd: DisplayedAd? = null
    private var renderedBanner: RenderedBanner? = null
    private var loadTask: Future<*>? = null
    private var mediaTask: Future<*>? = null
    private var loading = false

    @Volatile
    private var destroyed = false

    var listener: UrlBannerListener? = null

    /** Format of the banner. A displayed ad is redrawn in the new format. */
    var bannerSize: UrlBannerSize = UrlBannerSize.STANDARD
        set(value) {
            if (field == value) return
            field = value
            applyCorners()
            displayedAd?.let(::render)
            requestLayout()
        }

    /**
     * Seconds the banner must be visible before it loads the next ad, or `0` (the default) to keep the
     * same ad. Other values are raised to at least [MIN_AUTO_REFRESH_SECONDS].
     */
    var autoRefreshSeconds: Int = 0
        set(value) {
            field = if (value <= 0) 0 else value.coerceAtLeast(MIN_AUTO_REFRESH_SECONDS)
            updateTicker()
        }

    /** The ad on display, or null when there is none. */
    val currentAd: UrlAdItem?
        get() = displayedAd?.content?.adItem

    init {
        filterTouchesWhenObscured = true
        clipToOutline = true
        applyCorners()
        val attributes = context.obtainStyledAttributes(attrs, R.styleable.UrlBannerAdView, defStyleAttr, 0)
        try {
            bannerSize = when (attributes.getInt(R.styleable.UrlBannerAdView_urlads_bannerSize, 0)) {
                1 -> UrlBannerSize.LARGE
                2 -> UrlBannerSize.MEDIUM_RECTANGLE
                else -> UrlBannerSize.STANDARD
            }
            autoRefreshSeconds = attributes.getInt(R.styleable.UrlBannerAdView_urlads_autoRefreshSeconds, 0)
        } finally {
            attributes.recycle()
        }
    }

    /**
     * Loads and displays the next ad. The ad on display stays until the new one is ready. A call made
     * while a load is running is ignored; [listener] gets the result of the running load.
     */
    fun load() {
        if (destroyed || loading) return

        val runtimeState = UrlAdsRuntime.currentState()
        if (runtimeState == null) {
            reportLoadFailure(
                UrlAdError(UrlAdErrorCode.NOT_INITIALIZED, "UrlAdsSdk.initialize() must be called before load()")
            )
            return
        }
        if (runtimeState.sanitizedPool.isEmpty()) {
            reportLoadFailure(
                UrlAdError(
                    UrlAdErrorCode.EMPTY_OR_INVALID_SOURCES,
                    "No valid ad URLs available after security sanitization"
                )
            )
            return
        }

        val config = runtimeState.config
        val coordinator = FallbackLoadCoordinator(
            rotationEngine = UrlAdsRuntime.bannerRotationEngine,
            prober = UrlAdsRuntime.preflightProber,
            hostResolver = UrlAdsRuntime.hostResolver
        )
        loading = true
        loadTask = submit(UrlAdsRuntime.backgroundExecutor) {
            try {
                val outcome = coordinator.executeLoad(
                    pool = runtimeState.sanitizedPool,
                    config = config,
                    isCancelled = { destroyed }
                )
                when (outcome) {
                    is LoadOutcome.Loaded -> finishLoad(BannerContent.from(outcome.preparedAd), config)
                    is LoadOutcome.Failed -> reportLoadFailure(outcome.error)
                    is LoadOutcome.Cancelled -> Unit
                }
            } catch (e: RuntimeException) {
                reportLoadFailure(
                    UrlAdError(
                        UrlAdErrorCode.WEB_RENDER_ERROR,
                        "Banner load failed unexpectedly: ${e.message.orEmpty()}",
                        e
                    )
                )
            }
        }
        if (loadTask == null) {
            reportLoadFailure(UrlAdError(UrlAdErrorCode.WEB_RENDER_ERROR, "Failed to schedule banner load"))
        }
    }

    /** Cancels running work and removes the ad. The view cannot load again afterwards. */
    fun destroy() {
        destroyed = true
        loading = false
        loadTask?.cancel(true)
        mediaTask?.cancel(true)
        loadTask = null
        mediaTask = null
        displayedAd = null
        renderedBanner = null
        visibilityTracker.clear()
        updateTicker()
        removeAllViews()
        setClickTarget(null)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val preferredWidth = AffiliateUiPrimitives.dpToPx(context, bannerSize.widthDp.toFloat())
        val offeredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val width = when (MeasureSpec.getMode(widthMeasureSpec)) {
            MeasureSpec.EXACTLY -> offeredWidth
            MeasureSpec.AT_MOST ->
                if (bannerSize == UrlBannerSize.MEDIUM_RECTANGLE) minOf(preferredWidth, offeredWidth) else offeredWidth
            else -> preferredWidth
        }
        val height = AffiliateUiPrimitives.dpToPx(context, bannerSize.heightDp.toFloat())
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateTicker()
    }

    override fun onDetachedFromWindow() {
        stopTicker()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateTicker()
    }

    /** Runs on a background thread. */
    private fun finishLoad(content: BannerContent, config: UrlAdsConfig) {
        // A picture ad is nothing without its picture, so get that first. Other ads can show their text already.
        val picture = if (content.isImageCreative) {
            content.imageUrl?.let { SafeImageLoader.loadBitmap(it, config) }
        } else {
            null
        }
        if (content.isImageCreative && picture == null && content.title == null) {
            reportLoadFailure(UrlAdError(UrlAdErrorCode.WEB_RENDER_ERROR, "Banner picture could not be loaded"))
            return
        }
        MainThreadDispatcher.post {
            if (!destroyed) {
                loading = false
                display(DisplayedAd(content, config, picture))
            }
        }
    }

    private fun reportLoadFailure(error: UrlAdError) {
        MainThreadDispatcher.post {
            if (!destroyed) {
                loading = false
                listener?.onAdFailedToLoad(error)
            }
        }
    }

    private fun display(ad: DisplayedAd) {
        mediaTask?.cancel(true)
        mediaTask = null
        displayedAd = ad
        render(ad)
        renderedBanner?.root?.let { root ->
            root.alpha = 0f
            root.animate().alpha(1f).setDuration(BannerRenderer.FADE_MILLIS).start()
        }
        visibilityTracker.onAdDisplayed()
        updateTicker()
        if (!ad.content.isImageCreative) {
            loadMedia(ad)
        }
        listener?.onAdLoaded(ad.content.adItem)
    }

    private fun render(ad: DisplayedAd) {
        val banner = BannerRenderer.render(context, bannerSize, ad.content, ad.bitmap)
        renderedBanner = banner
        removeAllViews()
        addView(banner.root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        banner.root.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        describe(ad.content)
        setClickTarget(ad)
    }

    private fun applyCorners() {
        outlineProvider =
            AffiliateUiPrimitives.roundedOutlineProvider(BannerRenderer.cornerRadiusPx(context, bannerSize))
    }

    private fun describe(content: BannerContent) {
        contentDescription = context.getString(
            R.string.urlads_cd_banner,
            listOfNotNull(
                content.title,
                content.sourceLabel,
                content.price,
                BannerRenderer.ctaLabel(context, content)
            ).joinToString(", ")
        )
    }

    /** Fetches the picture, and a missing title, after the text is already on screen. */
    private fun loadMedia(ad: DisplayedAd) {
        val content = ad.content
        if (content.imageUrl == null && content.destinationUrl == null) return
        mediaTask = submit(UrlAdsRuntime.mediaExecutor) {
            val metadata = if (content.imageUrl == null || content.title == null) {
                OpenGraphMetadataFetcher.fetchBest(
                    listOfNotNull(
                        content.adItem.affiliate?.productPageUrl?.takeIf { it.isNotBlank() },
                        content.adItem.url,
                        content.destinationUrl
                    ),
                    ad.config
                )
            } else {
                null
            }
            val bitmap = (content.imageUrl ?: metadata?.imageUrl)?.let { SafeImageLoader.loadBitmap(it, ad.config) }
            val title = metadata?.title?.takeIf { content.title == null && it.isNotBlank() }
            MainThreadDispatcher.post {
                if (!destroyed && displayedAd === ad) {
                    if (bitmap != null) {
                        ad.bitmap = bitmap
                        renderedBanner?.revealPicture(bitmap)
                    }
                    if (title != null) {
                        ad.content = content.copy(title = title)
                        renderedBanner?.titleView?.text = title
                        describe(ad.content)
                    }
                }
            }
        }
    }

    private fun setClickTarget(ad: DisplayedAd?) {
        val destination = ad?.content?.destinationUrl
        if (destination == null) {
            setOnClickListener(null)
            isClickable = false
            isFocusable = false
            foreground = null
            return
        }
        setOnClickListener { onAdTapped(ad, destination) }
        isFocusable = true
        foreground = RippleDrawable(
            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.urlads_affiliate_chip_bg)),
            null,
            Color.WHITE.toDrawable()
        )
    }

    private fun onAdTapped(ad: DisplayedAd, destination: String) {
        val item = ad.content.adItem
        val target = when (val check = ExternalUrlLauncher.validateLaunchTarget(destination, ad.config)) {
            is UrlValidationResult.Valid -> check.normalizedUrl
            is UrlValidationResult.Invalid -> {
                listener?.onAdError(
                    item,
                    UrlAdError(UrlAdErrorCode.WEB_RENDER_ERROR, "Blocked unsafe banner click URL: ${check.reason}")
                )
                return
            }
        }
        listener?.onAdClicked(item, target)
        // A banner has no page of its own, so IN_APP_WEBVIEW opens externally as well.
        if (ad.config.resolveClickBehavior(item) == ClickBehavior.CALLBACK_ONLY) return
        val result = ExternalUrlLauncher.launch(context, target, ad.config)
        if (result is ExternalLaunchResult.Failed) {
            listener?.onAdError(item, result.error)
        }
    }

    private fun updateTicker() {
        val shouldRun = !destroyed &&
            isAttachedToWindow &&
            windowVisibility == View.VISIBLE &&
            visibilityTracker.needsTicks(refreshMillis)
        if (!shouldRun) {
            stopTicker()
        } else if (!tickerRunning) {
            tickerRunning = true
            lastTickAtMillis = SystemClock.elapsedRealtime()
            postDelayed(ticker, TICK_MILLIS)
        }
    }

    private fun stopTicker() {
        tickerRunning = false
        removeCallbacks(ticker)
        visibilityTracker.onPaused()
    }

    private fun onTick() {
        val now = SystemClock.elapsedRealtime()
        val event = visibilityTracker.onTick(now - lastTickAtMillis, isMostlyVisible(), refreshMillis)
        tickerRunning = false
        updateTicker()
        when (event) {
            BannerVisibilityTracker.Event.IMPRESSION -> currentAd?.let { listener?.onAdImpression(it) }
            BannerVisibilityTracker.Event.REFRESH -> load()
            null -> Unit
        }
    }

    private fun isMostlyVisible(): Boolean {
        if (!isShown || width == 0 || height == 0 || !getGlobalVisibleRect(visibleRect)) return false
        return visibleRect.width().toLong() * visibleRect.height() * 2 >= width.toLong() * height
    }

    private val refreshMillis: Long
        get() = autoRefreshSeconds * 1_000L

    private fun submit(executor: ExecutorService, task: () -> Unit): Future<*>? = try {
        executor.submit(task)
    } catch (_: RejectedExecutionException) {
        null
    }

    companion object {
        /** Shortest accepted [autoRefreshSeconds]. */
        const val MIN_AUTO_REFRESH_SECONDS: Int = 30

        private const val TICK_MILLIS = 250L
    }
}
