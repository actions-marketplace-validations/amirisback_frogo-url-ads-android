package com.frogobox.urlads

import android.app.Instrumentation
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.frogobox.urlads.api.UrlAdsSdk
import com.frogobox.urlads.api.UrlBannerAdView
import com.frogobox.urlads.api.UrlBannerListener
import com.frogobox.urlads.internal.engine.HostResolver
import com.frogobox.urlads.internal.engine.ProbeResult
import com.frogobox.urlads.internal.engine.UrlPreflightProber
import com.frogobox.urlads.internal.lifecycle.UrlAdsRuntime
import com.frogobox.urlads.model.AffiliateMetadata
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdErrorCode
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlBannerSize
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/** Offline-safe instrumentation suite for [UrlBannerAdView] on a live window. */
@RunWith(AndroidJUnit4::class)
class UrlBannerE2ETest {

    private lateinit var instrumentation: Instrumentation
    private val events = CopyOnWriteArrayList<String>()

    private val recordingListener = object : UrlBannerListener {
        override fun onAdLoaded(adItem: UrlAdItem) { events += "loaded:${adItem.id}" }
        override fun onAdFailedToLoad(error: UrlAdError) { events += "failed:${error.code}" }
        override fun onAdImpression(adItem: UrlAdItem) { events += "impression:${adItem.id}" }
        override fun onAdClicked(adItem: UrlAdItem, targetUrl: String) { events += "clicked:$targetUrl" }
        override fun onAdError(adItem: UrlAdItem, error: UrlAdError) { events += "error:${error.code}" }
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
    fun e2e_bannerLoadsCountsOneImpressionAndReportsClick() = withBanner { banner ->
        initialize(maxImpressions = 1, product("a"))
        onMain { banner.load() }

        assertTrue(waitFor("loaded:a"))
        assertTrue("Impression must follow once visible", waitFor("impression:a"))
        onMain {
            assertEquals(dp(banner, 50), banner.height)
            assertTrue(textsIn(banner).containsAll(listOf("Ad", "Produk a", "Beli di Tokopedia")))
            assertTrue(banner.performClick())
        }

        assertTrue(waitFor("clicked:https://www.tokopedia.com/toko/a"))
        assertEquals(1, events.count { it == "impression:a" })
        assertEquals("Banners must not use up the interstitial cap", 0, UrlAdsSdk.getSessionImpressionCount())
    }

    @Test
    fun e2e_hiddenBannerGetsNoImpression() = withBanner { banner ->
        initialize(maxImpressions = null, product("a"))
        onMain {
            banner.visibility = View.INVISIBLE
            banner.load()
        }

        assertTrue(waitFor("loaded:a"))
        assertFalse(waitFor("impression:a", timeoutMs = 2_000L))
    }

    @Test
    fun e2e_loadRotatesAndResizeKeepsTheAd() = withBanner { banner ->
        initialize(maxImpressions = null, product("a"), product("b"))
        onMain { banner.load() }
        assertTrue(waitFor("loaded:a"))
        onMain { banner.load() }
        assertTrue(waitFor("loaded:b"))

        onMain { banner.bannerSize = UrlBannerSize.MEDIUM_RECTANGLE }
        instrumentation.waitForIdleSync()
        onMain {
            assertEquals("b", banner.currentAd?.id)
            assertEquals(dp(banner, 250), banner.height)
            assertTrue("Produk b" in textsIn(banner))
        }
    }

    @Test
    fun e2e_loadBeforeInitializeFailsAndDestroyStopsTheView() = withBanner { banner ->
        onMain { banner.load() }
        assertTrue(waitFor("failed:${UrlAdErrorCode.NOT_INITIALIZED}"))

        initialize(maxImpressions = null, product("a"))
        onMain {
            banner.load()
            banner.destroy()
            banner.load()
        }
        assertFalse(waitFor("loaded:a", timeoutMs = 1_000L))
        onMain {
            assertNull(banner.currentAd)
            assertEquals(0, banner.childCount)
        }
    }

    private fun withBanner(block: (UrlBannerAdView) -> Unit) {
        ActivityScenario.launch(TestHostActivity::class.java).use { scenario ->
            lateinit var banner: UrlBannerAdView
            scenario.onActivity { host ->
                banner = UrlBannerAdView(host).apply { listener = recordingListener }
                host.rootContainer.addView(
                    banner,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            block(banner)
            onMain { banner.destroy() }
        }
    }

    private fun initialize(maxImpressions: Int?, vararg items: UrlAdItem) {
        UrlAdsSdk.initialize(instrumentation.targetContext) {
            adSources = items.toList()
            maxImpressionsPerSession = maxImpressions
            clickBehavior = ClickBehavior.CALLBACK_ONLY
        }
    }

    private fun product(id: String) = UrlAdItem(
        id = id,
        url = "https://www.tokopedia.com/toko/$id",
        title = "Produk $id",
        affiliate = AffiliateMetadata(platform = AffiliatePlatform.TOKOPEDIA, price = "49,9RB")
    )

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun waitFor(event: String, timeoutMs: Long = 5_000L): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            instrumentation.waitForIdleSync()
            if (event in events) return true
            Thread.sleep(50L)
        }
        return false
    }

    private fun dp(view: View, value: Int): Int = (value * view.resources.displayMetrics.density + 0.5f).toInt()

    private fun textsIn(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { textsIn(view.getChildAt(it)) }
        else -> emptyList()
    }
}
