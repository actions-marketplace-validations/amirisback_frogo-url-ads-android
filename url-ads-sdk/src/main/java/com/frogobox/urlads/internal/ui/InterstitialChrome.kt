package com.frogobox.urlads.internal.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.frogobox.urlads.R

/** Builds the views around the ad: badge, progress bar, button dock, loading and error screens. */
internal class InterstitialChrome(private val context: Context) {

    /** Darkens the top edge so the badge and close button stay readable on any page. */
    fun buildTopScrim(): View = View(context).apply {
        layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(72f), Gravity.TOP)
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                color(R.color.urlads_scrim_top_start),
                color(R.color.urlads_scrim_top_mid),
                color(R.color.urlads_scrim_transparent)
            )
        )
        isClickable = false
        isFocusable = false
    }

    fun buildProgressBar(): ProgressBar =
        ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(2.5f), Gravity.TOP)
            max = 100
            progress = INITIAL_PROGRESS
            progressTintList = ColorStateList.valueOf(color(R.color.urlads_on_dark_primary))
            progressBackgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        }

    /** The "Ad" badge, followed by the ad title or host when there is one. */
    fun buildBadgeGroup(metaLabel: String?): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.START or Gravity.CENTER_VERTICAL
        )
        addView(
            buildBadgePill(context.getString(R.string.urlads_badge_label), 11f, R.color.urlads_on_dark_primary).apply {
                contentDescription = context.getString(R.string.urlads_cd_ad_badge)
                typeface = BOLD
                letterSpacing = 0.04f
                gravity = Gravity.CENTER
            }
        )
        if (!metaLabel.isNullOrBlank()) {
            addView(
                buildBadgePill(metaLabel, 12f, R.color.urlads_on_dark_secondary).apply {
                    keepOnOneLine()
                    maxWidth = dp(176f)
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = wrapParams(marginStart = dp(6f))
                }
            )
        }
    }

    fun buildCtaDock(title: String?, host: String, ctaText: String, onCtaClicked: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(14f), dp(10f), dp(12f), dp(10f))
            background = roundedSurface(16f, R.color.urlads_cta_dock_surface, R.color.urlads_cta_dock_border)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            )
            addView(buildDockTexts(title, host))
            addView(
                buildButton(ctaText, minWidthDp = 88f, horizontalPaddingDp = 18f, onClick = onCtaClicked).apply {
                    keepOnOneLine()
                    background = RippleDrawable(
                        ColorStateList.valueOf(color(R.color.urlads_cta_button_bg_pressed)),
                        background,
                        null
                    )
                }
            )
        }

    fun buildLoadingOverlay(): LinearLayout = buildOverlay().apply {
        addView(
            ProgressBar(context).apply {
                isIndeterminate = true
                indeterminateTintList = ColorStateList.valueOf(color(R.color.urlads_on_dark_primary))
            }
        )
        addView(
            buildText(context.getString(R.string.urlads_loading_message), 14f, R.color.urlads_on_dark_secondary).apply {
                layoutParams = wrapParams(topMargin = dp(12f))
            }
        )
    }

    fun buildErrorOverlay(onClose: () -> Unit): LinearLayout = buildOverlay().apply {
        setPadding(dp(24f), dp(24f), dp(24f), dp(24f))
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24f), dp(24f), dp(24f), dp(24f))
            background = roundedSurface(16f, R.color.urlads_error_surface, R.color.urlads_pill_border)
            layoutParams = fullWidthParams().apply {
                marginStart = dp(24f)
                marginEnd = dp(24f)
            }
        }
        card.addView(
            buildText(context.getString(R.string.urlads_error_title), 16f, R.color.urlads_on_dark_primary).apply {
                typeface = BOLD
                gravity = Gravity.CENTER
            }
        )
        card.addView(
            buildText(context.getString(R.string.urlads_error_subtitle), 13f, R.color.urlads_on_dark_secondary).apply {
                gravity = Gravity.CENTER
                layoutParams = wrapParams(topMargin = dp(8f))
            }
        )
        card.addView(
            buildButton(
                label = context.getString(R.string.urlads_action_close),
                minWidthDp = 120f,
                horizontalPaddingDp = 24f,
                onClick = onClose
            ).apply {
                layoutParams = wrapParams(topMargin = dp(20f))
            }
        )
        addView(card)
    }

    private fun buildDockTexts(title: String?, host: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(12f)
        }
        if (title != null) {
            addView(
                buildText(title, 14f, R.color.urlads_on_dark_primary).apply {
                    typeface = BOLD
                    keepOnOneLine()
                }
            )
        }
        if (host.isNotEmpty()) {
            addView(buildText(host, 12f, R.color.urlads_on_dark_secondary).apply { keepOnOneLine() })
        }
    }

    private fun buildOverlay(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(color(R.color.urlads_backdrop_canvas))
        layoutParams = fillFrameParams()
    }

    private fun buildButton(
        label: String,
        minWidthDp: Float,
        horizontalPaddingDp: Float,
        onClick: () -> Unit
    ): TextView = buildText(label, 14f, R.color.urlads_cta_button_text).apply {
        typeface = BOLD
        gravity = Gravity.CENTER
        minHeight = dp(48f)
        minWidth = dp(minWidthDp)
        setPadding(dp(horizontalPaddingDp), dp(10f), dp(horizontalPaddingDp), dp(10f))
        filterTouchesWhenObscured = true
        isClickable = true
        isFocusable = true
        background = roundedSurface(999f, R.color.urlads_cta_button_bg)
        setOnClickListener { onClick() }
    }

    private fun buildBadgePill(label: String, textSizeSp: Float, @ColorRes textColor: Int): TextView =
        buildText(label, textSizeSp, textColor).apply {
            minHeight = dp(24f)
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = roundedSurface(6f, R.color.urlads_pill_surface, R.color.urlads_pill_border)
        }

    private fun buildText(label: String, textSizeSp: Float, @ColorRes textColor: Int): TextView =
        TextView(context).apply {
            text = label
            setTextColor(color(textColor))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        }

    private fun TextView.keepOnOneLine() {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun roundedSurface(radiusDp: Float, @ColorRes fill: Int, @ColorRes border: Int? = null) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color(fill))
            if (border != null) setStroke(dp(1f), color(border))
        }

    private fun color(@ColorRes id: Int): Int = ContextCompat.getColor(context, id)

    private fun dp(value: Float): Int = AffiliateUiPrimitives.dpToPx(context, value)

    companion object {
        /** Shown before the page reports any progress. */
        const val INITIAL_PROGRESS = 15

        private val BOLD: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
}
