package me.relex.largeimage.core.loader

import android.net.Uri

interface LoaderCallback {
    fun onLoaderStart() = Unit

    fun onLoaderProgress(progress: Int) = Unit

    fun onLoaderSuccess(localUri: Uri, format: LargeImageFormat) = Unit

    fun onLoaderFailure(error: Throwable?) = Unit

    fun onLoaderFinish() = Unit
}
