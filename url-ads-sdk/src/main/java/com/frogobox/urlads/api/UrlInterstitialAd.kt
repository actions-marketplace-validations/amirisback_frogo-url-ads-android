package com.frogobox.urlads.api

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.frogobox.urlads.internal.engine.FallbackLoadCoordinator
import com.frogobox.urlads.internal.engine.FrequencyCapManager
import com.frogobox.urlads.internal.engine.LoadOutcome
import com.frogobox.urlads.internal.engine.OpenGraphMetadataFetcher
import com.frogobox.urlads.internal.engine.PreparedAd
import com.frogobox.urlads.internal.lifecycle.ActivityStateGuard
import com.frogobox.urlads.internal.lifecycle.MainThreadDispatcher
import com.frogobox.urlads.internal.lifecycle.UrlAdsRuntime
import com.frogobox.urlads.internal.ui.SafeImageLoader
import com.frogobox.urlads.internal.ui.UrlInterstitialActivity
import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdErrorCode
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlAdsConfig
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * AdMob-like interstitial ad controller with `load()` -> `isReady` -> `show()` lifecycle.
 *
 * Retains no `Activity` reference to guarantee zero host Activity memory leaks.
 */
class UrlInterstitialAd(context: Context) {

    private val lifecycleLock = Any()
    private val preparedAdRef = AtomicReference<PreparedAd?>(null)
    private val activeLoadFutureRef = AtomicReference<Future<*>?>(null)
    private val activePrefetchFutureRef = AtomicReference<Future<*>?>(null)
    private val pendingLoadCallbacks = mutableListOf<UrlInterstitialLoadCallback>()
    private var loading = false
    private val destroyedFlag = AtomicBoolean(false)

    val isReady: Boolean
        @JvmName("isReady")
        get() = !destroyedFlag.get() && preparedAdRef.get() != null

    /**
     * Loads the next ad. A call made while a load is already running joins it, and its
     * [callback] receives the same result.
     */
    @JvmOverloads
    fun load(callback: UrlInterstitialLoadCallback? = null) {
        if (destroyedFlag.get()) return

        // Join before validating: sources or caps may have changed since the running load began.
        synchronized(lifecycleLock) {
            if (loading) {
                callback?.let(pendingLoadCallbacks::add)
                return
            }
        }

        val runtimeState = UrlAdsRuntime.currentState()
        if (runtimeState == null) {
            dispatchLoadFailure(
                callback,
                UrlAdError(
                    code = UrlAdErrorCode.NOT_INITIALIZED,
                    message = "UrlAdsSdk.initialize() must be called before load()"
                )
            )
            return
        }

        val config = runtimeState.config
        val capCheck = UrlAdsRuntime.frequencyCapManager.checkEligibility(config)
        if (capCheck is FrequencyCapManager.CheckResult.Capped) {
            dispatchLoadFailure(
                callback,
                UrlAdError(
                    code = UrlAdErrorCode.FREQUENCY_CAPPED,
                    message = capCheck.reason
                )
            )
            return
        }

        val sanitizedPool = runtimeState.sanitizedPool
        if (sanitizedPool.isEmpty()) {
            dispatchLoadFailure(
                callback,
                UrlAdError(
                    code = UrlAdErrorCode.EMPTY_OR_INVALID_SOURCES,
                    message = "No valid ad URLs available after security sanitization"
                )
            )
            return
        }

        synchronized(lifecycleLock) {
            if (destroyedFlag.get()) return
            callback?.let(pendingLoadCallbacks::add)
            if (loading) return
            loading = true
            preparedAdRef.set(null)
        }

        val coordinator = FallbackLoadCoordinator(
            rotationEngine = UrlAdsRuntime.rotationEngine,
            prober = UrlAdsRuntime.preflightProber,
            hostResolver = UrlAdsRuntime.hostResolver
        )

        val futureHolder = AtomicReference<Future<*>?>(null)
        val taskCompleted = AtomicBoolean(false)
        val future = try {
            UrlAdsRuntime.backgroundExecutor.submit {
                try {
                    val outcome = coordinator.executeLoad(
                        pool = sanitizedPool,
                        config = config,
                        isCancelled = { destroyedFlag.get() || Thread.currentThread().isInterrupted }
                    )

                    if (destroyedFlag.get()) return@submit

                    when (outcome) {
                        is LoadOutcome.Loaded -> {
                            preparedAdRef.set(outcome.preparedAd)
                            if (destroyedFlag.get()) {
                                preparedAdRef.set(null)
                                return@submit
                            }
                            if (outcome.preparedAd.resolvedContentType == AdContentType.AFFILIATE_CARD) {
                                prefetchAffiliateMedia(outcome.preparedAd, config)
                            }
                            finishLoad { it.onAdLoaded(outcome.preparedAd.adItem) }
                        }

                        is LoadOutcome.Failed -> {
                            finishLoad { it.onAdFailedToLoad(outcome.error) }
                        }

                        is LoadOutcome.Cancelled -> Unit
                    }
                } catch (e: RuntimeException) {
                    val error = UrlAdError(
                        code = UrlAdErrorCode.WEB_RENDER_ERROR,
                        message = "Ad load failed unexpectedly: ${e.message.orEmpty()}",
                        cause = e
                    )
                    finishLoad { it.onAdFailedToLoad(error) }
                } finally {
                    synchronized(lifecycleLock) {
                        taskCompleted.set(true)
                        val ownFuture = futureHolder.get()
                        if (ownFuture != null && activeLoadFutureRef.get() === ownFuture) {
                            activeLoadFutureRef.set(null)
                        }
                    }
                }
            }
        } catch (e: RuntimeException) {
            val error = UrlAdError(
                code = UrlAdErrorCode.WEB_RENDER_ERROR,
                message = "Failed to schedule ad load: ${e.message.orEmpty()}",
                cause = e
            )
            finishLoad { it.onAdFailedToLoad(error) }
            return
        }

        synchronized(lifecycleLock) {
            futureHolder.set(future)
            when {
                destroyedFlag.get() -> future.cancel(true)
                !taskCompleted.get() -> activeLoadFutureRef.set(future)
            }
        }
    }

    @JvmOverloads
    fun show(activity: Activity, callback: UrlInterstitialShowCallback? = null) {
        fun fail(code: UrlAdErrorCode, message: String, adItem: UrlAdItem? = null, cause: Throwable? = null) =
            dispatchShowError(callback, adItem, UrlAdError(code = code, message = message, cause = cause))

        val config = UrlAdsRuntime.currentConfig()
        when {
            destroyedFlag.get() ->
                return fail(UrlAdErrorCode.AD_NOT_READY, "UrlInterstitialAd has been destroyed")

            config == null ->
                return fail(UrlAdErrorCode.NOT_INITIALIZED, "UrlAdsSdk.initialize() must be called before show()")

            !ActivityStateGuard.isUsable(activity) ->
                return fail(
                    UrlAdErrorCode.INVALID_ACTIVITY_STATE,
                    "Host Activity is finishing or destroyed",
                    preparedAdRef.get()?.adItem
                )

            UrlAdsRuntime.sessionRegistry.isShowing ->
                return fail(UrlAdErrorCode.ALREADY_SHOWING, ALREADY_SHOWING_MESSAGE, preparedAdRef.get()?.adItem)
        }

        val capCheck = UrlAdsRuntime.frequencyCapManager.checkEligibility(config)
        if (capCheck is FrequencyCapManager.CheckResult.Capped) {
            return fail(UrlAdErrorCode.FREQUENCY_CAPPED, capCheck.reason, preparedAdRef.get()?.adItem)
        }

        val prepared = preparedAdRef.getAndSet(null)
            ?: return fail(UrlAdErrorCode.AD_NOT_READY, "Interstitial ad is not ready; call load() first")

        if (!UrlAdsRuntime.sessionRegistry.tryAcquireDisplay()) {
            if (!destroyedFlag.get()) {
                preparedAdRef.compareAndSet(null, prepared)
            }
            return fail(UrlAdErrorCode.ALREADY_SHOWING, ALREADY_SHOWING_MESSAGE, prepared.adItem)
        }

        val session = UrlAdsRuntime.sessionRegistry.register(
            adItem = prepared.adItem,
            resolvedUrl = prepared.resolvedUrl,
            resolvedContentType = prepared.resolvedContentType,
            configSnapshot = config,
            showCallback = callback,
            onShowedInternal = {
                UrlAdsRuntime.frequencyCapManager.recordImpression()
            },
            onDismissedInternal = {
                UrlAdsRuntime.frequencyCapManager.recordDismissal()
            }
        )

        val launchIntent = Intent(activity, UrlInterstitialActivity::class.java).apply {
            putExtra(UrlInterstitialActivity.EXTRA_SESSION_TOKEN, session.token)
        }

        try {
            activity.startActivity(launchIntent)
        } catch (e: RuntimeException) {
            UrlAdsRuntime.sessionRegistry.remove(session.token)
            UrlAdsRuntime.sessionRegistry.releaseDisplay()
            val message = when (e) {
                is ActivityNotFoundException -> "UrlInterstitialActivity is not registered in manifest"
                is SecurityException -> "SecurityException while launching interstitial Activity"
                else -> "Failed to start interstitial Activity: ${e.message}"
            }
            fail(UrlAdErrorCode.INVALID_ACTIVITY_STATE, message, prepared.adItem, e)
        }
    }

    /**
     * Cancels any in-flight load or prefetch and clears prepared ad state.
     */
    fun destroy() {
        synchronized(lifecycleLock) {
            destroyedFlag.set(true)
            loading = false
            pendingLoadCallbacks.clear()
            preparedAdRef.set(null)
            activeLoadFutureRef.getAndSet(null)?.cancel(true)
            activePrefetchFutureRef.getAndSet(null)?.cancel(true)
        }
    }

    private fun prefetchAffiliateMedia(
        preparedAd: PreparedAd,
        config: UrlAdsConfig
    ) {
        if (destroyedFlag.get()) return
        val futureHolder = AtomicReference<Future<*>?>(null)
        val taskCompleted = AtomicBoolean(false)
        val future = try {
            UrlAdsRuntime.mediaExecutor.submit {
                try {
                    if (destroyedFlag.get()) return@submit
                    val meta = preparedAd.adItem.affiliate
                    val explicitImage = meta?.imageUrl?.takeIf { it.isNotBlank() }
                    val candidates = buildList {
                        meta?.productPageUrl?.takeIf { it.isNotBlank() }?.let(::add)
                        add(preparedAd.resolvedUrl)
                    }
                    val detectedPlatform = meta?.platform ?: AffiliatePlatform.detect(preparedAd.resolvedUrl)
                    val shouldFetchOg = explicitImage == null ||
                        detectedPlatform == AffiliatePlatform.PLAY_STORE ||
                        detectedPlatform.isSocialOrCreator
                    val og = if (shouldFetchOg) {
                        OpenGraphMetadataFetcher.fetchBest(candidates, config)
                    } else {
                        null
                    }
                    val imageToWarm = explicitImage ?: og?.imageUrl
                    if (imageToWarm != null && !destroyedFlag.get()) {
                        SafeImageLoader.prefetch(imageToWarm, config)
                    }
                    val galleryToWarm = meta?.galleryUrls?.takeIf { it.isNotEmpty() } ?: og?.screenshotUrls.orEmpty()
                    galleryToWarm.take(3).forEach { mediaUrl ->
                        if (!destroyedFlag.get()) {
                            SafeImageLoader.prefetch(mediaUrl, config)
                        }
                    }
                } finally {
                    synchronized(lifecycleLock) {
                        taskCompleted.set(true)
                        val ownFuture = futureHolder.get()
                        if (ownFuture != null && activePrefetchFutureRef.get() === ownFuture) {
                            activePrefetchFutureRef.set(null)
                        }
                    }
                }
            }
        } catch (_: RuntimeException) {
            return
        }

        synchronized(lifecycleLock) {
            futureHolder.set(future)
            when {
                destroyedFlag.get() -> future.cancel(true)
                !taskCompleted.get() -> {
                    activePrefetchFutureRef.getAndSet(future)?.cancel(true)
                }
            }
        }
    }

    /** Ends the current load and delivers its result to every caller that joined it. */
    private fun finishLoad(notify: (UrlInterstitialLoadCallback) -> Unit) {
        val callbacks = synchronized(lifecycleLock) {
            loading = false
            pendingLoadCallbacks.toList().also { pendingLoadCallbacks.clear() }
        }
        if (callbacks.isEmpty()) return
        MainThreadDispatcher.post {
            callbacks.forEach { callback ->
                if (!destroyedFlag.get()) notify(callback)
            }
        }
    }

    private fun dispatchLoadFailure(
        callback: UrlInterstitialLoadCallback?,
        error: UrlAdError
    ) {
        MainThreadDispatcher.post {
            if (!destroyedFlag.get()) {
                callback?.onAdFailedToLoad(error)
            }
        }
    }

    private fun dispatchShowError(
        callback: UrlInterstitialShowCallback?,
        adItem: UrlAdItem?,
        error: UrlAdError
    ) {
        MainThreadDispatcher.post {
            callback?.onAdError(adItem, error)
        }
    }

    private companion object {
        const val ALREADY_SHOWING_MESSAGE = "Another interstitial ad is currently being displayed"
    }
}
