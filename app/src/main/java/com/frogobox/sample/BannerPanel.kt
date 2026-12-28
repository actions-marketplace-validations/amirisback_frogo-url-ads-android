package com.frogobox.sample

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.frogobox.urlads.api.UrlBannerAdView
import com.frogobox.urlads.api.UrlBannerListener
import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlBannerSize

@Composable
internal fun BannerPanel(onEvent: (tag: String, message: String, severity: LogSeverity) -> Unit) {
    val context = LocalContext.current
    val currentOnEvent by rememberUpdatedState(onEvent)
    var bannerSize by remember { mutableStateOf(UrlBannerSize.STANDARD) }
    val banner = remember(context) {
        UrlBannerAdView(context).apply {
            listener = object : UrlBannerListener {
                override fun onAdLoaded(adItem: UrlAdItem) =
                    currentOnEvent("BANNER", "loaded id=${adItem.id}", LogSeverity.SUCCESS)

                override fun onAdFailedToLoad(error: UrlAdError) =
                    currentOnEvent("BANNER", "${error.code}: ${error.message}", LogSeverity.ERROR)

                override fun onAdImpression(adItem: UrlAdItem) =
                    currentOnEvent("BANNER", "impression id=${adItem.id}", LogSeverity.SUCCESS)

                override fun onAdClicked(adItem: UrlAdItem, targetUrl: String) =
                    currentOnEvent("BANNER", "clicked id=${adItem.id} -> $targetUrl", LogSeverity.INFO)

                override fun onAdError(adItem: UrlAdItem, error: UrlAdError) =
                    currentOnEvent("BANNER", "id=${adItem.id} ${error.code}: ${error.message}", LogSeverity.ERROR)
            }
        }
    }
    DisposableEffect(banner) {
        onDispose { banner.destroy() }
    }

    ConsoleSectionPanel(title = "BANNER") {
        PlaygroundChoiceRow(
            options = UrlBannerSize.entries,
            selected = bannerSize,
            onSelect = { bannerSize = it },
            label = { "${it.widthDp}×${it.heightDp}" }
        )
        Spacer(modifier = Modifier.height(10.dp))
        FilledTonalButton(
            onClick = { banner.load() },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text("Load Banner")
        }
        Spacer(modifier = Modifier.height(16.dp))
        AndroidView(
            factory = { banner },
            update = { it.bannerSize = bannerSize },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
