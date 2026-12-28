package com.frogobox.sample

import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.ClickBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceDraftTest {

    @Test
    fun blankUrlAddsNothing() {
        assertNull(SourceDraft(url = "   ", title = "Promo").toAdItem())
    }

    @Test
    fun plainWebUrlKeepsTheChosenTypeAndHasNoAffiliateData() {
        val item = SourceDraft(url = " https://example.org/promo ", title = " Promo ", weight = "0").toAdItem()

        assertEquals("https://example.org/promo", item?.url)
        assertEquals("Promo", item?.title)
        assertEquals(1, item?.weight)
        assertEquals(AdContentType.AUTO, item?.contentType)
        assertNull(item?.affiliate)
        assertNull(item?.clickUrl)
        assertNull(item?.clickBehavior)
    }

    @Test
    fun storeUrlBecomesAnAffiliateCard() {
        val url = "https://s.shopee.co.id/2BHPtm46t8"
        val item = SourceDraft(url = url, price = "21,8RB", soldCount = " ").toAdItem()

        assertEquals(AdContentType.AFFILIATE_CARD, item?.contentType)
        assertEquals(url, item?.clickUrl)
        assertEquals(ClickBehavior.EXTERNAL_BROWSER, item?.clickBehavior)
        assertEquals(AffiliatePlatform.SHOPEE.defaultCtaText, item?.ctaText)
        assertEquals("21,8RB", item?.affiliate?.price)
        assertNull(item?.affiliate?.soldCount)
    }

    @Test
    fun clearedFormKeepsWeightAndType() {
        val draft = SourceDraft(url = "https://a.example", title = "A", weight = "4", contentType = AdContentType.IMAGE)

        assertEquals(SourceDraft(weight = "4", contentType = AdContentType.IMAGE), draft.cleared())
    }
}
