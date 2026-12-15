package me.relex.sample.largeimage

import android.app.Application
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import androidx.viewbinding.ViewBinding
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import com.facebook.drawee.backends.pipeline.Fresco

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Fresco.initialize(applicationContext)
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context).components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }.build()
        }
    }
}

inline fun <T : ViewBinding> AppCompatActivity.viewBinding(
    crossinline bindingView: (view: android.view.View) -> T
) = lazy(LazyThreadSafetyMode.NONE) {
    val rootView = this.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        ?: throw IllegalArgumentException("Use AppCompatActivity(@LayoutRes int contentLayoutId)")
    bindingView.invoke(rootView)
}
