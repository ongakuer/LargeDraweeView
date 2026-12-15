package me.relex.largeimage.fresco

import android.content.Context
import android.net.Uri
import com.facebook.binaryresource.FileBinaryResource
import com.facebook.cache.common.CacheKey
import com.facebook.cache.common.CacheKeyUtil
import com.facebook.common.memory.PooledByteBuffer
import com.facebook.common.memory.PooledByteBufferInputStream
import com.facebook.common.references.CloseableReference
import com.facebook.datasource.BaseDataSubscriber
import com.facebook.datasource.DataSource
import com.facebook.datasource.SimpleDataSource
import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.imagepipeline.core.ImagePipelineFactory
import com.facebook.imagepipeline.request.ImageRequest
import me.relex.largeimage.core.CoreImageUtil
import me.relex.largeimage.core.ImageFormatSniffer
import me.relex.largeimage.core.LargeImageFormat
import java.io.File
import java.io.FileOutputStream
import java.lang.Exception
import java.util.concurrent.Executor

internal object FrescoInternalUtil {

    fun getResourceId(key: CacheKey): String = CacheKeyUtil.getFirstResourceId(key)

    fun getCacheKey(request: ImageRequest): CacheKey = Fresco.getImagePipeline().cacheKeyFactory.getEncodedCacheKey(
        request, null
    )

    fun getLocalCacheFile(cacheKey: CacheKey, request: ImageRequest): File? {
        var cacheFile = request.getSourceFile()
        val mainFileCache = ImagePipelineFactory.getInstance().diskCachesStoreSupplier.get().mainFileCache
        val resource = mainFileCache.getResource(cacheKey)
        if (mainFileCache.hasKey(cacheKey) && resource is FileBinaryResource) {
            cacheFile = resource.file
        }
        return cacheFile
    }

    fun fetchLocalFileInfo(
        localFile: File, executor: Executor
    ): DataSource<Pair<File, LargeImageFormat>> {
        val dataSource = SimpleDataSource.create<Pair<File, LargeImageFormat>>()
        executor.execute {
            dataSource.setResult(
                Pair(localFile, ImageFormatSniffer.detect(localFile))
            )
        }
        return dataSource
    }

    fun fetchLocalUriInfo(
        context: Context, uri: Uri, executor: Executor
    ): DataSource<Pair<Uri, LargeImageFormat>> {
        val dataSource = SimpleDataSource.create<Pair<Uri, LargeImageFormat>>()
        executor.execute {
            try {
                val imageFormat = context.contentResolver.openInputStream(uri)?.use {
                    ImageFormatSniffer.detect(it)
                }
                checkNotNull(imageFormat)
                dataSource.setResult(Pair(uri, imageFormat))
            } catch (e: Exception) {
                dataSource.setFailure(e)
            }
        }
        return dataSource
    }

    fun fetchLocalResourceInfo(uri: Uri): DataSource<Pair<Uri, LargeImageFormat>> =
        SimpleDataSource.create<Pair<Uri, LargeImageFormat>>().apply {
            setResult(Pair(uri, LargeImageFormat.UNKNOWN))
        }

    fun fetchLocalAssetInfo(
        context: Context, uri: Uri, executor: Executor
    ): DataSource<Pair<Uri, LargeImageFormat>> {
        val dataSource = SimpleDataSource.create<Pair<Uri, LargeImageFormat>>()
        executor.execute {
            try {
                val imageFormat = context.assets.open(CoreImageUtil.getAssetNameFromUri(uri)).use {
                    ImageFormatSniffer.detect(it)
                }
                dataSource.setResult(Pair(uri, imageFormat))
            } catch (e: Exception) {
                dataSource.setFailure(e)
            }
        }

        return dataSource
    }

    fun fetchNetworkCacheFileInfo(
        localFile: File, tempDirectory: File?, tempFileId: String?, executor: Executor
    ): DataSource<Pair<File, LargeImageFormat>> {
        val dataSource = SimpleDataSource.create<Pair<File, LargeImageFormat>>()
        executor.execute {
            // clean temp file
            if (!tempFileId.isNullOrEmpty() && tempDirectory != null && tempDirectory.exists()) {
                CoreImageUtil.deleteFile(File(tempDirectory, tempFileId))
            }
            dataSource.setResult(
                Pair(localFile, ImageFormatSniffer.detect(localFile))
            )
        }
        return dataSource
    }

    fun fetchNetworkFileInfo(
        imageRequest: ImageRequest, tempDirectory: File, tempFileId: String, executor: Executor
    ): DataSource<Pair<File, LargeImageFormat>> {
        val finalDataSource = SimpleDataSource.create<Pair<File, LargeImageFormat>>()
        val source = ImagePipelineFactory.getInstance().getImagePipeline()
            .fetchEncodedImage(imageRequest, null)
        source.subscribe(object : BaseDataSubscriber<CloseableReference<PooledByteBuffer>>() {
            override fun onNewResultImpl(dataSource: DataSource<CloseableReference<PooledByteBuffer>>) {
                if (!dataSource.isFinished) {
                    if (finalDataSource.isClosed) {
                        dataSource.close()
                    }
                    return
                }

                val buffer = dataSource.getResult()?.get() ?: return
                val tempFile = File(tempDirectory, tempFileId)
                try {
                    PooledByteBufferInputStream(buffer).use { inputStream ->
                        FileOutputStream(tempFile).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    finalDataSource.setProgress(1f)
                    finalDataSource.setResult(
                        Pair(tempFile, ImageFormatSniffer.detect(tempFile))
                    )
                } catch (e: Exception) {
                    CoreImageUtil.deleteFile(tempFile)
                    finalDataSource.setFailure(e)
                }
            }

            override fun onFailureImpl(
                dataSource: DataSource<CloseableReference<PooledByteBuffer>>
            ) {
                val throwable = dataSource.failureCause
                if (throwable != null) {
                    throwable.printStackTrace()
                    finalDataSource.setFailure(throwable)
                }
            }

            override fun onProgressUpdate(dataSource: DataSource<CloseableReference<PooledByteBuffer>>) {
                if (!dataSource.isFinished) {
                    finalDataSource.setProgress(dataSource.progress * 0.98f)
                }
            }
        }, executor)

        return finalDataSource
    }
}
