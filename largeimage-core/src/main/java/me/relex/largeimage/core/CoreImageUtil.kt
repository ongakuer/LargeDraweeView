package me.relex.largeimage.core

import android.content.Context
import android.net.Uri
import com.davemorrissey.labs.subscaleview.ImageSource
import java.io.File

object CoreImageUtil {

    private const val NETWORK_CACHE_DIRECTORY_NAME = "large_image_cache"
    private const val ANDROID_ASSET_PATH = "/android_asset/"

    fun isLocalResourceUri(uri: Uri): Boolean = "res".equals(uri.scheme, true)

    fun isLocalAssetUri(uri: Uri): Boolean =
        "asset".equals(uri.scheme, true) ||
            ("file".equals(uri.scheme, true) && (uri.path ?: "").startsWith(ANDROID_ASSET_PATH))

    fun getAssetNameFromUri(uri: Uri): String {
        val path = uri.path.orEmpty()
        return if (path.startsWith(ANDROID_ASSET_PATH)) {
            path.removePrefix(ANDROID_ASSET_PATH).removePrefix("/")
        } else {
            path.removePrefix("/")
        }
    }

    fun getResourceIdFromUri(uri: Uri): Int = uri.path?.substring(1)?.toIntOrNull() ?: 0

    fun toImageSource(uri: Uri): ImageSource = when {
        isLocalResourceUri(uri) -> ImageSource.resource(getResourceIdFromUri(uri))
        isLocalAssetUri(uri) -> ImageSource.asset(getAssetNameFromUri(uri))
        else -> ImageSource.uri(uri)
    }

    fun getDefaultTempDirectory(context: Context): File {
        val appCacheDir = context.externalCacheDir ?: context.cacheDir
        val tempDirectory = File(appCacheDir, NETWORK_CACHE_DIRECTORY_NAME)
        if (!tempDirectory.exists()) {
            tempDirectory.mkdirs()
            val noMediaFile = File(tempDirectory, ".nomedia")
            if (!noMediaFile.exists()) {
                runCatching { noMediaFile.createNewFile() }
            }
        }
        return tempDirectory
    }

    fun deleteFile(file: File) = runCatching {
        if (file.exists()) {
            file.delete()
        }
    }
}
