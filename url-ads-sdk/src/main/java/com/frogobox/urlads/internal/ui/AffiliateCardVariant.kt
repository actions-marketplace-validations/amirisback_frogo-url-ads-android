package com.frogobox.urlads.internal.ui

import java.util.Random

/**
 * 5 full-screen UI variations for Shopee / marketplace affiliate interstitial ads:
 * 3 curated editorial layouts + 2 interactive playable mini-games.
 */
internal enum class ShopeeCardVariant {
    FULLBLEED_SCRIM,
    FLOATING_GLASS_CARD,
    SPLIT_DOCK_COMPACT,
    PLAYABLE_SCRATCH_REVEAL,
    PLAYABLE_GIFT_PICKER
}

/**
 * 5 full-screen UI variations for Google Play Store interstitial ads:
 * 3 curated editorial layouts + 2 interactive playable mini-games.
 */
internal enum class PlayStoreCardVariant {
    AMBIENT_CENTER_ICON,
    PLAY_STORE_LISTING,
    EMERALD_ACCENT_CARD,
    PLAYABLE_TAP_RHYTHM,
    PLAYABLE_TRY_SLIDER
}

/**
 * 5 full-screen UI variations for YouTube (video & channel), TikTok account,
 * Instagram account, X account, and Lynk.id promo ads:
 * 3 editorial layouts + 2 interactive playable mini-games.
 */
internal enum class SocialCardVariant {
    SPOTLIGHT_CREATOR_HERO,
    FLOATING_CREATOR_CARD,
    CREATOR_SHOWCASE_SHEET,
    PLAYABLE_LIKE_BURST,
    PLAYABLE_QUIZ_POLL
}

/**
 * Thread-safe random variant picker that prevents showing the same UI variation twice in a row.
 */
internal object AffiliateVariantRandomizer {

    private val defaultRandom = Random()
    private val shopee = VariantPicker(ShopeeCardVariant.entries)
    private val playStore = VariantPicker(PlayStoreCardVariant.entries)
    private val social = VariantPicker(SocialCardVariant.entries)

    fun nextShopeeVariant(random: Random = defaultRandom): ShopeeCardVariant = shopee.next(random)

    fun nextPlayStoreVariant(random: Random = defaultRandom): PlayStoreCardVariant = playStore.next(random)

    fun nextSocialVariant(random: Random = defaultRandom): SocialCardVariant = social.next(random)

    internal fun resetForTesting() {
        listOf(shopee, playStore, social).forEach { it.reset() }
    }

    private class VariantPicker<T>(private val variants: List<T>) {
        private var lastIndex: Int = NONE

        @Synchronized
        fun next(random: Random): T {
            val index = if (lastIndex == NONE) {
                random.nextInt(variants.size)
            } else {
                (lastIndex + 1 + random.nextInt(variants.size - 1)) % variants.size
            }
            lastIndex = index
            return variants[index]
        }

        @Synchronized
        fun reset() {
            lastIndex = NONE
        }
    }

    private const val NONE = -1
}
