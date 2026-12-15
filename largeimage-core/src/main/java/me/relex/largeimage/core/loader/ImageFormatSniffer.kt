package me.relex.largeimage.core.loader

import java.io.File
import java.io.InputStream

object ImageFormatSniffer {

    private const val HEADER_SIZE = 32

    fun detect(file: File): LargeImageFormat = file.inputStream().use { detect(it) }

    fun detect(stream: InputStream): LargeImageFormat {
        val header = ByteArray(HEADER_SIZE)
        var read = 0
        while (read < header.size) {
            val count = stream.read(header, read, header.size - read)
            if (count < 0) {
                break
            }
            read += count
        }
        return detect(header, read)
    }

    fun detect(header: ByteArray, size: Int): LargeImageFormat {
        if (size >= 6 && isAscii(header, 0, "GIF8")) {
            return LargeImageFormat.GIF
        }
        if (size >= 3 && isJpeg(header)) {
            return LargeImageFormat.STATIC
        }
        if (size >= 8 && isPng(header)) {
            return LargeImageFormat.STATIC
        }
        if (size >= 21 && isAscii(header, 0, "RIFF") && isAscii(header, 8, "WEBP")) {
            return if (isAscii(header, 12, "VP8X") && (header[20].toInt() and 0x02) != 0) {
                LargeImageFormat.ANIMATED_WEBP
            } else {
                LargeImageFormat.STATIC
            }
        }
        return LargeImageFormat.UNKNOWN
    }

    private fun isJpeg(header: ByteArray): Boolean =
        (header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xFF) == 0xD8 &&
            (header[2].toInt() and 0xFF) == 0xFF

    private fun isPng(header: ByteArray): Boolean =
        (header[0].toInt() and 0xFF) == 0x89 && header[1] == 'P'.code.toByte() &&
            header[2] == 'N'.code.toByte() && header[3] == 'G'.code.toByte()

    private fun isAscii(header: ByteArray, offset: Int, text: String): Boolean {
        if (header.size - offset < text.length) {
            return false
        }
        for (i in text.indices) {
            if (header[offset + i] != text[i].code.toByte()) {
                return false
            }
        }
        return true
    }
}
