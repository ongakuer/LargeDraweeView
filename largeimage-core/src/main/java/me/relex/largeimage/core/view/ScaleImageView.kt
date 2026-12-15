package me.relex.largeimage.core.view

import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView

internal class ScaleImageView(context: Context) : SubsamplingScaleImageView(context) {

    var onSizeChangedListener: ((scale: Float, center: PointF) -> Unit)? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (!isReady || oldw <= 0 || oldh <= 0) {
            super.onSizeChanged(w, h, oldw, oldh)
            return
        }
        val previousScale = scale
        val previousCenter = viewToSourceCoord(oldw / 2f, oldh / 2f, PointF())
        super.onSizeChanged(w, h, oldw, oldh)
        if (previousCenter != null) {
            setScaleAndCenter(previousScale, previousCenter)
            onSizeChangedListener?.invoke(previousScale, previousCenter)
        }
    }

    internal val imageWidth: Int
        get() = if (appliedOrientation == ORIENTATION_90 || appliedOrientation == ORIENTATION_270) {
            sHeight
        } else {
            sWidth
        }

    internal val imageHeight: Int
        get() = if (appliedOrientation == ORIENTATION_90 || appliedOrientation == ORIENTATION_270) {
            sWidth
        } else {
            sHeight
        }

    internal fun imageBounds(out: RectF): RectF {
        out.setEmpty()
        if (!isReady) {
            return out
        }
        val topLeft = sourceToViewCoord(0f, 0f, PointF()) ?: return out
        val bottomRight = sourceToViewCoord(
            imageWidth.toFloat(), imageHeight.toFloat(), PointF()
        ) ?: return out
        out.set(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
        return out
    }

    internal fun imageBoundsAt(scale: Float, center: PointF, out: RectF): RectF {
        val viewWidth = width
        val viewHeight = height
        out.setEmpty()
        if (viewWidth == 0 || viewHeight == 0 || imageWidth == 0 || imageHeight == 0) {
            return out
        }
        val fittedScale = scale.coerceIn(minScale, maxScale)
        val scaledWidth = fittedScale * imageWidth
        val scaledHeight = fittedScale * imageHeight
        var translateX = viewWidth / 2 - center.x * fittedScale
        var translateY = viewHeight / 2 - center.y * fittedScale
        translateX = minOf(
            maxOf(translateX, viewWidth - scaledWidth),
            maxOf(0f, (viewWidth - scaledWidth) * 0.5f)
        )
        translateY = minOf(
            maxOf(translateY, viewHeight - scaledHeight),
            maxOf(0f, (viewHeight - scaledHeight) * 0.5f)
        )
        out.set(translateX, translateY, translateX + scaledWidth, translateY + scaledHeight)
        return out
    }
}
