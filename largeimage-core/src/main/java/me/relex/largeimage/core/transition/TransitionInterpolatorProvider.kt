package me.relex.largeimage.core.transition

import android.view.animation.Interpolator

interface TransitionInterpolatorProvider {
    fun getEnterInterpolator(): Interpolator

    fun getExitInterpolator(): Interpolator
}
