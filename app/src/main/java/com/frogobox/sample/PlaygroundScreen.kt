package com.frogobox.sample

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.frogobox.sample.ui.theme.KickStartTheme
import com.frogobox.urlads.api.UrlAdsSdk
import com.frogobox.urlads.api.UrlInterstitialAd
import com.frogobox.urlads.api.UrlInterstitialLoadCallback
import com.frogobox.urlads.api.UrlInterstitialShowCallback
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.RotationStrategy
import com.frogobox.urlads.model.UrlAdError
import com.frogobox.urlads.model.UrlAdErrorCode
import com.frogobox.urlads.model.UrlAdItem
import com.frogobox.urlads.model.UrlAdsConfig
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_LOG_ENTRIES = 100

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UrlAdsPlaygroundScreen() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val appVersion = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    val sourceItems = remember {
        mutableStateListOf<UrlAdItem>().apply { addAll(presetWebValid()) }
    }
    val logs = remember { mutableStateListOf<EventLogEntry>() }
    var nextLogId by remember { mutableLongStateOf(1L) }

    var status by remember { mutableStateOf(PlaygroundStatus.IDLE) }
    var autoShowPending by remember { mutableStateOf(false) }
    var isReady by remember { mutableStateOf(false) }
    var loadedItem by remember { mutableStateOf<UrlAdItem?>(null) }
    var loadStartedAtMs by remember { mutableLongStateOf(0L) }
    var activeSanitizedCount by remember { mutableIntStateOf(0) }
    var impressionsCount by remember { mutableIntStateOf(0) }
    var remainingCooldownSec by remember { mutableIntStateOf(0) }

    // Config state
    var rotationStrategy by remember { mutableStateOf(RotationStrategy.SEQUENTIAL) }
    var clickBehavior by remember { mutableStateOf(ClickBehavior.EXTERNAL_BROWSER) }
    val closeDelayState = remember { SliderState(value = 3f, steps = 4, trackRange = 0f..5f) }
    var cooldownInput by remember { mutableStateOf("0") }
    var maxImpressionsInput by remember { mutableStateOf("5") }
    var unlimitedImpressions by remember { mutableStateOf(false) }
    var allowedDomainsInput by remember { mutableStateOf("") }
    var allowHttp by remember { mutableStateOf(false) }
    var appliedMaxImpressions by remember { mutableStateOf<Int?>(5) }

    fun appendLog(tag: String, message: String, severity: LogSeverity) {
        val entry = EventLogEntry(
            id = nextLogId++,
            timestamp = timeFormatter.format(Date()),
            tag = tag,
            message = message,
            severity = severity
        )
        logs.add(0, entry)
        if (logs.size > MAX_LOG_ENTRIES) {
            logs.removeAt(logs.lastIndex)
        }
    }

    val interstitialAd = remember { UrlInterstitialAd(context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose {
            interstitialAd.destroy()
        }
    }

    fun applyConfiguration(reason: String) {
        val parsedDomains = allowedDomainsInput
            .split(",", ";", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val cooldownSeconds = cooldownInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val maxCap = if (unlimitedImpressions) null else maxImpressionsInput.toIntOrNull()?.takeIf { it > 0 }
        appliedMaxImpressions = maxCap
        val delaySeconds = closeDelayState.value.roundToInt().coerceIn(
            UrlAdsConfig.MIN_CLOSE_DELAY_SECONDS,
            UrlAdsConfig.MAX_CLOSE_DELAY_SECONDS
        )

        UrlAdsSdk.initialize(context.applicationContext) {
            adSources = sourceItems.toList()
            this.rotationStrategy = rotationStrategy
            this.defaultCloseDelaySeconds = delaySeconds
            this.cooldownSeconds = cooldownSeconds
            this.maxImpressionsPerSession = maxCap
            this.allowHttp = allowHttp
            this.clickBehavior = clickBehavior
            this.allowedDomains = parsedDomains
            this.enableDebugLogging = true
        }

        activeSanitizedCount = UrlAdsSdk.getActiveSourceCount()
        impressionsCount = UrlAdsSdk.getSessionImpressionCount()
        val remMs = UrlAdsSdk.getRemainingCooldownMillis()
        remainingCooldownSec = cooldownSecondsLeft(remMs)
        isReady = interstitialAd.isReady
        status = resolvePostConfigStatus(
            currentStatus = status,
            isAdReady = isReady,
            remainingCooldownMillis = remMs
        )

        appendLog(
            tag = "CONFIG",
            message = "$reason | valid=$activeSanitizedCount/${sourceItems.size}, " +
                "rot=$rotationStrategy, delay=${delaySeconds}s, cap=${maxCap ?: "INF"}, " +
                "cd=${cooldownSeconds}s, http=$allowHttp, allow=${parsedDomains.ifEmpty { setOf("*") }}",
            severity = LogSeverity.INFO
        )
    }

    LaunchedEffect(Unit) {
        applyConfiguration("Initial SDK setup")
    }

    // Periodic live cooldown & impression ticker
    LaunchedEffect(Unit) {
        while (true) {
            delay(500L)
            if (UrlAdsSdk.isInitialized()) {
                impressionsCount = UrlAdsSdk.getSessionImpressionCount()
                val remMs = UrlAdsSdk.getRemainingCooldownMillis()
                remainingCooldownSec = cooldownSecondsLeft(remMs)
                status = resolveTickerStatus(
                    currentStatus = status,
                    isAdReady = isReady,
                    remainingCooldownMillis = remMs,
                    impressionsInSession = impressionsCount,
                    maxImpressionsPerSession = appliedMaxImpressions
                )
            }
        }
    }

    fun reportHostUnavailable() {
        isReady = interstitialAd.isReady
        status = PlaygroundStatus.ERROR
        appendLog("SHOW_ERR", "Host Activity unavailable or finishing", LogSeverity.ERROR)
    }

    fun triggerShow() {
        val hostActivity = activity
        if (hostActivity == null || !hostActivity.isUsableForAdDisplay()) {
            reportHostUnavailable()
            return
        }
        isReady = false
        interstitialAd.show(hostActivity, object : UrlInterstitialShowCallback {
            override fun onAdShowed(adItem: UrlAdItem) {
                impressionsCount = UrlAdsSdk.getSessionImpressionCount()
                appendLog("SHOWED", "id=${adItem.id}", LogSeverity.SUCCESS)
            }

            override fun onAdClicked(adItem: UrlAdItem, targetUrl: String) {
                appendLog("CLICKED", "id=${adItem.id} -> $targetUrl", LogSeverity.INFO)
            }

            override fun onAdDismissed(adItem: UrlAdItem) {
                isReady = interstitialAd.isReady
                loadedItem = null
                val remMs = UrlAdsSdk.getRemainingCooldownMillis()
                remainingCooldownSec = cooldownSecondsLeft(remMs)
                status = resolvePostDismissStatus(remMs)
                appendLog("DISMISSED", "id=${adItem.id}", LogSeverity.INFO)
            }

            override fun onAdError(adItem: UrlAdItem?, error: UrlAdError) {
                isReady = interstitialAd.isReady
                if (!isReady) {
                    loadedItem = null
                }
                status = resolvePostFailureStatus(error.code)
                appendLog(
                    tag = "SHOW_ERR",
                    message = "id=${adItem?.id ?: "-"} ${error.code}: ${error.message}",
                    severity = LogSeverity.ERROR
                )
            }
        })
    }

    fun triggerLoad(autoShowOnLoaded: Boolean = false) {
        if (status == PlaygroundStatus.LOADING) return
        autoShowPending = autoShowOnLoaded
        status = PlaygroundStatus.LOADING
        isReady = false
        loadedItem = null
        loadStartedAtMs = SystemClock.elapsedRealtime()
        appendLog(
            tag = "LOAD_REQ",
            message = "mode=${if (autoShowOnLoaded) "one-tap" else "manual"}, " +
                "strategy=$rotationStrategy, activePool=$activeSanitizedCount",
            severity = LogSeverity.INFO
        )

        interstitialAd.load(object : UrlInterstitialLoadCallback {
            override fun onAdLoaded(adItem: UrlAdItem) {
                val elapsed = SystemClock.elapsedRealtime() - loadStartedAtMs
                autoShowPending = false
                isReady = interstitialAd.isReady
                loadedItem = adItem
                status = PlaygroundStatus.READY
                appendLog(
                    tag = "LOADED",
                    message = "id=${adItem.id} (${elapsed}ms) -> ${adItem.url}",
                    severity = LogSeverity.SUCCESS
                )
                if (autoShowOnLoaded) {
                    triggerShow()
                }
            }

            override fun onAdFailedToLoad(error: UrlAdError) {
                autoShowPending = false
                isReady = false
                loadedItem = null
                status = resolvePostFailureStatus(error.code)
                appendLog(
                    tag = "LOAD_FAIL",
                    message = "${error.code}: ${error.message}",
                    severity = if (error.code == UrlAdErrorCode.FREQUENCY_CAPPED) {
                        LogSeverity.WARN
                    } else {
                        LogSeverity.ERROR
                    }
                )
            }
        })
    }

    fun triggerRequestAndShow() {
        when (
            decideOneTapAction(
                status = status,
                isAdReady = interstitialAd.isReady,
                isHostActivityUsable = activity.isUsableForAdDisplay()
            )
        ) {
            OneTapDecision.BLOCKED_LOADING -> return
            OneTapDecision.HOST_UNAVAILABLE -> {
                autoShowPending = false
                reportHostUnavailable()
            }
            OneTapDecision.SHOW_READY -> {
                appendLog(
                    tag = "ONE_TAP",
                    message = "Ad already ready (id=${loadedItem?.id ?: "-"}) -> showing immediately",
                    severity = LogSeverity.INFO
                )
                triggerShow()
            }
            OneTapDecision.LOAD_AND_SHOW -> {
                autoShowPending = true
                appendLog(
                    tag = "ONE_TAP",
                    message = "Requesting ad -> auto-show on load (strategy=$rotationStrategy)",
                    severity = LogSeverity.INFO
                )
                triggerLoad(autoShowOnLoaded = true)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "URL Ads Playground",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val capLabel = if (unlimitedImpressions) "INF" else (maxImpressionsInput.ifBlank { "-" })
                        Text(
                            text = "v$appVersion • Pool $activeSanitizedCount/${sourceItems.size} • Imp $impressionsCount/$capLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    StatusBadgePill(
                        status = status,
                        remainingCooldownSec = remainingCooldownSec
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            val isWideLayout = maxWidth >= 840.dp

            val controlsContent: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InterstitialActionDeckPanel(
                        status = status,
                        autoShowPending = autoShowPending,
                        isReady = isReady,
                        loadedItem = loadedItem,
                        rotationStrategy = rotationStrategy,
                        clickBehavior = clickBehavior,
                        onRequestAndShow = { triggerRequestAndShow() },
                        onLoadAd = { triggerLoad(autoShowOnLoaded = false) },
                        onShowAd = { triggerShow() },
                        onResetCap = {
                            UrlAdsSdk.resetSessionFrequencyCap()
                            impressionsCount = 0
                            remainingCooldownSec = 0
                            if (status == PlaygroundStatus.CAPPED) {
                                status = PlaygroundStatus.IDLE
                            }
                            appendLog("CAP_RESET", "Session impressions & cooldown cleared", LogSeverity.INFO)
                        }
                    )

                    BannerPanel(onEvent = ::appendLog)

                    UrlSourcePoolPanel(
                        sourceItems = sourceItems,
                        onSelectPreset = { items, allowedDomains, reason ->
                            sourceItems.clear()
                            sourceItems.addAll(items)
                            allowedDomainsInput = allowedDomains
                            applyConfiguration(reason)
                        },
                        onAddItem = { item ->
                            sourceItems.add(item)
                            applyConfiguration("Added URL item")
                        },
                        onRemoveItemAt = { idx ->
                            if (idx in sourceItems.indices) {
                                sourceItems.removeAt(idx)
                                applyConfiguration("Removed URL item")
                            }
                        }
                    )

                    DeliverySecurityConfigPanel(
                        rotationStrategy = rotationStrategy,
                        onRotationStrategyChange = { rotationStrategy = it },
                        clickBehavior = clickBehavior,
                        onClickBehaviorChange = { clickBehavior = it },
                        closeDelayState = closeDelayState,
                        cooldownInput = cooldownInput,
                        onCooldownInputChange = { cooldownInput = it },
                        maxImpressionsInput = maxImpressionsInput,
                        onMaxImpressionsInputChange = { maxImpressionsInput = it },
                        unlimitedImpressions = unlimitedImpressions,
                        onUnlimitedImpressionsChange = { unlimitedImpressions = it },
                        allowedDomainsInput = allowedDomainsInput,
                        onAllowedDomainsInputChange = { allowedDomainsInput = it },
                        allowHttp = allowHttp,
                        onAllowHttpChange = { allowHttp = it },
                        onApplyConfig = { applyConfiguration("Applied updated config") }
                    )

                    if (!isWideLayout) {
                        LiveEventConsolePanel(
                            logs = logs,
                            onClear = { logs.clear() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                        )
                    }
                }
            }

            if (isWideLayout) {
                Row(modifier = Modifier.fillMaxSize()) {
                    controlsContent(
                        Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                    )
                    LiveEventConsolePanel(
                        logs = logs,
                        onClear = { logs.clear() },
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                            .padding(top = 16.dp, end = 16.dp, bottom = 16.dp)
                    )
                }
            } else {
                controlsContent(Modifier.fillMaxSize())
            }
        }
    }
}

private fun Activity?.isUsableForAdDisplay(): Boolean =
    this != null && !isFinishing && !isDestroyed

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(name = "Light Mode", showBackground = true)
@Composable
private fun UrlAdsPlaygroundLightPreview() {
    KickStartTheme(darkTheme = false) {
        UrlAdsPlaygroundScreen()
    }
}

@Preview(name = "Dark Mode", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun UrlAdsPlaygroundDarkPreview() {
    KickStartTheme(darkTheme = true) {
        UrlAdsPlaygroundScreen()
    }
}
