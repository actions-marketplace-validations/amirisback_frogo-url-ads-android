package com.frogobox.urlads.internal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.graphics.withClip

/** Clips drawing to rounded corners, or to an oval when [radiusPx] is null. */
private class CornerClip(private val radiusPx: Float?) {
    private val path = Path()

    fun draw(canvas: Canvas, width: Int, height: Int, block: Canvas.() -> Unit) {
        path.reset()
        if (radiusPx == null) {
            path.addOval(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        } else {
            path.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radiusPx, radiusPx, Path.Direction.CW)
        }
        canvas.withClip(path, block)
    }
}

/** [FrameLayout] that also cuts its children to rounded corners, or to an oval when [radiusPx] is null. */
internal class ClippedFrameLayout(context: Context, radiusPx: Float?) : FrameLayout(context) {
    private val clip = CornerClip(radiusPx)

    override fun dispatchDraw(canvas: Canvas) = clip.draw(canvas, width, height) { super.dispatchDraw(this) }
}

/** [LinearLayout] that also cuts its children to rounded corners. */
internal class ClippedLinearLayout(context: Context, radiusPx: Float) : LinearLayout(context) {
    private val clip = CornerClip(radiusPx)

    override fun dispatchDraw(canvas: Canvas) = clip.draw(canvas, width, height) { super.dispatchDraw(this) }
}
