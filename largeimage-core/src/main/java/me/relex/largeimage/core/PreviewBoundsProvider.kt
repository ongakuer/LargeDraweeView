package me.relex.largeimage.core

import android.graphics.RectF
import android.view.View

interface PreviewBoundsProvider {
    fun imageBounds(out: RectF): Boolean
}
