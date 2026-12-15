package me.relex.largeimage.fresco

import android.view.View
import com.facebook.drawee.view.GenericDraweeView
import me.relex.largeimage.core.model.CornerRadiusDetector

internal class FrescoCornerRadiusDetector : CornerRadiusDetector {

    override fun detect(view: View): Float? {
        if (view !is GenericDraweeView) {
            return null
        }
        val params = view.hierarchy?.roundingParams ?: return null
        if (params.roundAsCircle) {
            return minOf(view.width, view.height) / 2f
        }
        val radii = params.cornersRadii ?: return null
        return if (radii.any { it > 0f }) radii.max() else null
    }
}
