package me.relex.largeimage

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import android.view.animation.Interpolator
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.FastOutSlowInInterpolator

interface TransitionInterpolatorProvider {
    fun getEnterInterpolator(): Interpolator

    fun getExitInterpolator(): Interpolator
}

internal class ImageTransition(
    private val container: LargeDraweeView,
    private val scaleImageView: ScaleImageView,
    private val draweeView: PreviewDraweeView,
    private val loadingView: View?
) {

    private enum class Mode { NONE, ENTER, EXIT }

    private var _mode = Mode.NONE
    private var _animator: ValueAnimator? = null
    private var _onEndAction: (() -> Unit)? = null
    private var _isExitEndState = false
    private var _contentView: View? = null
    private var _transitionViews: List<View> = emptyList()
    private var _clipBounds = RectF()
    private var _clipCornerRadius = 0f
    private var _thumbnailCornerRadius = 0f
    private var _containerWidthAtEnter = 0
    private var _containerHeightAtEnter = 0

    private var _enterTransform = ImageTransform.IDENTITY
    private var _enterImageBounds = RectF()
    private var _thumbnailBounds = RectF()

    private var _animatesImageScale = false
    private var _startScale = 0f
    private var _endScale = 0f
    private var _startCenter = PointF()
    private var _endCenter = PointF()
    private var _minScaleBeforeExit = 0f
    private var _staticImageBounds = RectF()
    private var _startDisplayBounds = RectF()
    private var _endDisplayBounds = RectF()

    private val _frameImageBounds = RectF()
    private val _frameDisplayBounds = RectF()
    private val _frameContainerBounds = RectF()
    private val _scratchContainerBounds = RectF()
    private val _scratchDraweeBounds = RectF()
    private val _scratchImageBounds = RectF()
    private val _frameCenter = PointF()

    val isRunning: Boolean
        get() = _mode != Mode.NONE

    internal val clipCornerRadius: Float
        get() = _clipCornerRadius

    internal val isActive: Boolean
        get() = _mode != Mode.NONE || _isExitEndState

    fun startEnter(
        thumbnailBoundsOnScreen: RectF,
        imageAspectRatio: Float,
        thumbnailCornerRadius: Float,
        duration: Int,
        interpolator: Interpolator?,
        onEndAction: (() -> Unit)?
    ) {
        cancel()
        val thumbnailBounds = toContainerBounds(thumbnailBoundsOnScreen)
        if (thumbnailBounds.isEmpty || !RectF.intersects(
                thumbnailBounds,
                containerBounds(_scratchContainerBounds)
            )
        ) {
            onEndAction?.invoke()
            return
        }
        _containerWidthAtEnter = container.width
        _containerHeightAtEnter = container.height
        _transitionViews =
            listOfNotNull(loadingView?.takeIf { it.isVisible }, draweeView, scaleImageView)
        _enterImageBounds.set(imageBoundsOf(container.currentTargetView ?: draweeView))
        _thumbnailBounds.set(thumbnailBounds)
        _thumbnailCornerRadius = thumbnailCornerRadius.coerceAtLeast(0f)
        _enterTransform = TransitionGeometry.mappingTransform(
            _enterImageBounds, TransitionGeometry.coverBounds(thumbnailBounds, imageAspectRatio)
        )
        startAnimator(
            Mode.ENTER,
            duration,
            interpolator ?: defaultInterpolator(),
            ::applyEnterFrame,
            onEndAction
        )
    }

    private fun applyEnterFrame(fraction: Float) {
        val transform = ImageTransform(
            TransitionGeometry.lerp(_enterTransform.scale, 1f, fraction),
            TransitionGeometry.lerp(_enterTransform.translateX, 0f, fraction),
            TransitionGeometry.lerp(_enterTransform.translateY, 0f, fraction)
        )
        applyTransform(transform)
        TransitionGeometry.lerp(
            _thumbnailBounds, containerBounds(_frameContainerBounds), fraction, _clipBounds
        )
        _clipCornerRadius = TransitionGeometry.lerp(_thumbnailCornerRadius, 0f, fraction)
        container.invalidate()
    }

    fun startExit(
        thumbnailBoundsOnScreen: RectF?,
        imageAspectRatio: Float,
        thumbnailCornerRadius: Float,
        duration: Int,
        interpolator: Interpolator?,
        onEndAction: (() -> Unit)?
    ) {
        val contentView = container.currentTargetView
        if (contentView == null) {
            startFadeOut(duration, onEndAction)
            return
        }
        val startTransform = contentView.imageTransform
        val imageBounds = imageBoundsOf(contentView)
        val thumbnailBounds = thumbnailBoundsOnScreen?.let { toContainerBounds(it) } ?: RectF()
        val containerChanged = _containerWidthAtEnter != 0 && (_containerWidthAtEnter != container.width || _containerHeightAtEnter != container.height)
        cancel()
        if (imageBounds.isEmpty || thumbnailBounds.isEmpty || !RectF.intersects(
                thumbnailBounds,
                containerBounds(_scratchContainerBounds)
            ) || containerChanged
        ) {
            startFadeOut(duration, onEndAction)
            return
        }

        _contentView = contentView
        _transitionViews = listOfNotNull(contentView, loadingView?.takeIf { it.isVisible })
        _thumbnailBounds.set(thumbnailBounds)
        _thumbnailCornerRadius = thumbnailCornerRadius.coerceAtLeast(0f)
        _endDisplayBounds.set(
            TransitionGeometry.coverBounds(
                thumbnailBounds,
                if (imageAspectRatio > 0f) imageAspectRatio else aspectRatioOf(imageBounds)
            )
        )
        _startDisplayBounds.set(startTransform.apply(imageBounds, _startDisplayBounds))

        if (contentView === scaleImageView && scaleImageView.isReady) {
            val currentCenter = scaleImageView.center
            val baseCenter = container.baseCenter
            if (currentCenter == null || baseCenter == null || container.baseScale <= 0f) {
                startFadeOut(duration, onEndAction)
                return
            }
            _animatesImageScale = true
            _startScale = scaleImageView.scale
            _startCenter.set(currentCenter)
            _endScale = container.baseScale
            _endCenter.set(baseCenter)
            _minScaleBeforeExit = scaleImageView.minScale
            scaleImageView.minScale = _endScale
        } else {
            _animatesImageScale = false
            _staticImageBounds.set(imageBounds)
        }

        startAnimator(
            Mode.EXIT,
            duration,
            interpolator ?: defaultInterpolator(),
            ::applyExitFrame,
            onEndAction
        )
    }

    private fun applyExitFrame(fraction: Float) {
        if (_animatesImageScale) {
            val imageScale = TransitionGeometry.lerp(_startScale, _endScale, fraction)
            _frameCenter.set(
                TransitionGeometry.lerp(_startCenter.x, _endCenter.x, fraction),
                TransitionGeometry.lerp(_startCenter.y, _endCenter.y, fraction)
            )
            scaleImageView.setScaleAndCenter(imageScale, _frameCenter)
            scaleImageView.imageBoundsAt(imageScale, _frameCenter, _frameImageBounds)
        } else {
            _frameImageBounds.set(_staticImageBounds)
        }
        if (_frameImageBounds.isEmpty) {
            return
        }
        TransitionGeometry.lerp(
            _startDisplayBounds,
            _endDisplayBounds,
            fraction,
            _frameDisplayBounds
        )
        val displayScale = _frameDisplayBounds.width() / _frameImageBounds.width()
        val transform = ImageTransform(
            displayScale,
            _frameDisplayBounds.left - displayScale * _frameImageBounds.left,
            _frameDisplayBounds.top - displayScale * _frameImageBounds.top
        )
        applyTransform(transform)
        TransitionGeometry.lerp(
            containerBounds(_frameContainerBounds), _thumbnailBounds, fraction, _clipBounds
        )
        _clipCornerRadius = TransitionGeometry.lerp(0f, _thumbnailCornerRadius, fraction)
        container.invalidate()
    }

    private fun startFadeOut(duration: Int, onEndAction: (() -> Unit)?) {
        _thumbnailCornerRadius = 0f
        _clipCornerRadius = 0f
        val views = fadeOutViews()
        if (views.isEmpty()) {
            finish(cancelled = false)
            onEndAction?.invoke()
            return
        }
        _transitionViews = views
        _animatesImageScale = false
        startAnimator(Mode.EXIT, duration, defaultInterpolator(), ::applyFadeOutFrame, onEndAction)
    }

    private fun applyFadeOutFrame(fraction: Float) {
        _transitionViews.forEach { it.alpha = 1f - fraction }
        container.invalidate()
    }

    private fun fadeOutViews(): List<View> {
        val contentView = container.currentTargetView
        val views = when {
            contentView != null -> listOf(contentView)
            draweeView.isVisible -> listOf(draweeView)
            scaleImageView.isVisible -> listOf(scaleImageView)
            else -> emptyList()
        }
        return if (loadingView?.isVisible == true) views + loadingView else views
    }

    private fun applyTransform(transform: ImageTransform) {
        _transitionViews.forEach { view ->
            view.imageTransform = ImageTransform(
                transform.scale,
                transform.translateX - (1f - transform.scale) * view.left,
                transform.translateY - (1f - transform.scale) * view.top
            )
        }
    }

    fun onTargetSwitched(previousView: View?, newView: View?) {
        if (_mode != Mode.EXIT || previousView == null || newView == null || _contentView != previousView) {
            return
        }
        applyTransform(previousView.imageTransform)
        previousView.resetImageTransform()
        _contentView = newView
        _transitionViews = listOfNotNull(newView, loadingView?.takeIf { it.isVisible })
        _animatesImageScale = false
        _staticImageBounds.set(imageBoundsOf(newView))
    }

    fun cancel() {
        val animator = _animator
        if (animator != null) {
            animator.cancel()
        } else {
            finish(cancelled = true)
        }
    }

    private fun startAnimator(
        mode: Mode,
        duration: Int,
        interpolator: Interpolator,
        frame: (Float) -> Unit,
        onEndAction: (() -> Unit)?
    ) {
        _mode = mode
        _onEndAction = onEndAction
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.interpolator = interpolator
        animator.duration = duration.coerceAtLeast(0).toLong()
        animator.addUpdateListener { frame(it.animatedFraction) }
        animator.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false

            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                _animator = null
                val endAction = _onEndAction
                _onEndAction = null
                finish(cancelled = cancelled)
                if (!cancelled) {
                    endAction?.invoke()
                }
            }
        })
        frame(0f)
        animator.start()
        _animator = animator
    }

    private fun finish(cancelled: Boolean) {
        val completedExit = _mode == Mode.EXIT && !cancelled
        if (_mode == Mode.EXIT && _animatesImageScale && cancelled) {
            scaleImageView.minScale = _minScaleBeforeExit
        }
        _isExitEndState = completedExit
        _contentView = null
        _animatesImageScale = false
        if (completedExit) {
            _mode = Mode.NONE
            container.invalidate()
            return
        }
        _transitionViews.forEach {
            it.resetImageTransform()
            it.alpha = 1f
        }
        _transitionViews = emptyList()
        _clipBounds.setEmpty()
        _clipCornerRadius = 0f
        _thumbnailCornerRadius = 0f
        _mode = Mode.NONE
        container.invalidate()
    }

    internal fun clipBoundsFor(child: View, out: RectF): Boolean {
        if (!isActive || child !in _transitionViews || _clipBounds.isEmpty) {
            return false
        }
        out.set(_clipBounds)
        return true
    }

    private fun toContainerBounds(screenBounds: RectF): RectF {
        val location = IntArray(2)
        container.getLocationOnScreen(location)
        val bounds = RectF(screenBounds)
        bounds.offset(-location[0].toFloat(), -location[1].toFloat())
        return bounds
    }

    private fun containerBounds(out: RectF): RectF {
        out.set(0f, 0f, container.width.toFloat(), container.height.toFloat())
        return out
    }

    private fun imageBoundsOf(view: View?): RectF {
        val bounds = when (view) {
            scaleImageView -> scaleImageView.imageBounds(_scratchImageBounds)
            draweeView -> {
                draweeView.hierarchy.getActualImageBounds(_scratchDraweeBounds)
                _scratchDraweeBounds
            }

            else -> RectF()
        }
        if (bounds.isEmpty) {
            bounds.set(0f, 0f, container.width.toFloat(), container.height.toFloat())
        }
        return bounds
    }

    private fun aspectRatioOf(rect: RectF): Float = if (rect.height() > 0f) rect.width() / rect.height() else 0f

    private fun defaultInterpolator(): Interpolator = FastOutSlowInInterpolator()
}
