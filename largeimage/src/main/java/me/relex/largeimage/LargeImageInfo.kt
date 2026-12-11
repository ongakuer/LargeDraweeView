package me.relex.largeimage

import android.graphics.Outline
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Parcelable
import android.view.View
import androidx.core.net.toUri
import com.facebook.drawee.view.GenericDraweeView
import kotlinx.parcelize.Parcelize

@Parcelize
data class LargeImageInfo(
    var imageUri: Uri = Uri.EMPTY,
    var lowImageUri: Uri = Uri.EMPTY,
    var sharedTransitionRect: Rect = Rect(),
    var imageSize: Rect = Rect(),
    var cornerRadius: Float = -1f
) : Parcelable {

    class Builder {
        private val info = LargeImageInfo()

        fun imageUri(imageUri: Uri): Builder {
            info.imageUri = imageUri
            return this
        }

        fun imageUrl(imageUrl: String?): Builder {
            info.imageUri = imageUrl?.toUri() ?: Uri.EMPTY
            return this
        }

        fun lowImageUri(lowImageUri: Uri): Builder {
            info.lowImageUri = lowImageUri
            return this
        }

        fun lowImageUrl(lowImageUrl: String?): Builder {
            info.lowImageUri = lowImageUrl?.toUri() ?: Uri.EMPTY
            return this
        }

        fun sharedTransitionRect(rect: Rect): Builder {
            info.sharedTransitionRect = rect
            return this
        }

        fun imageSize(width: Int, height: Int): Builder {
            info.imageSize = Rect(0, 0, width, height)
            return this
        }

        fun cornerRadius(radiusPx: Float): Builder {
            info.cornerRadius = radiusPx
            return this
        }

        fun sharedTransitionView(view: View): Builder {
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            info.sharedTransitionRect = Rect(
                location[0], location[1], location[0] + view.width, location[1] + view.height
            )
            if (info.cornerRadius < 0f) {
                info.cornerRadius = detectViewCornerRadius(view)
            }
            return this
        }

        fun build(): LargeImageInfo = info
    }

    companion object {

        private fun detectViewCornerRadius(view: View): Float {
            if (view is GenericDraweeView) {
                val params = view.hierarchy?.roundingParams
                if (params != null) {
                    if (params.roundAsCircle) {
                        return minOf(view.width, view.height) / 2f
                    }
                    val radii = params.cornersRadii
                    if (radii != null && radii.any { it > 0f }) {
                        return radii.max()
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val outline = Outline()
                view.outlineProvider.getOutline(view, outline)
                return outline.radius.coerceAtLeast(0f)
            }
            return 0f
        }
    }
}
