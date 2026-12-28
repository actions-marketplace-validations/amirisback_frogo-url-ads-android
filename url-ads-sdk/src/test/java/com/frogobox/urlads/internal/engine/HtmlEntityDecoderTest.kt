package com.frogobox.urlads.internal.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlEntityDecoderTest {

    @Test
    fun decodesNamedAndNumericEntities() {
        assertEquals("Tom & \"Jerry\" 's <b>", HtmlEntityDecoder.decode("Tom &amp; &quot;Jerry&quot; &#39;s &lt;b&gt;"))
        assertEquals("Hijab – Baju’s", HtmlEntityDecoder.decode("Hijab &#8211; Baju&#x2019;s"))
        assertEquals("🔥", HtmlEntityDecoder.decode("&#x1F525;"))
    }

    @Test
    fun decodesOnlyOnce() {
        assertEquals("&lt;b&gt;", HtmlEntityDecoder.decode("&amp;lt;b&amp;gt;"))
    }

    @Test
    fun leavesUnknownAndInvalidEntitiesAlone() {
        listOf("a & b", "&unknown;", "&#0;", "&#xD800;", "&#9999999;", "?a=1&b=2").forEach {
            assertEquals(it, HtmlEntityDecoder.decode(it))
        }
    }
}
