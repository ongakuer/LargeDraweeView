package me.relex.largeimage.core

enum class LargeImageFormat {
    UNKNOWN,
    STATIC,
    GIF,
    ANIMATED_WEBP;

    val isAnimated: Boolean
        get() = this == GIF || this == ANIMATED_WEBP
}
