package me.relex.largeimage.core

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.withStyledAttributes
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import me.relex.largeimage.core.gesture.PullDownGestureHelper
import me.relex.largeimage.core.gesture.PullDownListener
import me.relex.largeimage.core.loader.LargeImageLoader
import me.relex.largeimage.core.loader.LargeImageFormat
import me.relex.largeimage.core.loader.LoaderCallback
import me.relex.largeimage.core.loading.DefaultLoadingViewProvider
import me.relex.largeimage.core.loading.LoadingViewProvider
import me.relex.largeimage.core.model.LargeImageInfo
import me.relex.largeimage.core.transition.ImageTransition
import me.relex.largeimage.core.transition.TransitionInterpolatorProvider
import me.relex.largeimage.core.view.ScaleImageEventListenerAdapter
import me.relex.largeimage.core.view.ScaleImageView
import kotlin.math.max
import kotlin.math.min

abstract class BaseLargeDraweeView<PreviewView : View, Loader : LargeImageLoader> @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    protected lateinit var previewView: PreviewView
    private lateinit var _scaleImageView: ScaleImageView
    private val _transition: ImageTransition
    private val _transitionClipBounds = RectF()
    private val _transitionClipPath = Path()
    private var _loadingView: View? = null
    private var _loadingViewProvider: LoadingViewProvider? = null
    private var _currentTargetView: View? = null

    protected val largeImageLoader: Loader = createLargeImageLoader()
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
    private var _isShowLoadingPending = false

    init {
        _pullDownGestureHelper = PullDownGestureHelper(context, DraweeGestureListener())
        configAttribute(context, attrs, defStyleAttr)
        initViews(context)
        _transition = ImageTransition(this, _scaleImageView, previewView)
        _pullDownGestureHelper.isExitTransitionRunning = { _transition.isRunning }
    }

    @SuppressLint("CustomViewStyleable")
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
            setOnClickListener { this@BaseLargeDraweeView.performClick() }
            setOnLongClickListener {
                this@BaseLargeDraweeView.performLongClick()
                return@setOnLongClickListener true
            }
            onSizeChangedListener = this@BaseLargeDraweeView::onScaleImageSizeChanged
        }
        addView(_scaleImageView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        // Middle Layer
        previewView = createPreviewView().apply {
            setOnClickListener { this@BaseLargeDraweeView.performClick() }
            setOnLongClickListener {
                this@BaseLargeDraweeView.performLongClick()
                return@setOnLongClickListener true
            }
        }
        addView(previewView, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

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

    protected abstract fun createPreviewView(): PreviewView

    protected abstract fun setLowResImage(localUri: Uri)

    protected abstract fun clearLowResImage()

    protected abstract fun playAnimatedImage(localUri: Uri, onReady: () -> Unit)

    protected abstract fun createLargeImageLoader(): Loader

    fun setInternalLoadingEnable(enable: Boolean) {
        _enableInternalLoading = enable
        if (!enable) {
            hideLoadingView()
        }
    }

    // The loading view is deferred while a hero transition is running,
    // it only shows after the enter transition ends naturally.
    private fun showLoadingView() {
        if (_transition.isRunning) {
            _isShowLoadingPending = true
        } else {
            _loadingView?.isVisible = true
        }
    }

    private fun hideLoadingView() {
        _isShowLoadingPending = false
        _loadingView?.isVisible = false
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
        _pullDownGestureHelper.cancel()
        doOnLayout {
            // Hide the loading view before the enter transition starts,
            // reshow it after the transition ends if still loading.
            _loadingView?.takeIf { it.isVisible }?.let {
                it.isVisible = false
                _isShowLoadingPending = true
            }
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
        hideLoadingView()
        _pullDownGestureHelper.cancel()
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
        if (_isShowLoadingPending) {
            _isShowLoadingPending = false
            _loadingView?.isVisible = true
        }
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
        // Uri.EMPTY and Uri.parse("") are both treated as "no low-res image".
        load(info.imageUri, info.lowImageUri.takeUnless { it.toString().isEmpty() })
    }

    fun load(imageUri: Uri, lowImageUri: Uri? = null) {
        setCurrentTargetView(null)
        fetchLowImage(lowImageUri)
        fetchImage(imageUri)
    }

    fun reset() {
        if (_scaleImageView.isVisible) {
            resetScaleImageScaleAndCenter()
        }
    }

    private fun fetchLowImage(lowImageUri: Uri?) {
        if (lowImageUri == null) {
            clearLowResImage()
            previewView.isVisible = false
        } else {
            setLowResImage(lowImageUri)
            previewView.isVisible = true
            setCurrentTargetView(previewView)
        }
    }

    private fun fetchImage(imageUri: Uri) {
        largeImageLoader.cancel()

        val loadingView = _loadingView
        val loadingViewProvider = _loadingViewProvider

        if (_enableInternalLoading && loadingView != null && loadingViewProvider != null) {
            showLoadingView()
            loadingViewProvider.progress(0)
        }
        _scaleImageView.isVisible = false
        _scaleImageView.setOnImageEventListener(null)
        _isLongImageAnimationPending = false
        largeImageLoader.load(context, imageUri, InternalLoaderCallback())
    }

    protected fun beginFetch() {
        val loadingView = _loadingView
        val loadingViewProvider = _loadingViewProvider
        largeImageLoader.cancel()

        if (_enableInternalLoading && loadingView != null && loadingViewProvider != null) {
            showLoadingView()
            loadingViewProvider.progress(0)
        }
        _scaleImageView.isVisible = false
        _scaleImageView.setOnImageEventListener(null)
        _isLongImageAnimationPending = false
    }

    protected fun resetCurrentTarget() {
        setCurrentTargetView(null)
    }

    protected fun markPreviewAsTarget() {
        setCurrentTargetView(previewView)
    }

    protected inner class InternalLoaderCallback : LoaderCallback {
        override fun onLoaderStart() {
            _imageRequestListener?.onRequestStart()
        }

        override fun onLoaderProgress(progress: Int) {
            _imageRequestListener?.onRequestProgress(progress)
            if (_enableInternalLoading) {
                _loadingViewProvider?.progress(progress)
            }
        }

        override fun onLoaderSuccess(localUri: Uri, format: LargeImageFormat) {
            loadImageUri(localUri, format)
            _imageRequestListener?.onRequestSuccess(localUri, format)
        }

        override fun onLoaderFailure(error: Throwable?) {
            error?.printStackTrace()
            _imageRequestListener?.onRequestFailure(error)
        }

        override fun onLoaderFinish() {
        }
    }

    protected open fun isAnimatedImageSupported(format: LargeImageFormat): Boolean = true

    private fun loadImageUri(localUri: Uri, format: LargeImageFormat) {
        if (format.isAnimated && isAnimatedImageSupported(format)) {
            previewView.isVisible = true
            setCurrentTargetView(previewView)
            _scaleImageView.isVisible = false
            playAnimatedImage(localUri) {
                hideLoadingView()
                _imageRequestListener?.onImageLoaded()
            }
        } else {
            _scaleImageView.isVisible = true
            _scaleImageView.setOrientation(SubsamplingScaleImageView.ORIENTATION_USE_EXIF)
            _scaleImageView.setOnImageEventListener(InternalScaleEventListener())
            _scaleImageView.setOnStateChangedListener(_scaleImageOnStateChangedListener)
            _scaleImageView.setImage(CoreImageUtil.toImageSource(localUri))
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
            previewView.isVisible = false
            hideLoadingView()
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
        largeImageLoader.cancel()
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
            if (previewView.isVisible) {
                performClick()
                return true
            }
            return false
        }

        override fun onLongPress(e: MotionEvent) {
            if (previewView.isVisible) {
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

        fun onRequestSuccess(uri: Uri, format: LargeImageFormat)

        fun onImageLoaded()
    }

    companion object {
        const val DEFAULT_ANIMATION_DURATION_MS = 300

        private const val LONG_IMAGE_RATIO = 2.5f
        private const val LONG_IMAGE_MIN_WIDTH = 400

        private fun parseProvider(context: Context, name: String?): LoadingViewProvider {
            if (name.isNullOrEmpty()) {
                return DefaultLoadingViewProvider()
            }
            val className = if (name.startsWith(".")) {
                context.packageName + name
            } else {
                name
            }
            val providerInstance = runCatching {
                val providerClass = context.classLoader.loadClass(className)
                providerClass.getDeclaredConstructor().newInstance() as? LoadingViewProvider
            }.onFailure { it.printStackTrace() }.getOrNull()

            return providerInstance ?: DefaultLoadingViewProvider()
        }
    }
}
