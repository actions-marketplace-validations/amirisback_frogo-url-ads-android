package com.frogobox.sample

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frogobox.urlads.model.AdContentType
import com.frogobox.urlads.model.AffiliateMetadata
import com.frogobox.urlads.model.AffiliatePlatform
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.UrlAdItem

/** VIDEO is left out: the SDK keeps it for a later version. */
private val CONTENT_TYPE_LABELS = mapOf(
    AdContentType.AUTO to "AUTO",
    AdContentType.WEB_PAGE to "WEB",
    AdContentType.IMAGE to "IMG",
    AdContentType.AFFILIATE_CARD to "AFF"
)

/** What the "add URL" form holds. Everything except the URL is optional. */
internal data class SourceDraft(
    val url: String = "",
    val title: String = "",
    val ctaText: String = "",
    val clickUrl: String = "",
    val weight: String = "1",
    val contentType: AdContentType = AdContentType.AUTO,
    val price: String = "",
    val soldCount: String = "",
    val shopName: String = "",
    val imageUrl: String = "",
    val videoUrl: String = ""
) {

    /** An empty form that keeps the chosen weight and content type for the next URL. */
    fun cleared(): SourceDraft = SourceDraft(weight = weight, contentType = contentType)

    /** Null while there is no URL to add. */
    fun toAdItem(): UrlAdItem? {
        val sharedItem = UrlAdItem.fromSharedText(url)
        val adUrl = sharedItem?.url ?: url.orNullIfBlank() ?: return null
        val platform = AffiliatePlatform.detect(adUrl)
        val isAffiliate = contentType == AdContentType.AFFILIATE_CARD ||
            platform != AffiliatePlatform.OTHER ||
            listOf(price, soldCount, shopName).any(String::isNotBlank)
        return UrlAdItem(
            url = adUrl,
            title = title.orNullIfBlank() ?: sharedItem?.title,
            ctaText = ctaText.orNullIfBlank() ?: platform.defaultCtaText.takeIf { isAffiliate },
            clickUrl = clickUrl.orNullIfBlank() ?: adUrl.takeIf { isAffiliate },
            weight = weight.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            contentType = if (isAffiliate && contentType == AdContentType.AUTO) {
                AdContentType.AFFILIATE_CARD
            } else {
                contentType
            },
            clickBehavior = ClickBehavior.EXTERNAL_BROWSER.takeIf { isAffiliate },
            affiliate = if (isAffiliate) affiliateMetadata(platform) else null
        )
    }

    private fun affiliateMetadata(platform: AffiliatePlatform) = AffiliateMetadata(
        platform = platform,
        price = price.orNullIfBlank(),
        soldCount = soldCount.orNullIfBlank(),
        shopName = shopName.orNullIfBlank(),
        imageUrl = imageUrl.orNullIfBlank(),
        videoUrl = videoUrl.orNullIfBlank()
    )

    private fun String.orNullIfBlank(): String? = trim().ifEmpty { null }
}

@Composable
internal fun UrlSourcePoolPanel(
    sourceItems: List<UrlAdItem>,
    onSelectPreset: (items: List<UrlAdItem>, allowedDomains: String, reason: String) -> Unit,
    onAddItem: (UrlAdItem) -> Unit,
    onRemoveItemAt: (Int) -> Unit
) {
    val context = LocalContext.current
    var selectedPreset by remember { mutableStateOf(DEFAULT_PRESET) }

    ConsoleSectionPanel(title = "URL SOURCE POOL (${sourceItems.size})") {
        PresetChips(
            selected = selectedPreset,
            onSelect = { preset ->
                selectedPreset = preset
                val items = preset.items(context)
                onSelectPreset(items, preset.allowedDomains.joinToString(", "), preset.reason(items.size))
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        AddSourceForm(onAddItem = onAddItem)

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(6.dp))

        sourceItems.forEachIndexed { idx, item ->
            SourceRow(item = item, onRemove = { onRemoveItemAt(idx) })
        }
    }
}

@Composable
private fun PresetChips(
    selected: PlaygroundPreset,
    onSelect: (PlaygroundPreset) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PLAYGROUND_PRESETS.forEach { preset ->
            FilterChip(
                selected = selected == preset,
                onClick = { onSelect(preset) },
                label = { Text(preset.label) }
            )
        }
    }
}

@Composable
private fun AddSourceForm(onAddItem: (UrlAdItem) -> Unit) {
    var draft by remember { mutableStateOf(SourceDraft()) }
    var showMetadataForm by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlaygroundTextField(
            value = draft.url,
            onValueChange = { draft = draft.copy(url = it) },
            label = "Ad URL or shared text",
            modifier = Modifier.weight(1f)
        )
        FilledTonalButton(
            onClick = {
                draft.toAdItem()?.let { item ->
                    onAddItem(item)
                    draft = draft.cleared()
                }
            },
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text("+ Add")
        }
    }

    TextButton(
        onClick = { showMetadataForm = !showMetadataForm },
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
    ) {
        Text(if (showMetadataForm) "Hide optional metadata" else "Add optional metadata (title, CTA, weight, type)")
    }

    if (showMetadataForm) {
        SourceMetadataFields(draft = draft, onDraftChange = { draft = it })
    }
}

@Composable
private fun SourceMetadataFields(
    draft: SourceDraft,
    onDraftChange: (SourceDraft) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaygroundTextField(
            value = draft.title,
            onValueChange = { onDraftChange(draft.copy(title = it)) },
            label = "Title (optional)",
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaygroundTextField(
                value = draft.ctaText,
                onValueChange = { onDraftChange(draft.copy(ctaText = it)) },
                label = "CTA Text",
                modifier = Modifier.weight(1f)
            )
            PlaygroundNumberField(
                value = draft.weight,
                onValueChange = { onDraftChange(draft.copy(weight = it)) },
                label = "Weight",
                modifier = Modifier.width(92.dp)
            )
        }
        PlaygroundTextField(
            value = draft.clickUrl,
            onValueChange = { onDraftChange(draft.copy(clickUrl = it)) },
            label = "Click URL (optional)",
            modifier = Modifier.fillMaxWidth()
        )
        PlaygroundChoiceRow(
            options = CONTENT_TYPE_LABELS.keys.toList(),
            selected = draft.contentType,
            onSelect = { onDraftChange(draft.copy(contentType = it)) },
            label = CONTENT_TYPE_LABELS::getValue
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaygroundTextField(
                value = draft.price,
                onValueChange = { onDraftChange(draft.copy(price = it)) },
                label = "Price (21,8RB)",
                modifier = Modifier.weight(1f)
            )
            PlaygroundTextField(
                value = draft.soldCount,
                onValueChange = { onDraftChange(draft.copy(soldCount = it)) },
                label = "Sold (4RB+)",
                modifier = Modifier.weight(1f)
            )
        }
        PlaygroundTextField(
            value = draft.shopName,
            onValueChange = { onDraftChange(draft.copy(shopName = it)) },
            label = "Shop Name (optional)",
            modifier = Modifier.fillMaxWidth()
        )
        PlaygroundTextField(
            value = draft.imageUrl,
            onValueChange = { onDraftChange(draft.copy(imageUrl = it)) },
            label = "Product Image URL (optional)",
            modifier = Modifier.fillMaxWidth()
        )
        PlaygroundTextField(
            value = draft.videoUrl,
            onValueChange = { onDraftChange(draft.copy(videoUrl = it)) },
            label = "Video URL: .mp4 or tiktok.com/@user/video/… (optional)",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SourceRow(item: UrlAdItem, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.url,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val affiliateTag = item.affiliate?.let { meta ->
                val pricePart = meta.price?.let(::formatPreviewPrice).orEmpty()
                " • ${meta.platform.name}$pricePart"
            }.orEmpty()
            Text(
                text = "id=${item.id} • w:${item.weight} • ${item.contentType}$affiliateTag" +
                    (item.ctaText?.let { " • CTA:$it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onRemove) {
            Text("Remove", color = MaterialTheme.colorScheme.error)
        }
    }
}
