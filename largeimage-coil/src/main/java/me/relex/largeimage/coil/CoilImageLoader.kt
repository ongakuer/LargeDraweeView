package me.relex.largeimage.coil

import android.content.Context
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.BlackholeDecoder
import coil3.disk.DiskCache
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.relex.largeimage.core.CoreImageUtil
import me.relex.largeimage.core.loader.ImageFormatSniffer
import me.relex.largeimage.core.loader.LargeImageLoader
import me.relex.largeimage.core.loader.LargeImageFormat
import me.relex.largeimage.core.loader.LoaderCallback
import java.io.File
import java.io.IOException

class CoilImageLoader : LargeImageLoader {

    private val _scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var _job: Job? = null
    private var _snapshot: DiskCache.Snapshot? = null
    private var _imageLoader: coil3.ImageLoader? = null

    fun setImageLoader(imageLoader: coil3.ImageLoader) {
        _imageLoader = imageLoader
    }

    fun resolveImageLoader(context: Context): coil3.ImageLoader = _imageLoader
        ?: SingletonImageLoader.get(context)

    override fun load(context: Context, imageUri: Uri, callback: LoaderCallback) {
        cancel()
        callback.onLoaderStart()
        val loader = resolveImageLoader(context)
        _job = _scope.launch {
            var pendingSnapshot: DiskCache.Snapshot? = null
            try {
                val localResult = withContext(Dispatchers.IO) {
                    when (imageUri.scheme?.lowercase()) {
                        "http", "https" -> {
                            val snapshot = openNetworkSnapshot(context, loader, imageUri)
                            pendingSnapshot = snapshot
                            val file = File(snapshot.data.toString())
                            Uri.fromFile(file) to ImageFormatSniffer.detect(file)
                        }

                        "file" -> {
                            if (CoreImageUtil.isLocalAssetUri(imageUri)) {
                                imageUri to context.assets
                                    .open(CoreImageUtil.getAssetNameFromUri(imageUri))
                                    .use { ImageFormatSniffer.detect(it) }
                            } else {
                                imageUri to ImageFormatSniffer.detect(File(checkNotNull(imageUri.path)))
                            }
                        }

                        "content" -> {
                            val stream = context.contentResolver.openInputStream(imageUri)
                                ?: throw IOException("Failed to open input stream : $imageUri")
                            imageUri to stream.use { ImageFormatSniffer.detect(it) }
                        }

                        "res" -> imageUri to LargeImageFormat.UNKNOWN
                        else -> throw IllegalStateException("Unsupported uri scheme : $imageUri")
                    }
                }
                _snapshot?.close()
                _snapshot = pendingSnapshot
                pendingSnapshot = null
                callback.onLoaderSuccess(localResult.first, localResult.second)
                callback.onLoaderFinish()
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                callback.onLoaderFailure(t)
                callback.onLoaderFinish()
            } finally {
                pendingSnapshot?.close()
            }
        }
    }

    override fun cancel() {
        _job?.cancel()
        _job = null
        _snapshot?.close()
        _snapshot = null
    }

    @OptIn(ExperimentalCoilApi::class)
    private suspend fun openNetworkSnapshot(
        context: Context, loader: coil3.ImageLoader, uri: Uri
    ): DiskCache.Snapshot {
        val request = ImageRequest.Builder(context).data(uri)
            .decoderFactory(BlackholeDecoder.Factory()).memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = loader.execute(request)
        if (result !is SuccessResult) {
            throw (result as? ErrorResult)?.throwable
                ?: IllegalStateException("Failed to download image : $uri")
        }
        val diskCache = loader.diskCache
            ?: throw IllegalStateException("Disk cache is not configured : $uri")
        return diskCache.openSnapshot(uri.toString())
            ?: throw IllegalStateException("Disk cache snapshot not found : $uri")
    }
}
