# LargeDraweeView

[![Maven Central Version](https://img.shields.io/maven-central/v/me.relex/largeimage-core)](https://central.sonatype.com/artifact/me.relex/largeimage-core)

## 预览

| Hero 动画效果                                                                                          | 长图显示                                                                                          |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------- |
| ![img](https://raw.githubusercontent.com/ongakuer/LargeDraweeView/main/screenshot/hero-animations.gif) | ![img](https://raw.githubusercontent.com/ongakuer/LargeDraweeView/main/screenshot/long-image.gif) |

## [English](README.md) | 中文

多年前我写过一个 [PhotoDraweeView](https://github.com/ongakuer/PhotoDraweeView) 项目，但并没有投入到生产环境中，更像一个学习手势缩放的 Demo。

因为大部分情况下 App 会使用云存储（OSS）来加载远程图片，通常在信息流中使用 OSS 处理过的小图，点击图片后再加载原图查看。这样才是合理的使用网络资源和手机内存。

[SubscaleView](https://github.com/davemorrissey/subsampling-scale-image-view) 在图片缩放和 BitmapRegionDecoder 方面足够优秀，只需要处理好图片库缓存使用和整合的交互体验即可。

实际上 LargeDraweeView 已经在我们 App 中使用了很多年，基本上与微信，微博等图片查看的交互体验很相似

-   Hero 动画已内置于 LargeDraweeView，按图片矩形插值实现进入/退出（见下文）。

-   长图自适应处理，满足条件时会计算缩放，让图片默认从上到下滚动查看

-   支持自定义的 LoadingViewProvider

-   支持自定义处理缩放 ScaleValueHook

-   额外的下拉手势退出

因为在内部很早就使用，早期需要用“魔法”处理沉浸式状态栏/导航栏，后退返回监听等。 不过随着后来 `WindowInsetsControllerCompat`， `OnBackPressedDispatcher` 出现，这个控件也就逐渐通用了起来。

后来索性用 Kotlin 重写并开源了出来。2.0.0 起拆分为 `largeimage-core` 与图片库适配层，同时支持 Fresco 和 Coil3，并提供可选的 Compose 扩展。

## 原理

LargeDraweeView 内部原理很简单，只是 3 个 View 的包装

上层：LoadingView

中层：小图预览 view，用于小图占位展示和动图支持

下层：SubscaleView，即 `subsampling-scale-image-view`

加载网络图片时，先显示 LoadingView 和小图预览。适配层的 LargeImageLoader 负责查询文件缓存和下载，完成后把 File 交给 SubscaleView 渲染，并隐藏 LoadingView 和小图预览。

Hero 过渡由一个 `ValueAnimator` 驱动。

## 使用

### 依赖

2.0.0 起拆分为 core + 图片库适配模块，按 App 使用的图片库二选一；图片库本体由 App 自行声明。

**Fresco 适配：**

```groovy
implementation('com.facebook.fresco:fresco:3.10.0')
implementation('com.facebook.fresco:animated-gif:3.10.0') // 可选，GIF 播放
implementation('me.relex:subsampling-scale-image-view:3.10.1')
implementation('me.relex:largeimage-core:2.0.0')
implementation('me.relex:largeimage-fresco:2.0.0')
```

**Coil 适配：**

```groovy
implementation('io.coil-kt.coil3:coil:3.7.0')
implementation('io.coil-kt.coil3:coil-gif:3.7.0') // 可选，GIF 播放
implementation('io.coil-kt.coil3:coil-network-okhttp:3.7.0')
implementation('me.relex:subsampling-scale-image-view:3.10.1')
implementation('me.relex:largeimage-core:2.0.0')
implementation('me.relex:largeimage-coil:2.0.0')
```

**依赖说明：**

`subsampling-scale-image-view` 也可换用原版 `com.davemorrissey.labs:subsampling-scale-image-view-androidx:3.10.0`

### XML

两个适配模块各提供一个 `LargeDraweeView`，类名相同、包名不同：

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

Coil 适配对应 `me.relex.largeimage.coil.LargeDraweeView`，以下属性通用。

| LargeDraweeView          | 说明                                       |
| :----------------------- | :----------------------------------------- |
| show_loading             | 默认 True                                  |
| loading_view_provider    | 自定义 LoadingView 提供类                  |
| enable_pull_down_gesture | 开启下拉手势，默认 False                   |
| enter_duration           | Hero 进入动画时长，默认 300                |
| exit_duration            | 退出时长，包含下拉退出，双击还原，图片重置，默认 300  |
| long_image_ratio         | 长图判断比例，默认 2.5                     |
| long_image_min_width     | 长图判断最小宽度，默认 400                 |
| long_image_animation     | 长图的初始显示动画，默认 False             |

### Code

LargeDraweeView 使用 LargeImageInfo 数据对象进行加载。使用 LargeImageInfo.Builder 能更好的封装数据

```kotlin
val info = LargeImageInfo.Builder().apply {
    lowImageUrl(lowUrl)
    imageUrl(heightUrl)
}.build()

largeDraweeView.load(info)
```

| Builder 方法                          | 说明                                                           |
| :------------------------------------ | :------------------------------------------------------------- |
| imageUrl(url) / imageUri(uri)         | 大图地址                                                       |
| lowImageUrl(url) / lowImageUri(uri)   | 小图地址（可选）                                               |
| imageSize(width, height)              | 原图宽高，配合 Hero 过渡（可选）                               |
| sharedTransitionRect(rect)            | 缩略图在屏幕上的位置，配合 Hero 过渡（可选）                   |
| sharedTransitionView(view)            | 传入缩略图 view，自动采集屏幕位置，圆角未设置时自动探测（可选） |
| cornerRadius(px)                      | 缩略图圆角半径（px），配合 Hero 过渡（可选）                   |

### Compose

`me.relex:largeimage-compose` 提供 `LargeImageInfo.Builder.sharedTransitionCoordinates(coordinates, radius)` 扩展，捕获 Composable 的屏幕坐标作为 Hero 动画使用，圆角需显式传入 px 值，完整用法见 `LargeImageInfoExt` 的源码注释。

```groovy
implementation('me.relex:largeimage-compose:2.0.0')
```

### Hero 动画

Hero 过渡在查看页启动进入/退出：

```kotlin
// 查看页 Activity
binding.imageView.load(info)
if (savedInstanceState == null) {
    binding.imageView.startEnterTransition(info)
}

// 退出：返回键、单击或下拉手势确认
binding.imageView.startExitTransition(info) { finish() }
```

| API                                         | 说明                                                                                                              |
| :------------------------------------------ | :---------------------------------------------------------------------------------------------------------------- |
| startEnterTransition(info)                  | 从缩略图位置放大进入，未布局时等首次布局，`sharedTransitionRect` 为空时无动画。                                    |
| startExitTransition(info) { }               | 退出动画。放大态、下拉拖拽态可直接飞回缩略图，不需要先 `reset()`。                                                  |
| cancelTransition() / isTransitionRunning    | 取消 / 查询进行中的过渡动画。                                                                                     |
| setTransitionInterpolatorProvider(provider) | 自定义进入/退出插值器。                                                                                           |

完整用法参考 [FrescoLargePhotoActivity](app/src/main/java/me/relex/sample/largeimage/hero/FrescoLargePhotoActivity.kt) 和 [FrescoLargeGalleryActivity](app/src/main/java/me/relex/sample/largeimage/hero/FrescoLargeGalleryActivity.kt)。
