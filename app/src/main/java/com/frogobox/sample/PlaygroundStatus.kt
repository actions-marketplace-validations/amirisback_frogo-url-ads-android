package com.frogobox.sample

import com.frogobox.urlads.model.UrlAdErrorCode
import kotlin.math.ceil

internal enum class PlaygroundStatus {
    IDLE,
    LOADING,
    READY,
    CAPPED,
    ERROR
}

internal enum class OneTapDecision {
    BLOCKED_LOADING,
    HOST_UNAVAILABLE,
    SHOW_READY,
    LOAD_AND_SHOW
}

internal fun decideOneTapAction(
    status: PlaygroundStatus,
    isAdReady: Boolean,
    isHostActivityUsable: Boolean
): OneTapDecision = when {
    status == PlaygroundStatus.LOADING -> OneTapDecision.BLOCKED_LOADING
    !isHostActivityUsable -> OneTapDecision.HOST_UNAVAILABLE
    isAdReady -> OneTapDecision.SHOW_READY
    else -> OneTapDecision.LOAD_AND_SHOW
}

internal fun resolvePostFailureStatus(errorCode: UrlAdErrorCode): PlaygroundStatus =
    if (errorCode == UrlAdErrorCode.FREQUENCY_CAPPED) {
        PlaygroundStatus.CAPPED
    } else {
        PlaygroundStatus.ERROR
    }

internal fun resolvePostDismissStatus(remainingCooldownMillis: Long): PlaygroundStatus =
    if (remainingCooldownMillis > 0L) {
        PlaygroundStatus.CAPPED
    } else {
        PlaygroundStatus.IDLE
    }

internal fun resolvePostConfigStatus(
    currentStatus: PlaygroundStatus,
    isAdReady: Boolean,
    remainingCooldownMillis: Long
): PlaygroundStatus = when {
    currentStatus == PlaygroundStatus.LOADING -> PlaygroundStatus.LOADING
    isAdReady -> PlaygroundStatus.READY
    remainingCooldownMillis > 0L -> PlaygroundStatus.CAPPED
    else -> PlaygroundStatus.IDLE
}

internal fun resolveTickerStatus(
    currentStatus: PlaygroundStatus,
    isAdReady: Boolean,
    remainingCooldownMillis: Long,
    impressionsInSession: Int,
    maxImpressionsPerSession: Int?
): PlaygroundStatus {
    val impressionCapped = maxImpressionsPerSession != null &&
        maxImpressionsPerSession > 0 &&
        impressionsInSession >= maxImpressionsPerSession
    return when {
        (remainingCooldownMillis > 0L || impressionCapped) && currentStatus == PlaygroundStatus.IDLE ->
            PlaygroundStatus.CAPPED
        remainingCooldownMillis == 0L && !impressionCapped && currentStatus == PlaygroundStatus.CAPPED && !isAdReady ->
            PlaygroundStatus.IDLE
        else -> currentStatus
    }
}

internal fun formatPreviewPrice(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.first().isDigit()) " Rp$trimmed" else " $trimmed"
}

/** Seconds shown to the user: a started second counts as a whole one. */
internal fun cooldownSecondsLeft(remainingCooldownMillis: Long): Int =
    if (remainingCooldownMillis > 0L) ceil(remainingCooldownMillis / 1000.0).toInt() else 0
