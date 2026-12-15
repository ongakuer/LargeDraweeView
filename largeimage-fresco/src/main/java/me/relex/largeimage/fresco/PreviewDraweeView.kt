package me.relex.largeimage.fresco

import android.content.Context
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import com.facebook.drawee.generic.GenericDraweeHierarchy
import com.facebook.drawee.view.SimpleDraweeView
import me.relex.largeimage.core.transition.PreviewBoundsProvider

class PreviewDraweeView : SimpleDraweeView, PreviewBoundsProvider {

    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, defStyle: Int) : super(
        context, attrs, defStyle
    )

    constructor(
        context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int
    ) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, hierarchy: GenericDraweeHierarchy) : super(context, hierarchy)

    // Disable Touch Event
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = true

    override fun imageBounds(out: RectF): Boolean {
        hierarchy.getActualImageBounds(out)
        return !out.isEmpty
    }
}
