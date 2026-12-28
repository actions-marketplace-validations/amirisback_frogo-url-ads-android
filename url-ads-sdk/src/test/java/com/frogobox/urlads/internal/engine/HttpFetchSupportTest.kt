package com.frogobox.urlads.internal.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpFetchSupportTest {

    @Test
    fun keepsTheHostWhenTheBaseUrlHasNoPath() {
        assertEquals("https://example.com/login", HttpFetchSupport.resolveUrl("https://example.com", "login"))
        assertEquals("https://example.com/login", HttpFetchSupport.resolveUrl("https://example.com?a=1", "login"))
        assertEquals("https://example.com:8443/a.png", HttpFetchSupport.resolveUrl("https://example.com:8443", "a.png"))
    }

    @Test
    fun resolvesQueryOnlyReferencesAgainstTheSamePage() {
        assertEquals("https://example.com/p/item?v=2", HttpFetchSupport.resolveUrl("https://example.com/p/item?v=1", "?v=2"))
        assertEquals("https://example.com/?v=2", HttpFetchSupport.resolveUrl("https://example.com", "?v=2"))
    }

    @Test
    fun resolvesAbsoluteRootAndSchemeRelativeReferences() {
        val base = "https://example.com/a/b"
        assertEquals("https://other.example/x", HttpFetchSupport.resolveUrl(base, " https://other.example/x "))
        assertEquals("https://example.com/x", HttpFetchSupport.resolveUrl(base, "/x"))
        assertEquals("https://example.com/a/x", HttpFetchSupport.resolveUrl(base, "x"))
        assertEquals("https://cdn.example/x", HttpFetchSupport.resolveUrl(base, "//cdn.example/x"))
    }

    @Test
    fun recognisesOnlyRedirectStatusCodes() {
        listOf(301, 302, 303, 307, 308).forEach { assertTrue("$it", HttpFetchSupport.isRedirect(it)) }
        listOf(200, 300, 304, 404).forEach { assertFalse("$it", HttpFetchSupport.isRedirect(it)) }
    }
}
