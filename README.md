# LargeDraweeView

[![Maven Central Version](https://img.shields.io/maven-central/v/me.relex/largeimage-core)](https://central.sonatype.com/artifact/me.relex/largeimage-core)

## Preview

| Hero animations                                                                                        | Long image                                                                                        |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------- |
| ![img](https://raw.githubusercontent.com/ongakuer/LargeDraweeView/main/screenshot/hero-animations.gif) | ![img](https://raw.githubusercontent.com/ongakuer/LargeDraweeView/main/screenshot/long-image.gif) |

## English | [中文](README.zh.md)

Several years ago, I created the [PhotoDraweeView](https://github.com/ongakuer/PhotoDraweeView) project, but it was never used in production — more like a demo for learning gesture zooming.

In most cases, Apps use cloud object storage (OSS) to load web images. Small images processed by OSS are displayed in feeds, and the original image is only loaded after being clicked. This is a reasonable way to use network resources and mobile memory.

[SubscaleView](https://github.com/davemorrissey/subsampling-scale-image-view) is excellent at image zooming and BitmapRegionDecoder, so we only need to integrate the image library's caching with a smooth interaction experience.

In fact, LargeDraweeView has been used in our app for many years, and its image viewing experience is basically similar to WeChat and Weibo.

-   Hero animations are built into LargeDraweeView, interpolated by the image rect for enter/exit (see below).

-   Long images are auto-scaled when conditions are met, so the image can be scrolled through from top to bottom

-   Supports custom LoadingViewProvider

-   Supports custom ScaleValueHook

-   Additional pull-down gesture for exiting

In the early days we used some "magic" to handle the immersive status bar/navigation bar and back press listening. Later, with the introduction of `WindowInsetsControllerCompat` and `OnBackPressedDispatcher`, the view gradually became generic.

The project was later rewritten in Kotlin and open-sourced. Since 2.0.0 it is split into `largeimage-core` and image-library adapter layers, supporting both Fresco and Coil3, with an optional Compose extension.

## Principles

LargeDraweeView is simply a wrapper of 3 Views.

Top layer: LoadingView

Middle layer: a low-resolution preview view, for placeholder display and animated image support

Bottom layer: SubscaleView, i.e. `subsampling-scale-image-view`

When loading a web image, the LoadingView and the preview view are shown first. The adapter's LargeImageLoader queries the file cache and downloads the image; once done, the File is handed over to the SubscaleView for rendering, and the LoadingView and preview view are hidden.

The Hero transition is driven by a single `ValueAnimator`.

## Usage

### Dependencies

Since 2.0.0 the library is split into a core module plus image-library adapter modules. Pick the one that matches your app; the image library itself is declared by your app.

**Fresco adapter:**

```groovy
implementation('com.facebook.fresco:fresco:3.10.0')
implementation('com.facebook.fresco:animated-gif:3.10.0') // optional, GIF playback
implementation('me.relex:subsampling-scale-image-view:3.10.1')
implementation('me.relex:largeimage-core:2.0.0')
implementation('me.relex:largeimage-fresco:2.0.0')
```

**Coil adapter:**

```groovy
implementation('io.coil-kt.coil3:coil:3.7.0')
implementation('io.coil-kt.coil3:coil-gif:3.7.0') // optional, GIF playback
implementation('io.coil-kt.coil3:coil-network-okhttp:3.7.0')
implementation('me.relex:subsampling-scale-image-view:3.10.1')
implementation('me.relex:largeimage-core:2.0.0')
implementation('me.relex:largeimage-coil:2.0.0')
```

**Dependency notes:**

`subsampling-scale-image-view` can also be replaced with the upstream `com.davemorrissey.labs:subsampling-scale-image-view-androidx:3.10.0`

### XML

Each adapter module provides its own `LargeDraweeView` — the class name is the same, only the package differs:

```xml
<me.relex.largeimage.fresco.LargeDraweeView
    android:id="@+id/image_view"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    app:show_loading="true"
    app:loading_view_provider=".loading.ImageLoadingViewProvider"
    app:enable_pull_down_gesture="true"
    app:exit_duration="300"
    app:long_image_animation="true" />
```

The Coil adapter corresponds to `me.relex.largeimage.coil.LargeDraweeView`; the attributes below are shared.

| LargeDraweeView          | Description                                                              |
| :----------------------- | :----------------------------------------------------------------------- |
| show_loading             | Default True                                                             |
| loading_view_provider    | Custom LoadingViewProvider class                                         |
| enable_pull_down_gesture | Enable pull-down gesture, default False                                  |
| enter_duration           | Hero enter animation duration, default 300                               |
| exit_duration            | Exit duration including pull-down exit, double-tap reset and image reset, default 300 |
| long_image_ratio         | Ratio for long images, default 2.5                                       |
| long_image_min_width     | Minimum width for long images, default 400                               |
| long_image_animation     | Initial animation display for long images, default False                 |

### Code

LargeDraweeView loads images using the `LargeImageInfo` data object. `LargeImageInfo.Builder` provides a cleaner way to configure it:

```kotlin
val info = LargeImageInfo.Builder().apply {
    lowImageUrl(lowUrl)
    imageUrl(heightUrl)
}.build()

largeDraweeView.load(info)
```

| Builder method                        | Description                                                                     |
| :------------------------------------ | :------------------------------------------------------------------------------ |
| imageUrl(url) / imageUri(uri)         | Large image url                                                                 |
| lowImageUrl(url) / lowImageUri(uri)   | Low-resolution image url (optional)                                             |
| imageSize(width, height)              | Original image dimensions, for the hero animation (optional)                    |
| sharedTransitionRect(rect)            | Thumbnail rect on screen, for the hero animation (optional)                     |
| sharedTransitionView(view)            | Pass the thumbnail view; its screen position is captured and the corner radius auto-detected when unset (optional) |
| cornerRadius(px)                      | Thumbnail corner radius in px, for the hero animation (optional)                |

### Compose

`me.relex:largeimage-compose` provides a `LargeImageInfo.Builder.sharedTransitionCoordinates(coordinates, radius)` extension that captures a composable's screen coordinates for the hero animation; the corner radius must be passed in px explicitly. See the source comments in `LargeImageInfoExt` for full usage.

```groovy
implementation('me.relex:largeimage-compose:2.0.0')
```

### Hero animations

Start the hero enter/exit transitions in the viewer page:

```kotlin
// Viewer activity
binding.imageView.load(info)
if (savedInstanceState == null) {
    binding.imageView.startEnterTransition(info)
}

// Exit: back press, single tap or pull-down confirm
binding.imageView.startExitTransition(info) { finish() }
```

| API                                         | Description                                                                                                                                            |
| :------------------------------------------ | :----------------------------------------------------------------------------------------------------------------------------------------------------- |
| startEnterTransition(info)                  | Zooms in from the thumbnail rect. Waits for the first layout if not laid out; no-op when `sharedTransitionRect` is empty.                               |
| startExitTransition(info) { }               | Exit animation. Works from the zoomed or dragged state — the image flies straight back to the thumbnail, no `reset()` needed.                            |
| cancelTransition() / isTransitionRunning    | Cancel / query a running transition.                                                                                                                   |
| setTransitionInterpolatorProvider(provider) | Custom enter/exit interpolators.                                                                                                                       |

See [FrescoLargePhotoActivity](app/src/main/java/me/relex/sample/largeimage/hero/FrescoLargePhotoActivity.kt) and [FrescoLargeGalleryActivity](app/src/main/java/me/relex/sample/largeimage/hero/FrescoLargeGalleryActivity.kt) for full examples.
