package me.relex.largeimage.core.transition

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
