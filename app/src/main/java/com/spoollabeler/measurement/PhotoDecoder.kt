package com.spoollabeler.measurement

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import java.io.File
import kotlin.math.roundToInt

data class DecodedPhoto(val bitmap: Bitmap, val image: PixelImage)

object PhotoDecoder {
    fun decode(file: File): DecodedPhoto {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            require(info.size.width.toLong() * info.size.height <= 80_000_000) { "This image is too large. Choose a normal phone photograph." }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 1600) {
                val ratio = 1600.0 / longest
                decoder.setTargetSize((info.size.width * ratio).roundToInt().coerceAtLeast(1), (info.size.height * ratio).roundToInt().coerceAtLeast(1))
            }
        }
        try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return DecodedPhoto(bitmap, PixelImage(bitmap.width, bitmap.height, pixels))
        } catch (failure: Exception) {
            bitmap.recycle()
            throw failure
        }
    }
}
