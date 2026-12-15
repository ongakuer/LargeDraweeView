package me.relex.largeimage.fresco

import android.content.Context
import android.graphics.drawable.Animatable
import android.net.Uri
import android.util.AttributeSet
import androidx.core.view.isVisible
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.drawee.controller.BaseControllerListener
import com.facebook.drawee.drawable.ScalingUtils
import com.facebook.imagepipeline.image.ImageInfo
import com.facebook.imagepipeline.request.ImageRequest
import me.relex.largeimage.core.BaseLargeDraweeView
import me.relex.largeimage.core.loader.LargeImageFormat

class LargeDraweeView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : BaseLargeDraweeView<PreviewDraweeView, FrescoImageLoader>(context, attrs, defStyleAttr) {

    override fun createPreviewView(): PreviewDraweeView =
        PreviewDraweeView(context).apply {
            hierarchy.setActualImageScaleType(ScalingUtils.ScaleType.FIT_CENTER)
        }

    override fun setLowResImage(localUri: Uri) {
        previewView.setImageRequest(ImageRequest.fromUri(localUri))
    }

    override fun clearLowResImage() {
        previewView.setImageURI(Uri.EMPTY)
    }

    override fun playAnimatedImage(localUri: Uri, onReady: () -> Unit) {
        val controller = Fresco.newDraweeControllerBuilder().setUri(localUri)
            .setOldController(previewView.controller).setAutoPlayAnimations(true)
            .setControllerListener(object : BaseControllerListener<ImageInfo?>() {
                override fun onFinalImageSet(
                    id: String?, imageInfo: ImageInfo?, animatable: Animatable?
                ) {
                    super.onFinalImageSet(id, imageInfo, animatable)
                    onReady()
                    animatable?.start()
                }
            }).build()
        previewView.setController(controller)
    }

    override fun createLargeImageLoader(): FrescoImageLoader = FrescoImageLoader()

    override fun isAnimatedImageSupported(format: LargeImageFormat): Boolean = when (format) {
        LargeImageFormat.GIF -> _animatedGifAvailable
        LargeImageFormat.ANIMATED_WEBP -> _animatedWebpAvailable
        else -> false
    }

    private val _animatedGifAvailable: Boolean by lazy {
        runCatching { Class.forName("com.facebook.animated.gif.GifImageDecoder") }.isSuccess
    }

    private val _animatedWebpAvailable: Boolean by lazy {
        runCatching { Class.forName("com.facebook.animated.webp.WebPImageDecoder") }.isSuccess
    }

    fun load(imageRequest: ImageRequest, lowImageRequest: ImageRequest? = null) {
        resetCurrentTarget()
        if (lowImageRequest == null) {
            clearLowResImage()
            previewView.isVisible = false
        } else {
            previewView.setImageRequest(lowImageRequest)
            previewView.isVisible = true
            markPreviewAsTarget()
        }
        beginFetch()
        largeImageLoader.loadImage(context, imageRequest, InternalLoaderCallback())
    }
}
