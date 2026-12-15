package me.relex.largeimage.coil

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.AttributeSet
import android.widget.ImageView
import coil3.request.ImageRequest
import coil3.request.target
import me.relex.largeimage.core.BaseLargeDraweeView
import me.relex.largeimage.core.CoreImageUtil
import me.relex.largeimage.core.loader.LargeImageFormat

class LargeDraweeView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : BaseLargeDraweeView<CoilPreviewView, CoilImageLoader>(context, attrs, defStyleAttr) {

    private var _previewDisposable: coil3.request.Disposable? = null

    override fun createPreviewView(): CoilPreviewView =
        CoilPreviewView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

    override fun setLowResImage(localUri: Uri) {
        enqueueRender(localUri)
    }

    override fun clearLowResImage() {
        _previewDisposable?.dispose()
        _previewDisposable = null
        previewView.setImageDrawable(null)
    }

    override fun playAnimatedImage(localUri: Uri, onReady: () -> Unit) {
        enqueueRender(localUri, onReady)
    }

    override fun createLargeImageLoader(): CoilImageLoader = CoilImageLoader()

    override fun isAnimatedImageSupported(format: LargeImageFormat): Boolean = if (Build.VERSION.SDK_INT >= 28) {
        _animatedImageDecoderAvailable
    } else {
        format == LargeImageFormat.GIF && _gifDecoderAvailable
    }

    private val _animatedImageDecoderAvailable: Boolean by lazy {
        runCatching { Class.forName("coil3.gif.AnimatedImageDecoder") }.isSuccess
    }

    private val _gifDecoderAvailable: Boolean by lazy {
        runCatching { Class.forName("coil3.gif.GifDecoder") }.isSuccess
    }

    fun setImageLoader(imageLoader: coil3.ImageLoader) {
        largeImageLoader.setImageLoader(imageLoader)
    }

    private fun enqueueRender(localUri: Uri, onReady: (() -> Unit)? = null) {
        val loader = largeImageLoader.resolveImageLoader(context)
        val request = ImageRequest.Builder(context).data(toCoilData(localUri))
            .target(previewView).apply {
                if (onReady != null) {
                    listener(onSuccess = { _, _ ->
                        onReady()
                    })
                }
            }.build()
        _previewDisposable?.dispose()
        _previewDisposable = loader.enqueue(request)
    }

    private fun toCoilData(uri: Uri): Any = when {
        CoreImageUtil.isLocalResourceUri(uri) -> CoreImageUtil.getResourceIdFromUri(uri)

        else -> uri
    }
}
