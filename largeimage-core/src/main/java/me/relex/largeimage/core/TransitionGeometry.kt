package me.relex.largeimage.core

import android.graphics.RectF
import android.view.View

internal class ImageTransform(val scale: Float, val translateX: Float, val translateY: Float) {

    fun apply(rect: RectF, out: RectF = RectF()): RectF {
        out.set(
            rect.left * scale + translateX,
            rect.top * scale + translateY,
            rect.right * scale + translateX,
            rect.bottom * scale + translateY
        )
        return out
    }

    companion object {
        val IDENTITY = ImageTransform(1f, 0f, 0f)
    }
}

internal var View.imageTransform: ImageTransform
    get() {
        val scale = if (scaleX != 0f) scaleX else 1f
        return ImageTransform(
            scale,
            translationX + (1f - scale) * pivotX,
            translationY + (1f - scale) * pivotY
        )
    }
    set(value) {
        scaleX = value.scale
        scaleY = value.scale
        translationX = value.translateX - (1f - value.scale) * pivotX
        translationY = value.translateY - (1f - value.scale) * pivotY
    }

internal fun View.resetImageTransform() {
    imageTransform = ImageTransform.IDENTITY
}

internal object TransitionGeometry {

    fun mappingTransform(from: RectF, to: RectF): ImageTransform {
        if (from.width() <= 0f || from.height() <= 0f || to.width() <= 0f || to.height() <= 0f) {
            return ImageTransform.IDENTITY
        }
        val scale = maxOf(to.width() / from.width(), to.height() / from.height())
        return ImageTransform(
            scale,
            to.centerX() - scale * from.centerX(),
            to.centerY() - scale * from.centerY()
        )
    }

    fun coverBounds(bounds: RectF, aspectRatio: Float): RectF {
        val out = RectF(bounds)
        if (aspectRatio <= 0f || bounds.width() <= 0f || bounds.height() <= 0f) {
            return out
        }
        return if (aspectRatio * bounds.height() > bounds.width()) {
            val width = aspectRatio * bounds.height()
            out.inset((bounds.width() - width) / 2f, 0f)
            out
        } else {
            val height = bounds.width() / aspectRatio
            out.inset(0f, (bounds.height() - height) / 2f)
            out
        }
    }

    fun lerp(from: Float, to: Float, fraction: Float): Float = from + (to - from) * fraction

    fun lerp(from: RectF, to: RectF, fraction: Float, out: RectF): RectF {
        out.set(
            lerp(from.left, to.left, fraction),
            lerp(from.top, to.top, fraction),
            lerp(from.right, to.right, fraction),
            lerp(from.bottom, to.bottom, fraction)
        )
        return out
    }
}
