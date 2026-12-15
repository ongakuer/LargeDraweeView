package me.relex.largeimage.core.gesture

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator
import me.relex.largeimage.core.BaseLargeDraweeView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal class PullDownGestureHelper(
    context: Context, gestureListener: GestureDetector.OnGestureListener
) {
    private val _touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val _gestureDetector: GestureDetector = GestureDetector(context, gestureListener)

    var pullDownListener: PullDownListener? = null
    var enablePullDown = false
    var resetDuration = BaseLargeDraweeView.DEFAULT_ANIMATION_DURATION_MS
    var isExitTransitionRunning: (() -> Boolean)? = null

    private var _velocityTracker: VelocityTracker? = null
    private var _downX = 0f
    private var _downY = 0f
    private var _hasDownPoint = false
    private var _state = State.IDLE
    private var _resetAnimator: ValueAnimator? = null

    private enum class State { IDLE, DRAGGING, RESETTING }

    fun onInterceptTouchEvent(ev: MotionEvent, targetView: View?): Boolean {
        if (targetView == null) {
            return false
        }
        if (_state == State.RESETTING) {
            return true
        }
        _gestureDetector.onTouchEvent(ev)

        if (!enablePullDown) {
            return false
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                _downX = ev.rawX
                _downY = ev.rawY
                _hasDownPoint = true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!_hasDownPoint) {
                    return false
                }
                val deltaX = abs(ev.rawX - _downX)
                val deltaY = ev.rawY - _downY
                if (deltaY > _touchSlop && deltaX <= _touchSlop) {
                    return true
                }
            }

            MotionEvent.ACTION_UP, //
            MotionEvent.ACTION_CANCEL -> {
                clearGesture()
            }

            else -> {}
        }
        return false
    }

    fun onTouchEvent(ev: MotionEvent, targetView: View?): Boolean {
        if (targetView == null || !enablePullDown) {
            return false
        }
        if (_state == State.RESETTING) {
            return true
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                _downX = ev.rawX
                _downY = ev.rawY
                _hasDownPoint = true
                addVelocityMovement(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!_hasDownPoint) {
                    return false
                }
                addVelocityMovement(ev)
                val deltaY = ev.rawY - _downY
                if (deltaY > _touchSlop || _state == State.DRAGGING) {
                    _state = State.DRAGGING
                    targetView.parent.requestDisallowInterceptTouchEvent(true)
                    moveView(targetView, ev.rawX, ev.rawY)
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val cancelled = ev.actionMasked == MotionEvent.ACTION_CANCEL
                val wasDragging = _state == State.DRAGGING
                _state = State.IDLE
                if (!wasDragging) {
                    clearGesture()
                    return false
                }
                targetView.parent.requestDisallowInterceptTouchEvent(false)
                if (cancelled) {
                    resetView(targetView, ev.rawX, ev.rawY)
                    return true
                }
                val velocity = computeVelocity()
                val confirmed = velocity >= FLING_CONFIRM_VELOCITY || abs(ev.rawY - _downY) > targetView.height / 4f
                if (confirmed) {
                    pullDownListener?.onPullDownConfirm()
                    if (isExitTransitionRunning?.invoke() == true) {
                        clearGesture()
                        return true
                    }
                }
                resetView(targetView, ev.rawX, ev.rawY)
            }

            else -> {}
        }
        return false
    }

    fun cancel() {
        _resetAnimator?.cancel()
        _resetAnimator = null
        _state = State.IDLE
        clearGesture()
    }

    private fun clearGesture() {
        _hasDownPoint = false
        _downX = 0f
        _downY = 0f
        releaseVelocity()
    }

    private fun addVelocityMovement(event: MotionEvent) {
        var velocityTracker = _velocityTracker
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
            _velocityTracker = velocityTracker
        }
        velocityTracker.addMovement(event)
    }

    private fun computeVelocity(): Float {
        var yVelocity = 0f
        var velocityTracker = _velocityTracker
        if (velocityTracker != null) {
            velocityTracker.computeCurrentVelocity(1000)
            yVelocity = velocityTracker.yVelocity
            releaseVelocity()
        }
        return yVelocity
    }

    private fun releaseVelocity() {
        _velocityTracker?.clear()
        _velocityTracker?.recycle()
        _velocityTracker = null
    }

    private fun moveView(targetView: View, movingX: Float, movingY: Float) {
        val deltaX = movingX - _downX
        val deltaY = movingY - _downY
        var percent: Float
        var scale = 1f
        if (deltaY > 0) {
            percent = (1 - abs(deltaY) / targetView.height).coerceIn(0f, 1f)
            scale = min(max(percent, MIN_SCALE_SIZE), 1.0f)
            pullDownListener?.onDragPercent(percent)
        }
        targetView.translationX = deltaX
        targetView.translationY = deltaY
        targetView.scaleX = scale
        targetView.scaleY = scale
    }

    private fun resetView(targetView: View, upX: Float, upY: Float) {
        _state = State.RESETTING
        val downX = _downX
        val downY = _downY
        _resetAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = resetDuration.coerceAtLeast(0).toLong()
            interpolator = LinearOutSlowInInterpolator()
            addUpdateListener {
                val fraction = it.animatedValue as Float
                moveView(
                    targetView, downX + (upX - downX) * fraction, downY + (upY - downY) * fraction
                )
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    _resetAnimator = null
                    _state = State.IDLE
                    clearGesture()
                }
            })
            start()
        }
    }

    companion object {
        private const val MIN_SCALE_SIZE = 0.3f
        private const val FLING_CONFIRM_VELOCITY = 1000f
    }
}
