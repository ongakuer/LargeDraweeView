package me.relex.largeimage

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.Animatable
import android.net.Uri
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.withStyledAttributes
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.facebook.common.util.UriUtil
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.drawee.controller.BaseControllerListener
import com.facebook.drawee.drawable.ScalingUtils
import com.facebook.imageformat.DefaultImageFormats
import com.facebook.imageformat.ImageFormat
import com.facebook.imagepipeline.image.ImageInfo
import com.facebook.imagepipeline.request.ImageRequest
import com.facebook.imagepipeline.request.ImageRequestBuilder
import kotlin.math.max
import kotlin.math.min

class LargeDraweeView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    private lateinit var _draweeView: PreviewDraweeView
    private lateinit var _scaleImageView: ScaleImageView
    private val _transition: ImageTransition
    private val _transitionClipBounds = RectF()
    private val _transitionClipPath = Path()
    private var _loadingView: View? = null
    private var _loadingViewProvider: LoadingViewProvider? = null
    private var _currentTargetView: View? = null

    private var _imageLoader = FrescoImageLoader()
    private var _imageRequestListener: ImageRequestListener? = null
    private var _scaleValueHook: ScaleValueHook? = null
    private var _scaleImageOnStateChangedListener: SubsamplingScaleImageView.OnStateChangedListener? = null
    private var _transitionInterpolatorProvider: TransitionInterpolatorProvider? = null

    private var _fitCenterScale = 0f
    private var _fitCenterPoint: PointF? = null

    private var _longScale = 0f
    private var _longMaxScale = 0f
    private var _longCenterPoint: PointF? = null
    private var _isLongImageAnimationPending = false

    private var _longImageAnimation = false
    private var _longImageRatio = LONG_IMAGE_RATIO
    private var _longImageMinWidth = LONG_IMAGE_MIN_WIDTH
    private val _pullDownGestureHelper: PullDownGestureHelper

    private var _exitAnimationDuration = DEFAULT_ANIMATION_DURATION_MS
    private var _enterAnimationDuration = DEFAULT_ANIMATION_DURATION_MS
    private var _enableInternalLoading = false

    init {
        _pullDownGestureHelper = PullDownGestureHelper(context, DraweeGestureListener())
        configAttribute(context, attrs, defStyleAttr)
        initViews(context)
        _transition = ImageTransition(this, _scaleImageView, _draweeView, _loadingView)
        _pullDownGestureHelper.isExitTransitionRunning = { _transition.isRunning }
    }

    private fun configAttribute(context: Context, attrs: AttributeSet?, defStyleAttr: Int) {
        var showLoading = true
        var enablePullDownGesture = false
        var loadingViewProviderName = DefaultLoadingViewProvider::class.java.getName()

        context.withStyledAttributes(attrs, R.styleable.LargeDraweeView, defStyleAttr, 0) {
            showLoading = getBoolean(R.styleable.LargeDraweeView_show_loading, true)
            loadingViewProviderName = getString(R.styleable.LargeDraweeView_loading_view_provider)
                ?: DefaultLoadingViewProvider::class.java.getName()
            enablePullDownGesture = getBoolean(
                R.styleable.LargeDraweeView_enable_pull_down_gesture, false
            )
            _exitAnimationDuration = getInt(
                R.styleable.LargeDraweeView_exit_duration, DEFAULT_ANIMATION_DURATION_MS
            )
            _enterAnimationDuration = getInt(
                R.styleable.LargeDraweeView_enter_duration, DEFAULT_ANIMATION_DURATION_MS
            )
            _longImageAnimation = getBoolean(
                R.styleable.LargeDraweeView_long_image_animation, false
            )
            _longImageRatio = getFloat(
                R.styleable.LargeDraweeView_long_image_ratio, LONG_IMAGE_RATIO
            )
            _longImageMinWidth = getInt(
                R.styleable.LargeDraweeView_long_image_min_width, LONG_IMAGE_MIN_WIDTH
            )
        }

        _loadingViewProvider = parseProvider(context, loadingViewProviderName)
        setInternalLoadingEnable(showLoading)
        setPullDownGestureEnable(enablePullDownGesture)
        setPullDownExitDuration(_exitAnimationDuration)
    }

    private fun initViews(context: Context) {
        // Bottom Layer , SubsamplingScaleImageView
        _scaleImageView = ScaleImageView(context).apply {
            setMinimumTileDpi(160)
            setMinimumScaleType(SubsamplingScaleImageView.SCALE_TYPE_CUSTOM)
            setDoubleTapZoomDuration(200)
            setOnClickListener { this@LargeDraweeView.performClick() }
            setOnLongClickListener {
                this@LargeDraweeView.performLongClick()
                return@setOnLongClickListener true
            }
            onSizeChangedListener = this@LargeDraweeView::onScaleImageSizeChanged
        }
        addView(_scaleImageView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        // Middle Layer , Fresco DraweeView
        _draweeView = PreviewDraweeView(context).apply {
            hierarchy.setActualImageScaleType(ScalingUtils.ScaleType.FIT_CENTER)
            setOnClickListener { this@LargeDraweeView.performClick() }
            setOnLongClickListener {
                this@LargeDraweeView.performLongClick()
                return@setOnLongClickListener true
            }
        }
        addView(_draweeView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        // Top Layer , Loading
        val loadingViewProvider = _loadingViewProvider
        if (_enableInternalLoading && loadingViewProvider != null) {
            val loadingView = loadingViewProvider.createLoadingView(context, this).apply {
                isVisible = false
            }
            addView(loadingView)
            _loadingView = loadingView
        }
    }

    fun setInternalLoadingEnable(enable: Boolean) {
        _enableInternalLoading = enable
        if (!enable) {
            _loadingView?.isVisible = false
        }
    }

    fun setPullDownGestureEnable(enable: Boolean) {
        _pullDownGestureHelper.enablePullDown = enable
    }

    fun setPullDownListener(listener: PullDownListener) {
        _pullDownGestureHelper.pullDownListener = listener
    }

    fun setPullDownExitDuration(duration: Int) {
        _pullDownGestureHelper.resetDuration = duration
    }

    fun setImageRequestListener(imageRequestListener: ImageRequestListener?) {
        _imageRequestListener = imageRequestListener
    }

    fun setScaleValueHook(scaleValueHook: ScaleValueHook?) {
        _scaleValueHook = scaleValueHook
    }

    fun setScaleImageOnStateChangedListener(scaleImageOnStateChangedListener: SubsamplingScaleImageView.OnStateChangedListener?) {
        _scaleImageOnStateChangedListener = scaleImageOnStateChangedListener
    }

    fun setTransitionInterpolatorProvider(provider: TransitionInterpolatorProvider?) {
        _transitionInterpolatorProvider = provider
    }

    fun startEnterTransition(info: LargeImageInfo) {
        val rect = info.sharedTransitionRect
        if (rect.isEmpty) {
            return
        }
        val aspectRatio = imageAspectRatioOf(info)
        doOnLayout {
            _transition.startEnter(
                RectF(rect),
                aspectRatio,
                info.cornerRadius,
                _enterAnimationDuration,
                _transitionInterpolatorProvider?.getEnterInterpolator()
            ) { onEnterTransitionEnd() }
        }
    }

    fun startExitTransition(info: LargeImageInfo, onExitComplete: (() -> Unit)? = null) {
        _transition.startExit(
            if (info.sharedTransitionRect.isEmpty) null else RectF(info.sharedTransitionRect),
            imageAspectRatioOf(info),
            info.cornerRadius,
            _exitAnimationDuration,
            _transitionInterpolatorProvider?.getExitInterpolator(),
            onExitComplete
        )
    }

    fun cancelTransition() {
        _transition.cancel()
    }

    val isTransitionRunning: Boolean
        get() = _transition.isRunning

    private fun imageAspectRatioOf(info: LargeImageInfo): Float {
        val size = info.imageSize
        if (!size.isEmpty && size.width() > 0 && size.height() > 0) {
            return size.width().toFloat() / size.height().toFloat()
        }
        return 0f
    }

    private fun onEnterTransitionEnd() {
        if (_isLongImageAnimationPending) {
            _isLongImageAnimationPending = false
            animateLongImageScale()
        }
    }

    private fun animateLongImageScale() {
        if (_longScale == 0f || _longMaxScale == 0f || _longCenterPoint == null) {
            return
        }

        val animationBuilder = _scaleImageView.animateScaleAndCenter(
            _longScale, _longCenterPoint
        )
        if (animationBuilder != null && _longImageAnimation) {
            animationBuilder.withInterruptible(false).withDuration(_enterAnimationDuration.toLong())
                .withOnAnimationEventListener(object :
                    SubsamplingScaleImageView.DefaultOnAnimationEventListener() {
                    override fun onComplete() {
                        applyLongImageScaleRange()
                    }
                }).start()
        } else {
            applyLongImageScaleRange()
            _scaleImageView.setScaleAndCenter(_longScale, _longCenterPoint)
        }
    }

    fun load(info: LargeImageInfo) {
        val lowImageRequest = if (info.lowImageUri !== Uri.EMPTY) ImageRequest.fromUri(info.lowImageUri) else null
        load(ImageRequestBuilder.newBuilderWithSource(info.imageUri).build(), lowImageRequest)
    }

    fun load(imageRequest: ImageRequest, lowImageRequest: ImageRequest? = null) {
        setCurrentTargetView(null)
        fetchLowImageRequest(lowImageRequest)
        fetchImageRequest(imageRequest)
    }

    fun reset() {
        if (_scaleImageView.isVisible) {
            resetScaleImageScaleAndCenter()
        }
    }

    private fun fetchLowImageRequest(imageRequest: ImageRequest?) {
        if (imageRequest == null) {
            _draweeView.setImageURI(Uri.EMPTY)
            _draweeView.isVisible = false
        } else {
            _draweeView.setImageRequest(imageRequest)
            _draweeView.isVisible = true
            setCurrentTargetView(_draweeView)
        }
    }

    private fun fetchImageRequest(imageRequest: ImageRequest) {
        _imageLoader.cancel()

        val loadingView = _loadingView
        val loadingViewProvider = _loadingViewProvider

        if (_enableInternalLoading && loadingView != null && loadingViewProvider != null) {
            loadingView.isVisible = true
            loadingViewProvider.progress(0)
        }
        _scaleImageView.isVisible = false
        _scaleImageView.setOnImageEventListener(null)
        _isLongImageAnimationPending = false
        _imageLoader.loadImage(context, imageRequest, InternalLoaderCallback())
    }

    private inner class InternalLoaderCallback : LoaderCallback {
        override fun onLoaderStart() {
            _imageRequestListener?.onRequestStart()
        }

        override fun onLoaderProgress(progress: Int) {
            _imageRequestListener?.onRequestProgress(progress)
            if (_enableInternalLoading) {
                _loadingViewProvider?.progress(progress)
            }
        }

        override fun onLoaderSuccess(uri: Uri, imageFormat: ImageFormat) {
            loadImageUri(uri, imageFormat)
            _imageRequestListener?.onRequestSuccess(uri, imageFormat)
        }

        override fun onLoaderFailure(error: Throwable?) {
            error?.printStackTrace()
            _imageRequestListener?.onRequestFailure(error)
        }

        override fun onLoaderFinish() {
        }

        private fun loadImageUri(uri: Uri, imageFormat: ImageFormat) {
            if (imageFormat === DefaultImageFormats.GIF || imageFormat === DefaultImageFormats.WEBP_ANIMATED) {
                val controller = Fresco.newDraweeControllerBuilder().setUri(uri)
                    .setOldController(_draweeView.controller).setAutoPlayAnimations(true)
                    .setControllerListener(object : BaseControllerListener<ImageInfo?>() {
                        override fun onFinalImageSet(
                            id: String?, imageInfo: ImageInfo?, animatable: Animatable?
                        ) {
                            super.onFinalImageSet(id, imageInfo, animatable)
                            _loadingView?.isVisible = false
                            _imageRequestListener?.onImageLoaded()
                            animatable?.start()
                        }
                    }).build()
                _draweeView.isVisible = true
                _draweeView.setController(controller)
                _scaleImageView.isVisible = false
                setCurrentTargetView(_draweeView)
            } else {
                _scaleImageView.isVisible = true
                _scaleImageView.setOrientation(SubsamplingScaleImageView.ORIENTATION_USE_EXIF)
                _scaleImageView.setOnImageEventListener(InternalScaleEventListener())
                _scaleImageView.setOnStateChangedListener(_scaleImageOnStateChangedListener)

                var imageSource = if (UriUtil.isLocalResourceUri(uri)) {
                    ImageSource.resource(InternalUtil.getResourceIdFromUri(uri))
                } else if (UriUtil.isLocalAssetUri(uri)) {
                    ImageSource.asset(InternalUtil.getAssetNameFromUri(uri))
                } else {
                    ImageSource.uri(uri)
                }
                _scaleImageView.setImage(imageSource)
            }
        }
    }

    private fun configureScale(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int) {
        val scaleValueHook = _scaleValueHook

        if (scaleValueHook != null) {
            scaleValueHook.initializeValue(imageWidth, imageHeight, viewWidth, viewHeight)
            _fitCenterScale = scaleValueHook.getMinScale()
            _fitCenterPoint = scaleValueHook.getCenter()
            _longScale = 0f
            _longMaxScale = 0f
            _longCenterPoint = null
            _scaleImageView.minScale = scaleValueHook.getMinScale()
            _scaleImageView.maxScale = scaleValueHook.getMaxScale()
            _scaleImageView.setDoubleTapZoomScale(scaleValueHook.getDoubleTapScale())
            return
        }

        val widthScale = viewWidth.toFloat() / imageWidth
        val heightScale = viewHeight.toFloat() / imageHeight

        // Fit_center
        val minScale = min(widthScale, heightScale)
        val maxScale = max(minScale * 4f, 2f)
        val doubleTapScale = minScale * 2f
        _fitCenterScale = minScale
        _fitCenterPoint = PointF(imageWidth / 2f, imageHeight / 2f)

        _scaleImageView.minScale = minScale
        _scaleImageView.maxScale = maxScale
        _scaleImageView.setDoubleTapZoomScale(doubleTapScale)

        if (imageHeight.toFloat() / imageWidth > _longImageRatio && imageWidth > _longImageMinWidth) {
            val longScale = if (imageWidth <= imageHeight) {
                viewWidth.toFloat() / imageWidth
            } else {
                viewHeight.toFloat() / imageHeight
            }
            _longScale = longScale
            _longMaxScale = max(longScale * 4, 2f)
            _longCenterPoint = PointF(imageWidth / 2f, 0f)
            _scaleImageView.maxScale = _longMaxScale
            _scaleImageView.setDoubleTapZoomScale(longScale * 2f)
        } else {
            _longScale = 0f
            _longMaxScale = 0f
            _longCenterPoint = null
        }
    }

    private fun applyLongImageScaleRange() {
        _scaleImageView.minScale = _longScale
        _scaleImageView.maxScale = _longMaxScale
        _scaleImageView.setDoubleTapZoomScale(_longScale * 2f)
    }

    private fun onScaleImageSizeChanged(previousScale: Float, previousCenter: PointF?) {
        if (!_scaleImageView.isReady) {
            return
        }
        val viewWidth = _scaleImageView.width
        val viewHeight = _scaleImageView.height
        val imageWidth = _scaleImageView.imageWidth
        val imageHeight = _scaleImageView.imageHeight
        if (imageWidth == 0 || imageHeight == 0 || viewWidth == 0 || viewHeight == 0) {
            return
        }

        val previousBaseScale = if (_longScale > 0f) _longScale else _fitCenterScale
        configureScale(imageWidth, imageHeight, viewWidth, viewHeight)
        if (_longScale > 0f) {
            applyLongImageScaleRange()
        }

        if (_scaleValueHook != null) {
            _scaleImageView.setScaleAndCenter(_fitCenterScale, _fitCenterPoint)
        } else if (previousCenter != null && previousBaseScale > 0f) {
            val newBaseScale = if (_longScale > 0f) _longScale else _fitCenterScale
            _scaleImageView.setScaleAndCenter(
                newBaseScale * (previousScale / previousBaseScale), previousCenter
            )
        }
    }

    private fun resetScaleImageScaleAndCenter() {
        _scaleImageView.minScale = _fitCenterScale
        val animationBuilder = _scaleImageView.animateScaleAndCenter(
            _fitCenterScale, _fitCenterPoint
        )
        if (animationBuilder != null) {
            animationBuilder.withInterruptible(false).withDuration(_exitAnimationDuration.toLong())
                .start()
        } else {
            _scaleImageView.resetScaleAndCenter()
        }
    }

    private inner class InternalScaleEventListener : ScaleImageEventListenerAdapter() {
        override fun onReady() {
            val viewWidth = _scaleImageView.width
            val viewHeight = _scaleImageView.height
            val imageWidth = _scaleImageView.imageWidth
            val imageHeight = _scaleImageView.imageHeight
            if (imageWidth == 0 || imageHeight == 0 || viewWidth == 0 || viewHeight == 0) {
                return
            }

            configureScale(imageWidth, imageHeight, viewWidth, viewHeight)
            _scaleImageView.setScaleAndCenter(_fitCenterScale, _fitCenterPoint)
        }

        override fun onImageLoaded() {
            setCurrentTargetView(_scaleImageView)
            _draweeView.isVisible = false
            _loadingView?.isVisible = false
            _imageRequestListener?.onImageLoaded()
            if (_transition.isRunning) {
                _isLongImageAnimationPending = true
            } else {
                animateLongImageScale()
            }
        }
    }

    private fun setCurrentTargetView(view: View?) {
        val previousView = _currentTargetView
        if (previousView === view) {
            return
        }
        _currentTargetView = view
        _transition.onTargetSwitched(previousView, view)
    }

    internal val currentTargetView: View?
        get() = _currentTargetView

    internal val baseScale: Float
        get() = _fitCenterScale

    internal val baseCenter: PointF?
        get() = _fitCenterPoint?.let { PointF(it.x, it.y) }

    override fun onDetachedFromWindow() {
        _imageLoader.cancel()
        _transition.cancel()
        _pullDownGestureHelper.cancel()
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (_transition.isActive) {
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (_pullDownGestureHelper.onInterceptTouchEvent(ev, _currentTargetView)) {
            return true
        }
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (_pullDownGestureHelper.onTouchEvent(ev, _currentTargetView)) {
            return true
        }
        return super.onTouchEvent(ev)
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (_transition.clipBoundsFor(child, _transitionClipBounds)) {
            canvas.save()
            val cornerRadius = _transition.clipCornerRadius
            if (cornerRadius > 0f) {
                _transitionClipPath.reset()
                _transitionClipPath.addRoundRect(
                    _transitionClipBounds, cornerRadius, cornerRadius, Path.Direction.CW
                )
                canvas.clipPath(_transitionClipPath)
            } else {
                canvas.clipRect(_transitionClipBounds)
            }
            val result = super.drawChild(canvas, child, drawingTime)
            canvas.restore()
            return result
        }
        return super.drawChild(canvas, child, drawingTime)
    }

    private inner class DraweeGestureListener : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (_draweeView.isVisible) {
                performClick()
                return true
            }
            return false
        }

        override fun onLongPress(e: MotionEvent) {
            if (_draweeView.isVisible) {
                performLongClick()
            }
        }
    }

    interface ScaleValueHook {
        fun initializeValue(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int)

        fun getMinScale(): Float

        fun getMaxScale(): Float

        fun getDoubleTapScale(): Float

        fun getCenter(): PointF
    }

    interface ImageRequestListener {
        fun onRequestStart()

        fun onRequestProgress(progress: Int)

        fun onRequestFailure(error: Throwable?)

        fun onRequestSuccess(uri: Uri, imageFormat: ImageFormat)

        fun onImageLoaded()
    }

    companion object {
        var DEFAULT_ANIMATION_DURATION_MS = 300

        private const val LONG_IMAGE_RATIO = 2.5f
        private const val LONG_IMAGE_MIN_WIDTH = 400

        private fun parseProvider(context: Context, name: String?): LoadingViewProvider {
            if (name.isNullOrEmpty()) {
                return DefaultLoadingViewProvider()
            }
            var className = if (name.startsWith(".")) {
                context.packageName + name
            } else {
                name
            }
            val providerInstance = runCatching {
                val providerClass = context.classLoader.loadClass(className)
                providerClass.getDeclaredConstructor().newInstance() as? LoadingViewProvider
            }.onFailure { it.printStackTrace() }.getOrNull()

            return if (providerInstance != null) {
                providerInstance
            } else {
                DefaultLoadingViewProvider()
            }
        }
    }
}
