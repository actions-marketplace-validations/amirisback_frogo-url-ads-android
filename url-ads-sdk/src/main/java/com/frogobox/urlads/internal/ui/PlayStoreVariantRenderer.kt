package com.frogobox.urlads.internal.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.frogobox.urlads.R

/**
 * Renders 5 curated full-screen UI variations for Google Play Store interstitial ads
 * (3 editorial + 2 playable):
 * 1. [PlayStoreCardVariant.AMBIENT_CENTER_ICON]
 * 2. [PlayStoreCardVariant.PLAY_STORE_LISTING]
 * 3. [PlayStoreCardVariant.EMERALD_ACCENT_CARD]
 * 4. [PlayStoreCardVariant.PLAYABLE_TAP_RHYTHM]
 * 5. [PlayStoreCardVariant.PLAYABLE_TRY_SLIDER]
 */
internal object PlayStoreVariantRenderer {

    fun render(
        context: Context,
        container: FrameLayout,
        variant: PlayStoreCardVariant,
        data: AffiliateBindData
    ): RenderedVariantHandles = PlayStoreAdScene(context, container, data).render(variant)
}

/** The views shared by all layouts of one ad, plus one function per layout. */
private class PlayStoreAdScene(
    private val context: Context,
    private val container: FrameLayout,
    private val data: AffiliateBindData
) {
    private val dp = { value: Float -> AffiliateUiPrimitives.dpToPx(context, value) }
    private val resolvedTitle = data.initialTitle ?: context.getString(R.string.urlads_affiliate_default_title)
    private val priceLabel = data.formattedPrice
    private val white = ContextCompat.getColor(context, R.color.urlads_on_dark_primary)
    private val sheetSurface = ContextCompat.getColor(context, R.color.urlads_affiliate_sheet_surface)
    private val cardBorder = ContextCompat.getColor(context, R.color.urlads_affiliate_card_border)
    private val chipBg = ContextCompat.getColor(context, R.color.urlads_affiliate_chip_bg)
    private val pillBorder = ContextCompat.getColor(context, R.color.urlads_pill_border)

    init {
        container.addView(
            AffiliateUiPrimitives.buildRadialHalo(
                context = context,
                diameterPx = dp(360f),
                color = data.palette.badgeBgColor
            )
        )
    }

    private val placeholder = AffiliateUiPrimitives.buildPlaceholder(context, data.platform, data.palette)

    fun render(variant: PlayStoreCardVariant): RenderedVariantHandles = when (variant) {
        PlayStoreCardVariant.AMBIENT_CENTER_ICON -> renderAmbientCenterIcon()
        PlayStoreCardVariant.PLAY_STORE_LISTING -> renderPlayStoreListing()
        PlayStoreCardVariant.EMERALD_ACCENT_CARD -> renderEmeraldAccentCard()
        PlayStoreCardVariant.PLAYABLE_TAP_RHYTHM -> renderPlayableTapRhythm()
        PlayStoreCardVariant.PLAYABLE_TRY_SLIDER -> renderPlayableTrySlider()
    }

    private fun renderAmbientCenterIcon(): RenderedVariantHandles {
        container.addView(placeholder)

        val iconShowcase = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            alpha = 0f
            scaleX = 0.92f
            scaleY = 0.92f
            layoutParams = fillFrameParams()
        }
        val (iconCard, iconImage) = AffiliateUiPrimitives.buildRoundedIconCard(context, dp(136f), 30f)
        iconShowcase.addView(iconCard)
        container.addView(iconShowcase)

        val scrim = AffiliateUiPrimitives.buildBottomScrim(context, dp(400f))
        container.addView(scrim)

        val overlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = bottomFrameParams()
        }

        overlay.addView(buildPlayBadgeRow(context, data, priceLabel, white, dp))

        val titleView = AffiliateUiPrimitives.buildTitleText(context, resolvedTitle, 22f, 2).apply {
            layoutParams = fullWidthParams(topMargin = dp(10f))
        }
        overlay.addView(titleView)

        val subtitleView = AffiliateUiPrimitives.buildSubtitleText(context, 13.5f, 2).apply {
            layoutParams = fullWidthParams(topMargin = dp(6f))
        }
        overlay.addView(subtitleView)

        overlay.addView(
            AffiliateUiPrimitives.buildPrimaryCta(context, data, cornerRadiusDp = 999f).apply {
                layoutParams = fullWidthParams(topMargin = dp(18f))
            }
        )
        container.addView(overlay)

        return RenderedVariantHandles(
            appIconImageView = iconImage,
            titleView = titleView,
            subtitleView = subtitleView,
            placeholderView = placeholder,
            iconRevealView = iconShowcase,
            applyInsets = { top, bottom, left, right, compact ->
                AffiliateUiPrimitives.resizeSquare(iconCard, dp(if (compact) 92f else 136f))
                val bottomPad = bottom + dp(if (compact) 140f else 210f)
                iconShowcase.setPadding(left, top + dp(if (compact) 36f else 56f), right, bottomPad)
                placeholder.setPadding(left + dp(24f), top + dp(if (compact) 36f else 56f), right + dp(24f), bottomPad)
                AffiliateUiPrimitives.setScrimHeight(scrim, bottom + dp(if (compact) 250f else 400f))
                overlay.setPadding(left + dp(20f), dp(24f), right + dp(20f), bottom + dp(if (compact) 16f else 24f))
            }
        )
    }

    private fun renderPlayStoreListing(): RenderedVariantHandles {
        container.addView(placeholder)

        val wrapper = FrameLayout(context).apply {
            layoutParams = bottomFrameParams()
        }

        val listingCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(20f), dp(20f), dp(20f))
            elevation = dp(14f).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(sheetSurface)
                setStroke(dp(1f), cardBorder)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val headRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val (iconCard, iconImage) = AffiliateUiPrimitives.buildRoundedIconCard(context, dp(76f), 18f)
        iconCard.visibility = View.GONE
        iconCard.alpha = 0f
        headRow.addView(iconCard)

        val metaCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14f)
            }
        }
        val titleView = AffiliateUiPrimitives.buildTitleText(context, resolvedTitle, 19f, 2, shadow = false)
        metaCol.addView(titleView)
        metaCol.addView(
            TextView(context).apply {
                text = data.platform.displayName
                setTextColor(data.palette.accentEndColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                layoutParams = wrapParams(topMargin = dp(3f))
            }
        )
        headRow.addView(metaCol)
        listingCard.addView(headRow)

        if (priceLabel != null) {
            listingCard.addView(
                AffiliateUiPrimitives.buildPill(
                    context = context,
                    label = priceLabel,
                    bgColor = chipBg,
                    textColor = data.palette.accentEndColor,
                    borderColor = pillBorder,
                    bold = true,
                    cornerRadiusDp = 10f
                ).apply {
                    layoutParams = wrapParams(topMargin = dp(14f))
                }
            )
        }

        val subtitleView = AffiliateUiPrimitives.buildSubtitleText(context, 13f, 2, shadow = false).apply {
            layoutParams = fullWidthParams(topMargin = dp(12f))
        }
        listingCard.addView(subtitleView)

        listingCard.addView(
            AffiliateUiPrimitives.buildPrimaryCta(context, data, cornerRadiusDp = 12f, minHeightDp = 50f).apply {
                layoutParams = fullWidthParams(topMargin = dp(16f))
            }
        )
        wrapper.addView(listingCard)
        container.addView(wrapper)

        return RenderedVariantHandles(
            appIconImageView = iconImage,
            titleView = titleView,
            subtitleView = subtitleView,
            placeholderView = placeholder,
            iconRevealView = iconCard,
            applyInsets = { top, bottom, left, right, compact ->
                AffiliateUiPrimitives.resizeSquare(iconCard, dp(if (compact) 58f else 76f))
                placeholder.setPadding(left + dp(24f), top + dp(48f), right + dp(24f), bottom + dp(240f))
                wrapper.setPadding(left + dp(16f), 0, right + dp(16f), bottom + dp(if (compact) 14f else 22f))
            }
        )
    }

    private fun renderEmeraldAccentCard(): RenderedVariantHandles {
        container.addView(placeholder)

        val wrapper = FrameLayout(context).apply {
            layoutParams = bottomFrameParams()
        }

        val card = AffiliateUiPrimitives.buildRoundedLinearCard(
            context = context,
            radiusDp = 24f,
            bgColor = sheetSurface,
            strokeColor = data.palette.accentColor,
            elevationDp = 16f
        ).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        card.addView(
            View(context).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(data.palette.accentColor, data.palette.accentEndColor)
                )
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4f))
            }
        )

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(16f), dp(18f), dp(18f))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val (iconCard, iconImage) = AffiliateUiPrimitives.buildRoundedIconCard(context, dp(80f), 20f)
        iconCard.visibility = View.GONE
        iconCard.alpha = 0f
        topRow.addView(iconCard)

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14f)
            }
        }
        val titleView = AffiliateUiPrimitives.buildTitleText(context, resolvedTitle, 19f, 2, shadow = false)
        col.addView(titleView)

        val pills = buildPlayBadgeRow(context, data, priceLabel, white, dp).apply {
            layoutParams = wrapParams(topMargin = dp(8f))
        }
        col.addView(pills)
        topRow.addView(col)
        body.addView(topRow)

        body.addView(
            View(context).apply {
                setBackgroundColor(cardBorder)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)).apply {
                    topMargin = dp(14f)
                }
            }
        )

        val subtitleView = AffiliateUiPrimitives.buildSubtitleText(context, 13f, 2, shadow = false).apply {
            layoutParams = fullWidthParams(topMargin = dp(12f))
        }
        body.addView(subtitleView)

        body.addView(
            AffiliateUiPrimitives.buildPrimaryCta(context, data, cornerRadiusDp = 999f, minHeightDp = 50f).apply {
                layoutParams = fullWidthParams(topMargin = dp(16f))
            }
        )
        card.addView(body)
        wrapper.addView(card)
        container.addView(wrapper)

        return RenderedVariantHandles(
            appIconImageView = iconImage,
            titleView = titleView,
            subtitleView = subtitleView,
            placeholderView = placeholder,
            iconRevealView = iconCard,
            applyInsets = { top, bottom, left, right, compact ->
                AffiliateUiPrimitives.resizeSquare(iconCard, dp(if (compact) 60f else 80f))
                placeholder.setPadding(left + dp(24f), top + dp(48f), right + dp(24f), bottom + dp(250f))
                wrapper.setPadding(left + dp(16f), 0, right + dp(16f), bottom + dp(if (compact) 14f else 22f))
            }
        )
    }

    private fun renderPlayableTapRhythm(): RenderedVariantHandles {
        container.addView(placeholder)

        val scrim = AffiliateUiPrimitives.buildBottomScrim(context, dp(420f))
        container.addView(scrim)

        val stage = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = fillFrameParams()
        }

        val scorePill = AffiliateUiPrimitives.buildPill(
            context = context,
            label = context.getString(R.string.urlads_playable_rhythm_prompt, 0, 5),
            bgColor = ContextCompat.getColor(context, R.color.urlads_affiliate_overlay_pill),
            textColor = white,
            borderColor = data.palette.accentEndColor,
            textSizeSp = 12.5f,
            bold = true
        ).apply {
            layoutParams = wrapParams()
        }
        stage.addView(scorePill)

        var ctaButton: TextView? = null
        val rhythmBoard = MiniRhythmTilesView(context).apply {
            configure(
                accentColor = data.palette.accentColor,
                accentEndColor = data.palette.accentEndColor,
                targetGoal = 5,
                onScoreChanged = { score, goal ->
                    scorePill.text = context.getString(R.string.urlads_playable_rhythm_prompt, score, goal)
                },
                onCompleted = {
                    scorePill.text = context.getString(R.string.urlads_playable_rhythm_win)
                    ctaButton?.let { AffiliateUiPrimitives.bounce(it, scale = 1.05f, stepMillis = 180L) }
                }
            )
            layoutParams = fullWidthParams(topMargin = dp(18f))
        }
        stage.addView(rhythmBoard)
        container.addView(stage)

        val overlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = bottomFrameParams()
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val (iconCard, iconImage) = AffiliateUiPrimitives.buildRoundedIconCard(context, dp(64f), 16f)
        iconCard.visibility = View.GONE
        iconCard.alpha = 0f
        headerRow.addView(iconCard)

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12f)
            }
        }
        val titleView = AffiliateUiPrimitives.buildTitleText(context, resolvedTitle, 19f, 2)
        titleCol.addView(titleView)

        val subtitleView = AffiliateUiPrimitives.buildSubtitleText(context, 12.5f, 1).apply {
            layoutParams = fullWidthParams(topMargin = dp(3f))
        }
        titleCol.addView(subtitleView)
        headerRow.addView(titleCol)
        overlay.addView(headerRow)

        val cta = AffiliateUiPrimitives.buildPrimaryCta(context, data, cornerRadiusDp = 999f).apply {
            layoutParams = fullWidthParams(topMargin = dp(16f))
        }
        ctaButton = cta
        overlay.addView(cta)
        container.addView(overlay)

        return RenderedVariantHandles(
            appIconImageView = iconImage,
            titleView = titleView,
            subtitleView = subtitleView,
            placeholderView = placeholder,
            iconRevealView = iconCard,
            onRelease = { rhythmBoard.release() },
            applyInsets = { top, bottom, left, right, compact ->
                AffiliateUiPrimitives.resizeSquare(iconCard, dp(if (compact) 48f else 64f))
                stage.setPadding(
                    left + dp(20f),
                    top + dp(if (compact) 48f else 72f),
                    right + dp(20f),
                    bottom + dp(if (compact) 140f else 220f)
                )
                placeholder.setPadding(left + dp(24f), top + dp(48f), right + dp(24f), bottom + dp(220f))
                AffiliateUiPrimitives.setScrimHeight(scrim, bottom + dp(if (compact) 250f else 420f))
                overlay.setPadding(left + dp(20f), dp(18f), right + dp(20f), bottom + dp(if (compact) 16f else 24f))
            }
        )
    }

    private fun renderPlayableTrySlider(): RenderedVariantHandles {
        container.addView(placeholder)

        val scrim = AffiliateUiPrimitives.buildBottomScrim(context, dp(420f))
        container.addView(scrim)

        val deckStage = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = fillFrameParams()
        }

        val hintPill = AffiliateUiPrimitives.buildPill(
            context = context,
            label = context.getString(R.string.urlads_playable_deck_hint, 1, 1),
            bgColor = ContextCompat.getColor(context, R.color.urlads_affiliate_overlay_pill),
            textColor = white,
            borderColor = data.palette.accentEndColor,
            textSizeSp = 12f,
            bold = true
        ).apply {
            layoutParams = wrapParams()
        }
        deckStage.addView(hintPill)

        val swipeDeck = InteractiveSwipeDeckView(context).apply {
            configure(
                accentColor = data.palette.accentEndColor,
                onIndexChanged = { current, total ->
                    hintPill.text = context.getString(R.string.urlads_playable_deck_hint, current, total)
                }
            )
            visibility = View.GONE
            alpha = 0f
            layoutParams = LinearLayout.LayoutParams(
                dp(240f),
                dp(340f)
            ).apply { topMargin = dp(14f) }
        }
        deckStage.addView(swipeDeck)
        container.addView(deckStage)

        val overlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = bottomFrameParams()
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val (iconCard, iconImage) = AffiliateUiPrimitives.buildRoundedIconCard(context, dp(64f), 16f)
        iconCard.visibility = View.GONE
        iconCard.alpha = 0f
        headerRow.addView(iconCard)

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12f)
            }
        }
        val titleView = AffiliateUiPrimitives.buildTitleText(context, resolvedTitle, 19f, 2)
        col.addView(titleView)

        val subtitleView = AffiliateUiPrimitives.buildSubtitleText(context, 12.5f, 1).apply {
            layoutParams = fullWidthParams(topMargin = dp(3f))
        }
        col.addView(subtitleView)
        headerRow.addView(col)
        overlay.addView(headerRow)

        overlay.addView(
            AffiliateUiPrimitives.buildPrimaryCta(context, data, cornerRadiusDp = 999f).apply {
                layoutParams = fullWidthParams(topMargin = dp(14f))
            }
        )
        container.addView(overlay)

        return RenderedVariantHandles(
            appIconImageView = iconImage,
            titleView = titleView,
            subtitleView = subtitleView,
            placeholderView = placeholder,
            iconRevealView = iconCard,
            onScreenshotsReady = { shots ->
                if (shots.isNotEmpty()) {
                    swipeDeck.setScreenshots(shots)
                    swipeDeck.visibility = View.VISIBLE
                    swipeDeck.animate().alpha(1f).setDuration(260L).start()
                }
            },
            onRelease = { swipeDeck.release() },
            applyInsets = { top, bottom, left, right, compact ->
                AffiliateUiPrimitives.resizeSquare(iconCard, dp(if (compact) 48f else 64f))
                swipeDeck.layoutParams = (swipeDeck.layoutParams as? LinearLayout.LayoutParams)?.apply {
                    width = dp(if (compact) 160f else 240f)
                    height = dp(if (compact) 180f else 340f)
                }
                deckStage.setPadding(
                    left + dp(20f),
                    top + dp(if (compact) 44f else 64f),
                    right + dp(20f),
                    bottom + dp(if (compact) 130f else 210f)
                )
                placeholder.setPadding(left + dp(24f), top + dp(48f), right + dp(24f), bottom + dp(210f))
                AffiliateUiPrimitives.setScrimHeight(scrim, bottom + dp(if (compact) 240f else 420f))
                overlay.setPadding(left + dp(20f), dp(16f), right + dp(20f), bottom + dp(if (compact) 16f else 24f))
            }
        )
    }

    private fun buildPlayBadgeRow(
        context: Context,
        data: AffiliateBindData,
        priceLabel: String?,
        white: Int,
        dp: (Float) -> Int
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            AffiliateUiPrimitives.buildDotBadge(
                context = context,
                label = data.platform.badgeLabel,
                dotColor = data.palette.accentEndColor,
                bgColor = data.palette.badgeBgColor,
                borderColor = data.palette.accentColor
            )
        )
        if (priceLabel != null) {
            addView(
                AffiliateUiPrimitives.buildPill(
                    context = context,
                    label = priceLabel,
                    bgColor = data.palette.accentColor,
                    textColor = white,
                    textSizeSp = 11f,
                    bold = true,
                    horizontalPaddingDp = 10f,
                    verticalPaddingDp = 4f
                ).apply {
                    layoutParams = wrapParams(marginStart = dp(8f))
                }
            )
        }
    }
}
