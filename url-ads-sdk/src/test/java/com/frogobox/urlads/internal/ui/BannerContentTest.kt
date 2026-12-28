package com.frogobox.urlads.internal.ui

import com.frogobox.urlads.internal.engine.PreparedAd
import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliateMetadata
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlBannerSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerContentTest {

    @Test
    fun affiliateItemKeepsProductDetails() {
        val content = contentOf(
            UrlAdItem(
                url = "https://www.tokopedia.com/toko/kaos",
                title = "Kaos",
                affiliate = AffiliateMetadata(
                    platform = AffiliatePlatform.TOKOPEDIA,
                    price = "49,9RB",
                    soldCount = "2RB+",
                    shopName = "Toko Saya",
                    imageUrl = "https://cdn.example.com/kaos.jpg"
                )
            ),
            AdContentType.AFFILIATE_CARD
        )

        assertEquals(AffiliatePlatform.TOKOPEDIA, content.platform)
        assertEquals("Rp49,9RB", content.price)
        assertEquals("2RB+", content.soldCount)
        assertEquals("Toko Saya", content.sourceLabel)
        assertEquals("https://cdn.example.com/kaos.jpg", content.imageUrl)
        assertEquals("https://www.tokopedia.com/toko/kaos", content.destinationUrl)
        assertFalse(content.isImageCreative)
    }

    @Test
    fun webPageShowsItsHostAsSource() {
        val content = contentOf(UrlAdItem.fromUrl("https://www.example.com/promo"), AdContentType.WEB_PAGE)

        assertNull(content.title)
        assertEquals("example.com", content.sourceLabel)
        assertEquals("https://www.example.com/promo", content.destinationUrl)
    }

    @Test
    fun profileWithoutTitleUsesItsHandle() {
        val content = contentOf(UrlAdItem.fromUrl("https://www.tiktok.com/@tokosaya"), AdContentType.AFFILIATE_CARD)

        assertEquals("@tokosaya", content.title)
        assertEquals("TikTok", content.sourceLabel)
    }

    @Test
    fun pictureOpensItsClickUrlAndNeverItself() {
        val picture = "https://cdn.example.com/banner.png"
        val linked = contentOf(
            UrlAdItem(url = picture, clickUrl = "https://shop.example.com/sale"),
            AdContentType.IMAGE
        )
        val unlinked = contentOf(UrlAdItem.fromUrl(picture), AdContentType.IMAGE)

        assertTrue(linked.isImageCreative)
        assertEquals(picture, linked.imageUrl)
        assertEquals("https://shop.example.com/sale", linked.destinationUrl)
        assertNull(unlinked.destinationUrl)
    }

    @Test
    fun onlyPicturesWithSimilarProportionsFillTheBanner() {
        assertTrue(BannerRenderer.fillsBanner(640, 100, UrlBannerSize.STANDARD))
        assertTrue(BannerRenderer.fillsBanner(728, 90, UrlBannerSize.STANDARD))
        assertFalse(BannerRenderer.fillsBanner(1080, 1080, UrlBannerSize.STANDARD))
        assertTrue(BannerRenderer.fillsBanner(600, 500, UrlBannerSize.MEDIUM_RECTANGLE))
        assertFalse(BannerRenderer.fillsBanner(640, 100, UrlBannerSize.MEDIUM_RECTANGLE))
        assertFalse(BannerRenderer.fillsBanner(0, 0, UrlBannerSize.STANDARD))
    }

    private fun contentOf(item: UrlAdItem, type: AdContentType): BannerContent =
        BannerContent.from(PreparedAd(adItem = item, resolvedUrl = item.url, resolvedContentType = type))
}
