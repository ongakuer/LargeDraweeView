package me.relex.largeimage.core.loader

import android.content.Context
import android.net.Uri

interface LargeImageLoader {

    fun load(context: Context, imageUri: Uri, callback: LoaderCallback)

    fun cancel()
}
