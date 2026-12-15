package me.relex.largeimage.fresco

import android.content.Context
import android.net.Uri
import androidx.core.net.toFile
import com.facebook.common.executors.UiThreadImmediateExecutorService
import com.facebook.datasource.BaseDataSubscriber
import com.facebook.datasource.DataSource
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.imagepipeline.common.SourceUriType
import com.facebook.imagepipeline.request.ImageRequest
import me.relex.largeimage.core.CoreImageUtil
import me.relex.largeimage.core.loader.LargeImageFormat
import me.relex.largeimage.core.loader.LargeImageLoader
import me.relex.largeimage.core.loader.LoaderCallback
import java.io.File
import java.util.concurrent.Executor

class FrescoImageLoader : LargeImageLoader {

    private var _currentDataSource: DataSource<*>? = null
    private var _tempFileDirectory: File? = null

    override fun cancel() {
        _currentDataSource?.close()
    }

    override fun load(context: Context, imageUri: Uri, callback: LoaderCallback) {
        val imageRequest = ImageRequest.fromUri(imageUri)
        if (imageRequest == null) {
            callback.onLoaderFailure(IllegalStateException("Invalid image uri : $imageUri"))
            callback.onLoaderFinish()
            return
        }
        loadImage(context, imageRequest, callback)
    }

    fun loadImage(context: Context, imageRequest: ImageRequest, loaderCallback: LoaderCallback) {
        cancel()

        val uriType = imageRequest.sourceUriType
        val dataSource = when (uriType) {
            SourceUriType.SOURCE_TYPE_LOCAL_FILE, //
            SourceUriType.SOURCE_TYPE_LOCAL_VIDEO_FILE, //
            SourceUriType.SOURCE_TYPE_LOCAL_IMAGE_FILE -> {
                loaderCallback.onLoaderStart()
                FrescoInternalUtil.fetchLocalFileInfo(imageRequest.sourceUri.toFile(), ioExecutor)
                    .apply {
                        subscribe(
                            ImageFileSubscriber(loaderCallback),
                            UiThreadImmediateExecutorService.getInstance()
                        )
                    }
            }

            SourceUriType.SOURCE_TYPE_LOCAL_CONTENT,  //
            SourceUriType.SOURCE_TYPE_QUALIFIED_RESOURCE -> {
                loaderCallback.onLoaderStart()
                FrescoInternalUtil.fetchLocalUriInfo(context, imageRequest.sourceUri, ioExecutor)
                    .apply {
                        subscribe(
                            ImageUriSubscriber(loaderCallback),
                            UiThreadImmediateExecutorService.getInstance()
                        )
                    }
            }

            SourceUriType.SOURCE_TYPE_LOCAL_RESOURCE -> {
                loaderCallback.onLoaderStart()
                FrescoInternalUtil.fetchLocalResourceInfo(imageRequest.sourceUri).apply {
                    subscribe(
                        ImageUriSubscriber(loaderCallback),
                        UiThreadImmediateExecutorService.getInstance()
                    )
                }
            }

            SourceUriType.SOURCE_TYPE_LOCAL_ASSET -> {
                loaderCallback.onLoaderStart()
                FrescoInternalUtil.fetchLocalAssetInfo(
                    context, imageRequest.sourceUri, ioExecutor
                ).apply {
                    subscribe(
                        ImageUriSubscriber(loaderCallback),
                        UiThreadImmediateExecutorService.getInstance()
                    )
                }
            }

            SourceUriType.SOURCE_TYPE_NETWORK -> {
                loaderCallback.onLoaderStart()
                var cacheDirectory = _tempFileDirectory
                if (cacheDirectory == null || !cacheDirectory.exists()) {
                    cacheDirectory = CoreImageUtil.getDefaultTempDirectory(context)
                    _tempFileDirectory = cacheDirectory
                }
                val cacheKey = FrescoInternalUtil.getCacheKey(imageRequest)
                val resourceId = FrescoInternalUtil.getResourceId(cacheKey)
                val localCacheFile = FrescoInternalUtil.getLocalCacheFile(cacheKey, imageRequest)

                if (localCacheFile != null && localCacheFile.exists()) {
                    FrescoInternalUtil.fetchNetworkCacheFileInfo(
                        localCacheFile, cacheDirectory, resourceId, ioExecutor
                    ).apply {
                        subscribe(
                            ImageFileSubscriber(loaderCallback),
                            UiThreadImmediateExecutorService.getInstance()
                        )
                    }
                } else {
                    FrescoInternalUtil.fetchNetworkFileInfo(
                        imageRequest, cacheDirectory, resourceId, ioWriteExecutor
                    ).apply {
                        subscribe(
                            ImageFileSubscriber(loaderCallback),
                            UiThreadImmediateExecutorService.getInstance()
                        )
                    }
                }
            }

            else -> {
                loaderCallback.onLoaderFailure(
                    IllegalStateException(
                        "Unsupported uri scheme : " + imageRequest.sourceUri
                    )
                )
                loaderCallback.onLoaderFinish()
                return
            }
        }
        _currentDataSource = dataSource
    }

    private abstract class BaseImageInfoSubscriber<T>(
        val loaderCallback: LoaderCallback
    ) : BaseDataSubscriber<Pair<T, LargeImageFormat>>() {
        private var _currentProgress: Int = 0

        override fun onProgressUpdate(dataSource: DataSource<Pair<T, LargeImageFormat>>) {
            val progress = (dataSource.progress * 100).toInt()
            if (_currentProgress != progress) {
                _currentProgress = progress
                loaderCallback.onLoaderProgress(progress)
            }
        }

        override fun onFailureImpl(dataSource: DataSource<Pair<T, LargeImageFormat>>) {
            loaderCallback.onLoaderFailure(dataSource.failureCause)
            loaderCallback.onLoaderFinish()
        }
    }

    private class ImageFileSubscriber(loaderCallback: LoaderCallback) :
        BaseImageInfoSubscriber<File>(loaderCallback) {
        override fun onNewResultImpl(dataSource: DataSource<Pair<File, LargeImageFormat>>) {
            if (!dataSource.isFinished) return
            val result = dataSource.getResult() ?: return
            loaderCallback.onLoaderSuccess(Uri.fromFile(result.first), result.second)
            loaderCallback.onLoaderFinish()
        }
    }

    private class ImageUriSubscriber(loaderCallback: LoaderCallback) :
        BaseImageInfoSubscriber<Uri>(loaderCallback) {
        override fun onNewResultImpl(dataSource: DataSource<Pair<Uri, LargeImageFormat>>) {
            if (!dataSource.isFinished) return
            val result = dataSource.getResult() ?: return
            loaderCallback.onLoaderSuccess(result.first, result.second)
            loaderCallback.onLoaderFinish()
        }
    }

    companion object {
        private val ioExecutor: Executor
            get() = Fresco.getImagePipeline().config.executorSupplier.forLocalStorageRead()

        private val ioWriteExecutor: Executor
            get() = Fresco.getImagePipeline().config.executorSupplier.forLocalStorageWrite()
    }
}
