package me.relex.sample.largeimage.hero

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.SparseArray
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager.SimpleOnPageChangeListener
import me.relex.largeimage.core.model.LargeImageInfo
import me.relex.largeimage.core.gesture.PullDownListener
import me.relex.largeimage.fresco.LargeDraweeView
import me.relex.sample.largeimage.R
import me.relex.sample.largeimage.databinding.ActivityFrescoLargeGalleryBinding
import me.relex.sample.largeimage.databinding.ItemFrescoLargeGalleryBinding
import me.relex.sample.largeimage.viewBinding
import kotlin.math.max
import kotlin.math.min

class FrescoLargeGalleryActivity : AppCompatActivity(R.layout.activity_fresco_large_gallery) {
    private val binding by viewBinding(ActivityFrescoLargeGalleryBinding::bind)

    private lateinit var list: List<LargeImageInfo>
    private var currentPosition = 0
    private var isEnterTransitionPending = false
    private val imageAdapter by lazy(LazyThreadSafetyMode.NONE) { ImagePagerAdapter() }
    private val onBackPressedCallback: OnBackPressedCallback = object :
        OnBackPressedCallback(true) {

        override fun handleOnBackPressed() {
            binding.backgroundView.animate().alpha(0f).setDuration(300L).start()
            binding.indicatorView.animate().alpha(0f).setDuration(300L).start()
            val currentView = imageAdapter.getCurrentView(currentPosition)
            if (currentView == null) {
                finish()
            } else {
                currentView.startExitTransition(list[currentPosition]) { finish() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        isEnterTransitionPending = savedInstanceState == null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }

        try {
            currentPosition = intent.getIntExtra(BUNDLE_POSITION, 0)
            list = requireNotNull(
                IntentCompat.getParcelableArrayListExtra(
                    intent, BUNDLE_LARGE_IMAGE_INFO_LIST, LargeImageInfo::class.java
                )
            )
        } catch (_: Exception) {
            finish()
            return
        }
        onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        initWindowInsets()
        initViews()
    }

    private var _windowInsetsController: WindowInsetsControllerCompat? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        _windowInsetsController?.hide(
            WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.captionBar()
        )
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
        ViewCompat.setOnApplyWindowInsetsListener(
            binding.root, OnApplyWindowInsetsListener { v, insets ->
                val systemInset = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.tappableElement()
                )
                binding.indicatorView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                    bottomMargin = systemInset.bottom
                }
                return@OnApplyWindowInsetsListener insets
            })
    }

    private fun initViews() {
        binding.viewPager.addOnPageChangeListener(object : SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                currentPosition = position
            }
        })
        binding.viewPager.adapter = imageAdapter
        binding.indicatorView.setViewPager(binding.viewPager)
        binding.indicatorView.isVisible = list.size > 1
        binding.viewPager.currentItem = currentPosition

        binding.backgroundView.animate().alpha(1f).setDuration(250L).start()
        binding.indicatorView.animate().alpha(1f).setDuration(250L).start()
    }

    private inner class ImagePagerAdapter : PagerAdapter() {
        private val _sparseArray = SparseArray<LargeDraweeView>()

        override fun getCount(): Int {
            return if (list.isEmpty()) 0 else list.size
        }

        override fun isViewFromObject(view: View, targetObject: Any): Boolean {
            return view === targetObject
        }

        override fun destroyItem(
            container: ViewGroup, position: Int, targetObject: Any
        ) {
            _sparseArray.remove(position)
            container.removeView(targetObject as View)
        }

        override fun instantiateItem(container: ViewGroup, position: Int): Any {
            val imageView = ItemFrescoLargeGalleryBinding.inflate(
                LayoutInflater.from(container.context), container, false
            ).root
            imageView.apply {
                setInternalLoadingEnable(true)
                setPullDownGestureEnable(true)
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
            }
            container.addView(
                imageView, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            imageView.load(list[position])
            if (isEnterTransitionPending && position == currentPosition) {
                isEnterTransitionPending = false
                imageView.startEnterTransition(list[position])
            }
            _sparseArray.put(position, imageView)
            return imageView
        }

        fun getCurrentView(position: Int): LargeDraweeView? {
            return _sparseArray[position]
        }
    }

    companion object {
        private const val BUNDLE_LARGE_IMAGE_INFO_LIST = "large_image_info_list"
        private const val BUNDLE_POSITION = "bundle_position"

        fun startActivity(context: Context, infoList: List<LargeImageInfo>, position: Int = 0) {
            context.startActivity(Intent(context, FrescoLargeGalleryActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putParcelableArrayListExtra(BUNDLE_LARGE_IMAGE_INFO_LIST, ArrayList(infoList))
                putExtra(BUNDLE_POSITION, position)
            })
        }
    }
}
