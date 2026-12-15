package me.relex.largeimage.core.transition

import android.graphics.RectF
import android.view.View

interface PreviewBoundsProvider {
    fun imageBounds(out: RectF): Boolean
}
