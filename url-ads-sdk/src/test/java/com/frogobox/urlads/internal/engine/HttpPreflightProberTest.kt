package com.frogobox.urlads.internal.engine

import com.frogobox.urlads.model.UrlAdErrorCode
import com.frogobox.urlads.model.UrlAdsConfig
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** Runs the prober against a local HTTP server, so every hop is a real request. */
class HttpPreflightProberTest {

    private val clock = object : UrlAdsClock {
        override fun elapsedRealtimeMillis(): Long = System.nanoTime() / 1_000_000L
    }
    private val prober = HttpPreflightProber(clock)
    private val config = UrlAdsConfig.Builder().allowHttp(true).build()
    private val requests = CopyOnWriteArrayList<String>()
    private lateinit var server: HttpServer
    private lateinit var origin: String

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests += "${exchange.requestMethod} ${exchange.requestURI}"
            when (exchange.requestURI.toString()) {
                "/" -> exchange.redirect("landing")
                "/landing" -> exchange.redirect("?step=2")
                "/loop" -> exchange.redirect("/loop")
                "/no-location" -> exchange.reply(302)
                "/no-head" -> exchange.reply(if (exchange.requestMethod == "HEAD") 405 else 200)
                "/apk" -> {
                    exchange.responseHeaders.add("Content-Type", "application/vnd.android.package-archive")
                    exchange.reply(200)
                }
                "/missing" -> exchange.reply(404)
                else -> exchange.reply(200)
            }
        }
        server.start()
        origin = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun followsRelativeAndQueryOnlyRedirectsOnTheSameHost() {
        val result = prober.probe(origin, config)

        assertEquals("$origin/landing?step=2", (result as ProbeResult.Success).resolvedUrl)
        assertEquals(listOf("HEAD /", "HEAD /landing", "HEAD /landing?step=2"), requests)
    }

    @Test
    fun retriesWithGetWhenHeadIsRejected() {
        assertTrue(prober.probe("$origin/no-head", config) is ProbeResult.Success)
        assertEquals(listOf("HEAD /no-head", "GET /no-head"), requests)
    }

    @Test
    fun failsOnLoopsMissingLocationHttpErrorsAndDownloads() {
        listOf("/loop", "/no-location", "/missing", "/apk").forEach { path ->
            val failure = prober.probe("$origin$path", config) as ProbeResult.Failure
            assertEquals(path, UrlAdErrorCode.WEB_RENDER_ERROR, failure.errorCode)
        }
    }

    @Test
    fun reportsNetworkUnavailableWhenNothingListens() {
        server.stop(0)

        val failure = prober.probe("$origin/any", config) as ProbeResult.Failure
        assertEquals(UrlAdErrorCode.NETWORK_UNAVAILABLE, failure.errorCode)
    }

    private fun HttpExchange.redirect(location: String) {
        responseHeaders.add("Location", location)
        reply(302)
    }

    private fun HttpExchange.reply(status: Int) {
        sendResponseHeaders(status, -1)
        close()
    }
}
