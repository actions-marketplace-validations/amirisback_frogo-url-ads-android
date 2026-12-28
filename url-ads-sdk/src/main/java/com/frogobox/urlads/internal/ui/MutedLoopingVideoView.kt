package com.frogobox.urlads.internal.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import com.frogobox.urlads.internal.security.UrlAdsLogger
import kotlin.math.min

/**
 * Plays a promo video muted and in a loop, fitted inside the view.
 *
 * It is a [TextureView] so the product photo behind it stays visible until the first frame is ready.
 * A hidden `VideoView` never gets a surface, so it never starts, and it also takes the audio focus.
 */
internal class MutedLoopingVideoView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var hostPaused = false

    init {
        surfaceTextureListener = this
        isOpaque = false
        visibility = GONE
        alpha = 0f
    }

    fun play(uri: Uri, onReady: () -> Unit) {
        release()
        visibility = VISIBLE
        alpha = 0f
        val created = MediaPlayer()
        player = created
        try {
            created.setDataSource(context, uri)
            created.setVolume(0f, 0f)
            created.isLooping = true
            created.setOnVideoSizeChangedListener { _, _, _ -> fitVideo() }
            created.setOnErrorListener { _, what, extra ->
                UrlAdsLogger.w("Promo video failed (what=$what, extra=$extra)")
                release()
                true
            }
            created.setOnPreparedListener {
                prepared = true
                fitVideo()
                if (!hostPaused) created.start()
                animate().alpha(1f).setDuration(FADE_IN_MILLIS).start()
                onReady()
            }
            surface?.let(created::setSurface)
            created.prepareAsync()
        } catch (e: Exception) {
            UrlAdsLogger.w("Promo video could not be opened", e)
            release()
        }
    }

    fun onHostPause() {
        hostPaused = true
        if (prepared) player?.pause()
    }

    fun onHostResume() {
        hostPaused = false
        if (prepared) player?.start()
    }

    /** Stops playback and hides the view. [play] can be called again afterwards. */
    fun release() {
        animate().cancel()
        prepared = false
        player?.release()
        player = null
        visibility = GONE
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        val created = Surface(texture)
        surface = created
        player?.setSurface(created)
        fitVideo()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = fitVideo()

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        player?.setSurface(null)
        surface?.release()
        surface = null
        return true
    }

    private fun fitVideo() {
        val videoWidth = player?.videoWidth ?: 0
        val videoHeight = player?.videoHeight ?: 0
        if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0) return
        val scale = min(width.toFloat() / videoWidth, height.toFloat() / videoHeight)
        val transform = Matrix().apply {
            setScale(videoWidth * scale / width, videoHeight * scale / height, width / 2f, height / 2f)
        }
        setTransform(transform)
    }

    private companion object {
        const val FADE_IN_MILLIS = 260L
    }
}
