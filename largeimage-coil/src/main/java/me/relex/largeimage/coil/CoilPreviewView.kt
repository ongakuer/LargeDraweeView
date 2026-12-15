package me.relex.largeimage.coil

import android.content.Context
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.appcompat.widget.AppCompatImageView
import me.relex.largeimage.core.transition.PreviewBoundsProvider

class CoilPreviewView : AppCompatImageView, PreviewBoundsProvider {

    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, defStyle: Int) : super(
        context, attrs, defStyle
    )

    private val _sourceBounds = RectF()

    // Disable Touch Event
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = true

    override fun imageBounds(out: RectF): Boolean {
        val drawable = drawable ?: return false
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        if (width <= 0 || height <= 0) {
            return false
        }
        _sourceBounds.set(0f, 0f, width.toFloat(), height.toFloat())
        imageMatrix.mapRect(_sourceBounds)
        out.set(_sourceBounds)
        return !out.isEmpty
    }
}
