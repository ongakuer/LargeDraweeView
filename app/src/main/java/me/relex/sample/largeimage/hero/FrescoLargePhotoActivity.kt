package me.relex.sample.largeimage.hero

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import me.relex.largeimage.core.model.LargeImageInfo
import me.relex.largeimage.core.gesture.PullDownListener
import me.relex.sample.largeimage.R
import me.relex.sample.largeimage.databinding.ActivityFrescoLargePhotoBinding
import me.relex.sample.largeimage.viewBinding
import kotlin.math.max
import kotlin.math.min

class FrescoLargePhotoActivity : AppCompatActivity(R.layout.activity_fresco_large_photo) {
    private val binding by viewBinding(ActivityFrescoLargePhotoBinding::bind)
    private lateinit var largeImageInfo: LargeImageInfo

    private val onBackPressedCallback: OnBackPressedCallback = object :
        OnBackPressedCallback(true) {

        override fun handleOnBackPressed() {
            binding.backgroundView.animate().alpha(0f).setDuration(300L).start()
            binding.imageView.startExitTransition(largeImageInfo) { finish() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }

        try {
            largeImageInfo = requireNotNull(
                IntentCompat.getParcelableExtra(
                    intent, BUNDLE_LARGE_IMAGE_INFO, LargeImageInfo::class.java
                )
            )
        } catch (_: Exception) {
            finish()
            return
        }
        onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        initWindowInsets()
        initViews(playEnterTransition = savedInstanceState == null)
    }

    private var _windowInsetsController: WindowInsetsControllerCompat? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            _windowInsetsController?.hide(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.captionBar()
            )
        }
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overridePendingTransition(0, 0)
        }
    }

    private fun initWindowInsets() {
        _windowInsetsController = WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.captionBar())
        }
    }

    private fun initViews(playEnterTransition: Boolean) {
        binding.imageView.apply {
            setOnClickListener { onBackPressedCallback.handleOnBackPressed() }
            setPullDownListener(object : PullDownListener {
                private var _isPullDownConfirmed = false

                override fun onDragPercent(percent: Float) {
                    if (_isPullDownConfirmed) return
                    binding.backgroundView.alpha = min(max(percent, 0.4f), 1f)
                }

                override fun onPullDownConfirm() {
                    _isPullDownConfirmed = true
                    onBackPressedCallback.handleOnBackPressed()
                }
            })
            load(largeImageInfo)
        }

        if (playEnterTransition) {
            binding.imageView.startEnterTransition(largeImageInfo)
        }
        binding.backgroundView.animate().alpha(1f).setDuration(250L).start()
    }

    companion object {
        private const val BUNDLE_LARGE_IMAGE_INFO = "large_image_info"

        fun startActivity(context: Context, info: LargeImageInfo) {
            context.startActivity(Intent(context, FrescoLargePhotoActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(BUNDLE_LARGE_IMAGE_INFO, info)
            })
        }
    }
}
