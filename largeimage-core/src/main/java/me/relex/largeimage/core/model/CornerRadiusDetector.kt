package me.relex.largeimage.core.model

import android.view.View

interface CornerRadiusDetector {
    fun detect(view: View): Float?
}
