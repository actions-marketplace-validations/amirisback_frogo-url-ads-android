package com.frogobox.urlads

import android.app.Activity
import android.app.Instrumentation
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.frogobox.urlads.api.UrlAdsSdk
import com.frogobox.urlads.api.UrlInterstitialAd
import com.frogobox.urlads.api.UrlInterstitialLoadCallback
import com.frogobox.urlads.api.UrlInterstitialShowCallback
import com.frogobox.urlads.internal.engine.HostResolver
import com.frogobox.urlads.internal.engine.ProbeResult
import com.frogobox.urlads.internal.engine.UrlPreflightProber
import com.frogobox.urlads.internal.lifecycle.UrlAdsRuntime
import com.frogobox.urlads.internal.ui.CountdownCloseView
import com.frogobox.urlads.internal.ui.InteractiveSwipeDeckView
import com.frogobox.urlads.internal.ui.MutedLoopingVideoView
import com.frogobox.urlads.internal.ui.UrlAdsWebViewClient
import com.frogobox.urlads.internal.ui.UrlInterstitialActivity
import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliateMetadata
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdErrorCode
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlAdsConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Offline-safe edge cases on a live window: broken pages, recreation, redirects, video and touch. */
@RunWith(AndroidJUnit4::class)
class UrlAdEdgeCaseE2ETest {

    private lateinit var instrumentation: Instrumentation
    private val events = CopyOnWriteArrayList<String>()

    private val recordingCallback = object : UrlInterstitialShowCallback {
        override fun onAdShowed(adItem: UrlAdItem) { events += "showed" }
        override fun onAdClicked(adItem: UrlAdItem, targetUrl: String) { events += "clicked:$targetUrl" }
        override fun onAdDismissed(adItem: UrlAdItem) { events += "dismissed" }
        override fun onAdError(adItem: UrlAdItem?, error: UrlAdError) { events += "error:${error.code}" }
    }

    @Before
    fun setUp() {
        instrumentation = InstrumentationRegistry.getInstrumentation()
        UrlAdsRuntime.resetForTesting()
        UrlAdsRuntime.hostResolver = HostResolver { true }
        UrlAdsRuntime.preflightProber = UrlPreflightProber { url, _ ->
            ProbeResult.Success(resolvedUrl = url, statusCode = 200, contentType = "text/html")
        }
    }

    @After
    fun tearDown() {
        UrlAdsRuntime.resetForTesting()
    }

    @Test
    fun e2e_unreachablePageReportsErrorUnlocksCloseAndHidesTheInAppButton() {
        val item = UrlAdItem(
            url = "https://127.0.0.1:1/ad",
            title = "Broken page",
            ctaText = "Buka",
            contentType = AdContentType.WEB_PAGE,
            clickBehavior = ClickBehavior.IN_APP_WEBVIEW
        )

        withInterstitial(item) { interstitial ->
            assertTrue("events=$events", waitForEvent("error:${UrlAdErrorCode.WEB_RENDER_ERROR}"))
            onMain {
                val views = interstitial.window.decorView.withDescendants().toList()
                val errorTitle = interstitial.getString(R.string.urlads_error_title)
                assertTrue(views.any { it is TextView && it.text.toString() == errorTitle && it.isShown })
                assertFalse(views.any { it is TextView && it.text.toString() == "Buka" && it.isShown })
                closeViewOf(interstitial).performClick()
            }
            assertTrue("Close must work at once on an error page", waitForEvent("dismissed"))
        }
        assertEquals(listOf("showed", "error:${UrlAdErrorCode.WEB_RENDER_ERROR}", "dismissed"), events)
    }

    @Test
    fun e2e_recreatedInterstitialKeepsOneImpressionAndItsCountdown() {
        val item = UrlAdItem(
            url = "https://s.shopee.co.id/e2eRecreate",
            title = "Recreate",
            durationSeconds = 30,
            affiliate = AffiliateMetadata(platform = AffiliatePlatform.SHOPEE)
        )

        withInterstitial(item) { interstitial ->
            assertTrue(waitForEvent("showed"))
            val monitor = instrumentation.addMonitor(UrlInterstitialActivity::class.java.name, null, false)
            onMain { interstitial.recreate() }
            val recreated = monitor.waitForActivityWithTimeout(TIMEOUT_MS)
            instrumentation.removeMonitor(monitor)
            assertNotNull(recreated)
            instrumentation.waitForIdleSync()

            onMain {
                closeViewOf(recreated).performClick()
                assertFalse("The countdown must still lock Close", recreated.isFinishing)
                recreated.finish()
            }
            assertTrue(waitForEvent("dismissed"))
        }
        assertEquals(listOf("showed", "dismissed"), events)
        assertEquals(1, UrlAdsSdk.getSessionImpressionCount())
    }

    @Test
    fun e2e_redirectsAfterATapCountAsOneClick() {
        val clicks = mutableListOf<String>()
        val failures = mutableListOf<UrlAdErrorCode>()
        onMain {
            val webView = WebView(instrumentation.targetContext)
            val client = UrlAdsWebViewClient(
                adItem = UrlAdItem(url = "https://example.com/ad", clickBehavior = ClickBehavior.IN_APP_WEBVIEW),
                config = UrlAdsConfig.Builder().build(),
                onPageReady = {},
                onUserClick = { clicks += it },
                onOpenExternal = {},
                onRenderError = { code, _ -> failures += code },
                onRenderProcessCrashed = {}
            )
            fun navigate(url: String, redirect: Boolean) =
                client.shouldOverrideUrlLoading(webView, TapRequest(url, redirect))

            assertFalse(navigate("https://example.com/buy", redirect = false))
            repeat(5) { hop -> assertFalse(navigate("https://example.com/hop$hop", redirect = true)) }
            assertTrue("An endless redirect chain must stop", navigate("https://example.com/hop5", redirect = true))
            webView.destroy()
        }
        assertEquals(listOf("https://example.com/buy"), clicks)
        assertEquals(listOf(UrlAdErrorCode.WEB_RENDER_ERROR), failures)
    }

    @Test
    fun e2e_promoVideoStartsAndShowsFrames() = withHost { host ->
        val ready = CountDownLatch(1)
        lateinit var video: MutedLoopingVideoView
        onMain {
            video = MutedLoopingVideoView(host)
            host.rootContainer.addView(video, FrameLayout.LayoutParams(320, 320))
            // The raw resource belongs to the test APK, so it is addressed through that package
            val testPackage = instrumentation.context.packageName
            video.play(Uri.parse("android.resource://$testPackage/raw/promo_clip")) { ready.countDown() }
        }

        assertTrue("The video never became ready", ready.await(TIMEOUT_MS, TimeUnit.MILLISECONDS))
        assertTrue("The video never drew a frame", pollUntil(TIMEOUT_MS) {
            var hasPicture = false
            onMain {
                val frame = video.bitmap
                hasPicture = video.alpha == 1f && frame != null && frame.getPixel(160, 160) != 0
                frame?.recycle()
            }
            hasPicture
        })
        onMain {
            video.release()
            assertEquals(View.GONE, video.visibility)
        }
    }

    @Test
    fun e2e_brokenPromoVideoHidesItself() = withHost { host ->
        lateinit var video: MutedLoopingVideoView
        onMain {
            video = MutedLoopingVideoView(host)
            host.rootContainer.addView(video, FrameLayout.LayoutParams(320, 320))
            video.play(Uri.parse("file:///does/not/exist.mp4")) { events += "ready" }
        }
        assertTrue(pollUntil(TIMEOUT_MS) {
            var hidden = false
            onMain { hidden = video.visibility == View.GONE }
            hidden
        })
        assertTrue(events.isEmpty())
    }

    @Test
    fun e2e_swipeDeckReactsToSwipeTapAndCancel() = withHost { host ->
        val positions = mutableListOf<Int>()
        val screenshots = List(3) { createBitmap(64, 64) }
        lateinit var deck: InteractiveSwipeDeckView
        onMain {
            deck = InteractiveSwipeDeckView(host).apply {
                configure(accentColor = 0xFF00C853.toInt()) { position, _ -> positions += position }
            }
            host.rootContainer.addView(deck, FrameLayout.LayoutParams(600, 800))
            deck.setScreenshots(screenshots)
        }
        instrumentation.waitForIdleSync()
        assertTrue(pollUntil(TIMEOUT_MS) { deck.width == 600 })

        onMain {
            deck.touch(MotionEvent.ACTION_DOWN, 500f)
            deck.touch(MotionEvent.ACTION_MOVE, 200f)
            deck.touch(MotionEvent.ACTION_UP, 100f)
            deck.touch(MotionEvent.ACTION_DOWN, 300f)
            deck.touch(MotionEvent.ACTION_UP, 300f)
            deck.touch(MotionEvent.ACTION_DOWN, 500f)
            deck.touch(MotionEvent.ACTION_CANCEL, 100f)
            deck.performClick()
        }

        assertEquals("start, swipe, tap, accessibility click", listOf(1, 2, 3, 1), positions)
    }

    private fun withInterstitial(item: UrlAdItem, block: (UrlInterstitialActivity) -> Unit) {
        UrlAdsSdk.initialize(instrumentation.targetContext) {
            adSources = listOf(item)
            clickBehavior = ClickBehavior.CALLBACK_ONLY
        }
        val ad = UrlInterstitialAd(instrumentation.targetContext)
        val loaded = CountDownLatch(1)
        val loadError = AtomicReference<UrlAdError?>(null)
        ad.load(object : UrlInterstitialLoadCallback {
            override fun onAdLoaded(adItem: UrlAdItem) = loaded.countDown()
            override fun onAdFailedToLoad(error: UrlAdError) = loadError.set(error)
        })
        assertTrue("load error: ${loadError.get()}", loaded.await(TIMEOUT_MS, TimeUnit.MILLISECONDS))

        val monitor = instrumentation.addMonitor(UrlInterstitialActivity::class.java.name, null, false)
        withHost { host ->
            onMain { ad.show(host, recordingCallback) }
            val interstitial = monitor.waitForActivityWithTimeout(TIMEOUT_MS)
            instrumentation.removeMonitor(monitor)
            assertNotNull("The interstitial did not open", interstitial)
            block(interstitial as UrlInterstitialActivity)
        }
        ad.destroy()
    }

    private fun withHost(block: (TestHostActivity) -> Unit) {
        ActivityScenario.launch(TestHostActivity::class.java).use { scenario ->
            lateinit var host: TestHostActivity
            scenario.onActivity { host = it }
            block(host)
        }
    }

    private fun closeViewOf(activity: Activity): CountdownCloseView =
        activity.window.decorView.withDescendants().filterIsInstance<CountdownCloseView>().first()

    private fun waitForEvent(event: String): Boolean = pollUntil(TIMEOUT_MS) { event in events }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun View.touch(action: Int, x: Float) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, 400f, 0)
        dispatchTouchEvent(event)
        event.recycle()
    }

    /** A main-frame navigation that carries the user's gesture, as WebView reports it. */
    private class TapRequest(private val url: String, private val redirect: Boolean) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame(): Boolean = true
        override fun isRedirect(): Boolean = redirect
        override fun hasGesture(): Boolean = true
        override fun getMethod(): String = "GET"
        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
