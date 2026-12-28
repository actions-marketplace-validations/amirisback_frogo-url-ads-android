package com.frogobox.urlads.internal.engine

import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException

/** Request helpers shared by every [HttpURLConnection] client in the SDK. */
internal object HttpFetchSupport {

    const val MAX_MEDIA_REDIRECTS = 3

    private const val MEDIA_CONNECT_TIMEOUT_MS = 6_000
    private const val MEDIA_READ_TIMEOUT_MS = 8_000
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)

    fun isRedirect(statusCode: Int): Boolean = statusCode in REDIRECT_STATUS_CODES

    /** Opens a GET connection for page metadata and images. Redirects are left to the caller to validate. */
    fun openMediaConnection(url: String, accept: String): HttpURLConnection? {
        val connection = URI(url).toURL().openConnection() as? HttpURLConnection ?: return null
        return connection.apply {
            instanceFollowRedirects = false
            connectTimeout = MEDIA_CONNECT_TIMEOUT_MS
            readTimeout = MEDIA_READ_TIMEOUT_MS
            useCaches = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", BROWSER_USER_AGENT)
            setRequestProperty("Accept", accept)
        }
    }

    /**
     * Resolves a `Location` header or an HTML link against [baseUrl].
     *
     * [URI.resolve] alone glues `login` onto `https://example.com` as `https://example.comlogin`, which is
     * another host, and drops the last path segment for query-only links such as `?page=2`.
     */
    @Throws(URISyntaxException::class, IllegalArgumentException::class)
    fun resolveUrl(baseUrl: String, reference: String): String {
        val base = URI(baseUrl)
        val origin = "${base.scheme}://${base.rawAuthority}"
        val path = base.rawPath.orEmpty().ifEmpty { "/" }
        val trimmed = reference.trim()
        return if (trimmed.startsWith("?")) {
            URI("$origin$path$trimmed").toString()
        } else {
            URI("$origin$path").resolve(trimmed).toString()
        }
    }
}
