package me.relex.largeimage.core

import android.content.Context
import android.net.Uri

interface ImageLoader {

    fun load(context: Context, imageUri: Uri, callback: LoaderCallback)

    fun cancel()
}
