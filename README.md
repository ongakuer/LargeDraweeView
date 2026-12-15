# LargeDraweeView

[![Maven Central Version](https://img.shields.io/maven-central/v/me.relex/large-drawee-view)](https://central.sonatype.com/artifact/me.relex/large-drawee-view)

## Preview

| Hero animations                                                                                        | Long image                                                                                        |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------- |
| ![img](https://raw.githubusercontent.com/ongakuer/LargeDraweeView/main/screenshot/hero-animations.gif) | ![img](https://raw.githubusercontent.com/ongakuer/LargeDraweeView/main/screenshot/long-image.gif) |

## English | [中文](README.zh.md)

Several years ago, I created the [PhotoDraweeView](https://github.com/ongakuer/PhotoDraweeView) project, but it was not suitable in the production environment, more like a demo for learning gesture zooming.

In most cases, Apps use Cloud Object Storage Service (OSS) to load web images. Usually, small images (processed by OSS) are displayed in App Feeds, The original image is loaded only after being clicked. This is a reasonable way to use network resources and mobile memory.

[SubscaleView](https://github.com/davemorrissey/subsampling-scale-image-view) is excellent in terms of image zooming and BitmapRegionDecoder. We only need to integrate Fresco's image cache and user interaction experience.

In fact, LargeDraweeView has been used in our app for many years, Its user interaction experience for viewing images is basically similar to that of WeChat and Weibo.

-   For Hero animations, LargeDraweeView has built-in enter/exit transitions driven by the image rect (see below).

-   Long image can be auto scaled to fit the view size and provide a smooth vertical scrolling experience

-   Supports custom LoadingViewProvider

-   Supports custom ScaleValueHook

-   Additional pull-down gesture for exiting

We initially use some "magic" to handle immersive status bar/navigation bar and back pressed listening. However, with the later introduction of `WindowInsetsControllerCompat` and `OnBackPressedDispatcher`, LargeDraweeView has gradually become more generalized.

Inspired by Fresco 3.4.0's new file cache invocation, I decided to rewrite this project using Kotlin and open-source it.

## Usage

### Dependencies

```groovy
implementation('com.facebook.fresco:fresco:3.10.0')
implementation('com.davemorrissey.labs:subsampling-scale-image-view-androidx:3.10.0')
implementation('me.relex:large-drawee-view:1.3.1')
```

### XML

```xml
<me.relex.largeimage.LargeDraweeView
    android:id="@+id/image_view"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    app:show_loading="true"
    app:loading_view_provider=".loading.ImageLoadingViewProvider"
    app:enable_pull_down_gesture="true"
    app:exit_duration="300"
    app:long_image_animation="true" />
```

| LargeDraweeView          | Description                                                              |
| :----------------------- | :----------------------------------------------------------------------- |
| show_loading             | Default True                                                             |
| loading_view_provider    | Custom LoadingViewProvider class                                         |
| enable_pull_down_gesture | Enable pull-down gesture, default False                                  |
| enter_duration           | Hero enter animation duration, default 300                               |
| exit_duration            | Exit duration including pull-down exit, double-tap reset and image reset |
| long_image_ratio         | Ratio for long image, default 2.5                                        |
| long_image_min_width     | Minimum width for long image, default 400                                |
| long_image_animation     | Initial animation display for long images, default False                 |

### Code

LargeDraweeView loads image using `LargeImageInfo` data object. `LargeImageInfo.Builder` providing a better way to configure parameters.

```kotlin
val info = LargeImageInfo.Builder().apply {
    lowImageUrl(lowUrl)
    imageUrl(heightUrl)
}.build()

largeDraweeView.load(info)
```

| LargeImageInfo       | Description                                                                                              |
| :------------------- | :------------------------------------------------------------------------------------------------------- |
| imageUri             | Uri of the large image                                                                                   |
| lowImageUri          | Uri of the low-resolution image (optional)                                                               |
| sharedTransitionRect | Thumbnail rect on screen, used with the hero transition (optional)                                       |
| imageSize            | Original image dimensions for the cover-rect calculation, used with the hero transition (optional)       |
| cornerRadius         | Thumbnail corner radius in px for the hero transition. Defaults to -1 (unset, auto-detected from `sharedTransitionView`); explicit values including 0 are never overwritten |

### Hero animations

Hero transitions are built into LargeDraweeView since 1.2.0, no extra container view is required:

```kotlin
// Viewer activity
binding.imageView.load(info)
if (savedInstanceState == null) {
    binding.imageView.startEnterTransition(info)
}

// Exit: back press, single tap or pull-down confirm
binding.imageView.startExitTransition(info) { finish() }
```

| API                                          | Description                                                                                                                                            |
| :------------------------------------------- | :----------------------------------------------------------------------------------------------------------------------------------------------------- |
| startEnterTransition(info)                   | Enter animation from the thumbnail rect. Waits for the first layout, no-op when `sharedTransitionRect` is empty.                                        |
| startExitTransition(info) { }                | Exit animation. Works from the zoomed or dragged state — the image flies straight back to the thumbnail, no `reset()` needed.                            |
| cancelTransition() / isTransitionRunning     | Cancel / query a running transition.                                                                                                                   |
| setTransitionInterpolatorProvider(provider)  | Custom enter/exit interpolators.                                                                                                                       |

The exit falls back to a fade-out when the view size changed after entering (rotation, foldable, split-screen) or the thumbnail rect is empty / off screen. A pull-down confirm hands the current drag transform over to the exit animation seamlessly. See [LargePhotoActivity](app/src/main/java/me/relex/sample/largeimage/hero/LargePhotoActivity.kt) and [LargeGalleryActivity](app/src/main/java/me/relex/sample/largeimage/hero/LargeGalleryActivity.kt) for full examples.

## Principles

LargeDraweeView is a ViewGroup that combines the features of 3 Views.

Top layer: LoadingView

Middle layer: Fresco PreviewDraweeView, for low-resolution preview and animated image support

Bottom layer: SubscaleView

When loading a web image, LoadingView and PreviewDraweeView are displayed first. At the same time, `FrescoImageLoader` is used to query Fresco’s file cache or handle downloading. And then, it provides a file for SubscaleView. Finally, LoadingView and PreviewDraweeView are hidden.

The Hero transition is driven by a single `ValueAnimator`, interpolating scale, translation and the rounded clip rect of the views above, so no wrapper layout is needed.

The transition and gesture code (`ImageTransition`, `TransitionGeometry`, `PullDownGestureHelper`) doesn't depend on Fresco. Only the loading layer does: `PreviewDraweeView`, `FrescoImageLoader` and the `ImageRequest`-based `load()`. To adapt it to Glide or Coil, fork the module and replace those parts.
