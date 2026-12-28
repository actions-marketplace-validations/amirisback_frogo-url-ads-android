package com.frogobox.urlads.internal.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.scale
import com.frogobox.urlads.R
import com.frogobox.urlads.internal.ui.AffiliateUiPrimitives.dpToPx
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.UrlBannerSize
import kotlin.math.max
import kotlin.math.min

internal class RenderedBanner(
    val root: View,
    val titleView: TextView?,
    private val pictureView: ImageView?,
    private val pictureFallback: View?,
    private val mayCropPicture: Boolean,
    private val pictureBackdrop: ImageView? = null
) {
    fun showPicture(bitmap: Bitmap) {
        val target = pictureView ?: return
        val crop = mayCropPicture && bitmap.width >= bitmap.height * WIDE_PICTURE_RATIO
        target.scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        target.setImageBitmap(bitmap)
        pictureFallback?.visibility = View.GONE
        if (!crop) {
            // A tiny copy scaled up works as a blur, so the picture blends into the space around it.
            pictureBackdrop?.setImageBitmap(shrink(bitmap))
        }
    }

    /** Like [showPicture], but fades the picture in because the banner is already on screen. */
    fun revealPicture(bitmap: Bitmap) {
        showPicture(bitmap)
        listOfNotNull(pictureView, pictureBackdrop).forEach { view ->
            val targetAlpha = view.alpha
            view.alpha = 0f
            view.animate().alpha(targetAlpha).setDuration(BannerRenderer.FADE_MILLIS).start()
        }
    }

    /** Halves the size step by step, because one big step would skip pixels and leave visible spots. */
    private fun shrink(bitmap: Bitmap): Bitmap {
        var result = bitmap
        while (max(result.width, result.height) > BACKDROP_SIZE_PX) {
            result = result.scale(max(1, result.width / 2), max(1, result.height / 2))
        }
        return result
    }

    private companion object {
        const val WIDE_PICTURE_RATIO = 1.3f
        const val BACKDROP_SIZE_PX = 12
    }
}

/** Builds the native view tree of a banner. The host view owns clicks, so nothing here is clickable. */
internal object BannerRenderer {

    const val FADE_MILLIS = 240L
    private const val MEDIUM_FONT = "sans-serif-medium"

    /** Banner heights are fixed, so text follows the user's font size only up to this factor. */
    private const val MAX_FONT_SCALE = 1.15f
    private const val TWO_LINE_TITLE_MAX_FONT_SCALE = 1.1f

    /** How far a picture's proportions may differ from the banner's to still be shown as the whole ad. */
    private val FULL_PICTURE_RATIO_RANGE = 0.66f..1.5f

    fun render(context: Context, size: UrlBannerSize, content: BannerContent, bitmap: Bitmap?): RenderedBanner {
        if (bitmap != null && content.isImageCreative && fillsBanner(bitmap.width, bitmap.height, size)) {
            return renderFullPicture(context, bitmap)
        }
        val palette = AffiliateUiPrimitives.resolvePalette(context, content.platform)
        val banner = when (size) {
            UrlBannerSize.STANDARD -> renderStandard(context, content, palette)
            UrlBannerSize.LARGE -> renderLarge(context, content, palette)
            UrlBannerSize.MEDIUM_RECTANGLE -> renderMediumRectangle(context, content, palette)
        }
        banner.root.background = buildSurface(context, size, palette)
        bitmap?.let(banner::showPicture)
        return banner
    }

    fun cornerRadiusPx(context: Context, size: UrlBannerSize): Float = dpToPx(
        context,
        when (size) {
            UrlBannerSize.STANDARD -> 14f
            UrlBannerSize.LARGE -> 18f
            UrlBannerSize.MEDIUM_RECTANGLE -> 20f
        }
    ).toFloat()

    /** Platform gradient with a soft glow behind the picture and a hairline edge. */
    private fun buildSurface(context: Context, size: UrlBannerSize, palette: PlatformPalette): Drawable {
        val base = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ColorUtils.blendARGB(palette.heroStartColor, palette.heroEndColor, 0.35f),
                palette.heroEndColor
            )
        )
        val glow = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = dpToPx(context, size.widthDp * 0.6f).toFloat()
            setGradientCenter(0f, 0f)
            colors = intArrayOf(palette.badgeBgColor, ColorUtils.setAlphaComponent(palette.badgeBgColor, 0))
        }
        val edge = GradientDrawable().apply {
            cornerRadius = cornerRadiusPx(context, size)
            setStroke(dpToPx(context, 1f), ContextCompat.getColor(context, R.color.urlads_affiliate_chip_bg))
        }
        return LayerDrawable(arrayOf(base, glow, edge))
    }

    internal fun fillsBanner(pictureWidth: Int, pictureHeight: Int, size: UrlBannerSize): Boolean {
        if (pictureWidth <= 0 || pictureHeight <= 0) return false
        val pictureRatio = pictureWidth.toFloat() / pictureHeight
        val bannerRatio = size.widthDp.toFloat() / size.heightDp
        return pictureRatio / bannerRatio in FULL_PICTURE_RATIO_RANGE
    }

    fun ctaLabel(context: Context, content: BannerContent): String? {
        val destination = content.destinationUrl ?: return null
        return content.ctaText ?: if (content.platform == AffiliatePlatform.OTHER) {
            context.getString(R.string.urlads_banner_default_cta)
        } else {
            AffiliateUiPrimitives.defaultCtaText(context, content.platform, destination, destination)
        }
    }

    private fun renderFullPicture(context: Context, bitmap: Bitmap): RenderedBanner {
        val root = FrameLayout(context).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.urlads_backdrop_canvas))
        }
        root.addView(
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(bitmap)
            },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        )
        root.addView(
            buildAdBadge(context, R.color.urlads_pill_surface),
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                topMargin = dpToPx(context, 6f)
                marginStart = dpToPx(context, 8f)
            }
        )
        return RenderedBanner(root, titleView = null, pictureView = null, pictureFallback = null, mayCropPicture = false)
    }

    private fun renderStandard(context: Context, content: BannerContent, palette: PlatformPalette): RenderedBanner {
        val picture = buildPicture(context, content, palette, fallbackTextDp = 16f, cornerRadiusDp = 10f)
        val title = buildText(context, content.title ?: content.sourceLabel, 13f, medium = true)
        val details = listOfNotNull(content.price, content.sourceLabel.takeIf { content.title != null })
        val root = buildRow(context, horizontalPaddingDp = 7f)
        root.addView(picture.frame, LinearLayout.LayoutParams(dpToPx(context, 36f), dpToPx(context, 36f)))
        root.addView(
            buildColumn(context).apply {
                addView(title)
                addView(buildBadgeRow(context, details), spacedParams(context, topDp = 3f))
            },
            weightedWidthParams(context, startDp = 8f)
        )
        buildCta(context, content, palette, maxWidthDp = 142f)?.let { cta ->
            root.addView(
                cta,
                LinearLayout.LayoutParams(WRAP_CONTENT, dpToPx(context, 30f)).apply {
                    marginStart = dpToPx(context, 8f)
                }
            )
        }
        return RenderedBanner(
            root, title, picture.image, picture.fallback, !content.isImageCreative, picture.backdrop
        )
    }

    private fun renderLarge(context: Context, content: BannerContent, palette: PlatformPalette): RenderedBanner {
        val picture = buildPicture(context, content, palette, fallbackTextDp = 28f, cornerRadiusDp = 13f)
        val root = buildRow(context, horizontalPaddingDp = 10f)
        root.addView(picture.frame, LinearLayout.LayoutParams(dpToPx(context, 80f), dpToPx(context, 80f)))
        val column = buildColumn(context)
        val title = addDetails(column, content, palette)
        root.addView(column, weightedWidthParams(context, startDp = 10f))
        return RenderedBanner(
            root, title, picture.image, picture.fallback, !content.isImageCreative, picture.backdrop
        )
    }

    private fun renderMediumRectangle(
        context: Context,
        content: BannerContent,
        palette: PlatformPalette
    ): RenderedBanner {
        val picture = buildPicture(context, content, palette, fallbackTextDp = 40f, cornerRadiusDp = 14f, withBackdrop = true)
        val root = buildColumn(context)
        root.addView(
            picture.frame,
            LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
                val inset = dpToPx(context, 8f)
                setMargins(inset, inset, inset, 0)
            }
        )
        val column = buildColumn(context).apply {
            val side = dpToPx(context, 12f)
            setPadding(side, dpToPx(context, 9f), side, dpToPx(context, 11f))
        }
        val title = addDetails(column, content, palette)
        root.addView(column, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return RenderedBanner(
            root, title, picture.image, picture.fallback, !content.isImageCreative, picture.backdrop
        )
    }

    /** Fills [column] with source, title, price and call to action, and returns the title view. */
    private fun addDetails(column: LinearLayout, content: BannerContent, palette: PlatformPalette): TextView {
        val context = column.context
        val sold = content.soldCount?.let { context.getString(R.string.urlads_affiliate_sold_format, it) }
        column.addView(
            buildBadgeRow(context, listOfNotNull(content.sourceLabel.takeIf { content.title != null }, sold))
        )
        val title = buildText(context, content.title ?: content.sourceLabel, 14f, medium = true).apply {
            maxLines = if (resources.configuration.fontScale > TWO_LINE_TITLE_MAX_FONT_SCALE) 1 else 2
        }
        column.addView(title, spacedParams(context, topDp = 3f))

        val cta = buildCta(context, content, palette, maxWidthDp = 150f)
        if (content.price != null || cta != null) {
            val action = buildRow(context, horizontalPaddingDp = 0f)
            // The price is measured first, so a long button label is shortened before the price is.
            action.addView(buildText(context, content.price.orEmpty(), 15f, medium = true))
            cta?.let {
                val remainingSpace = FrameLayout(context)
                remainingSpace.addView(
                    it,
                    FrameLayout.LayoutParams(WRAP_CONTENT, dpToPx(context, 28f), Gravity.END)
                )
                action.addView(remainingSpace, weightedWidthParams(context, startDp = 6f))
            }
            column.addView(action, spacedParams(context, topDp = 5f))
        }
        return title
    }

    private class Picture(val frame: View, val image: ImageView, val fallback: View, val backdrop: ImageView?)

    private fun buildPicture(
        context: Context,
        content: BannerContent,
        palette: PlatformPalette,
        fallbackTextDp: Float,
        cornerRadiusDp: Float,
        withBackdrop: Boolean = false
    ): Picture {
        val image = ImageView(context)
        val backdrop = if (withBackdrop) {
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = 0.55f
            }
        } else {
            null
        }
        val fallback = TextView(context).apply {
            text = content.sourceLabel.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty()
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.urlads_on_dark_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, fallbackTextDp)
            typeface = Typeface.create(MEDIUM_FONT, Typeface.NORMAL)
            alpha = 0.85f
        }
        val frame = FrameLayout(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ContextCompat.getColor(context, R.color.urlads_affiliate_chip_bg),
                    palette.badgeBgColor
                )
            )
            outlineProvider = AffiliateUiPrimitives.roundedOutlineProvider(dpToPx(context, cornerRadiusDp).toFloat())
            clipToOutline = true
            addView(fallback, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            backdrop?.let { addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
            addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        return Picture(frame, image, fallback, backdrop)
    }

    private fun buildCta(
        context: Context,
        content: BannerContent,
        palette: PlatformPalette,
        maxWidthDp: Float
    ): TextView? {
        val label = ctaLabel(context, content) ?: return null
        return buildText(context, label, 12f, medium = true, color = palette.ctaTextColor).apply {
            gravity = Gravity.CENTER
            maxWidth = dpToPx(context, maxWidthDp)
            setPadding(dpToPx(context, 10f), 0, dpToPx(context, 10f), 0)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                // Half way to the lighter end colour, so the small label stays readable
                intArrayOf(
                    palette.accentColor,
                    ColorUtils.blendARGB(palette.accentColor, palette.accentEndColor, 0.5f)
                )
            ).apply {
                cornerRadius = dpToPx(context, 999f).toFloat()
            }
        }
    }

    private fun buildBadgeRow(context: Context, details: List<String>): LinearLayout =
        buildRow(context, horizontalPaddingDp = 0f).apply {
            addView(buildAdBadge(context, backgroundColor = null))
            addView(
                buildText(
                    context,
                    details.joinToString(" • "),
                    11f,
                    medium = false,
                    color = ContextCompat.getColor(context, R.color.urlads_on_dark_secondary)
                ),
                weightedWidthParams(context, startDp = 5f)
            )
        }

    private fun buildAdBadge(context: Context, backgroundColor: Int?): TextView =
        buildText(context, context.getString(R.string.urlads_badge_label), 9.5f, medium = true).apply {
            setPadding(dpToPx(context, 5f), dpToPx(context, 1.5f), dpToPx(context, 5f), dpToPx(context, 1.5f))
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(context, 5f).toFloat()
                setColor(ContextCompat.getColor(context, backgroundColor ?: R.color.urlads_affiliate_chip_bg))
            }
        }

    private fun buildText(
        context: Context,
        value: String,
        sizeSp: Float,
        medium: Boolean,
        color: Int = ContextCompat.getColor(context, R.color.urlads_on_dark_primary)
    ): TextView = TextView(context).apply {
        text = value
        setTextColor(color)
        val metrics = resources.displayMetrics
        setTextSize(
            TypedValue.COMPLEX_UNIT_PX,
            min(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics),
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, sizeSp * MAX_FONT_SCALE, metrics)
            )
        )
        typeface = Typeface.create(if (medium) MEDIUM_FONT else "sans-serif", Typeface.NORMAL)
        includeFontPadding = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun buildRow(context: Context, horizontalPaddingDp: Float) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val side = dpToPx(context, horizontalPaddingDp)
        setPadding(side, 0, side, 0)
    }

    private fun buildColumn(context: Context) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun weightedWidthParams(context: Context, startDp: Float) =
        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dpToPx(context, startDp) }

    private fun spacedParams(context: Context, topDp: Float) =
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dpToPx(context, topDp) }
}
