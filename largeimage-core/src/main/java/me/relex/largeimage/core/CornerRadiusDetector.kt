package me.relex.largeimage.core

import android.view.View

interface CornerRadiusDetector {
    fun detect(view: View): Float?
}
