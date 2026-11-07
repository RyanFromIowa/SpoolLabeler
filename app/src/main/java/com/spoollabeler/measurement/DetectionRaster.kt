package com.spoollabeler.measurement

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class DetectionRaster(image: PixelImage, longest: Int) {
    private val ratio = min(1.0, longest.toDouble() / max(image.width, image.height))
    val width = (image.width * ratio).roundToInt()
    val height = (image.height * ratio).roundToInt()
    val colors = Array(width * height) { index ->
        val column = index % width
        val row = index / width
        val sourceColumn = (column.toDouble() / (width - 1) * (image.width - 1)).roundToInt()
        val sourceRow = (row.toDouble() / (height - 1) * (image.height - 1)).roundToInt()
        Rgb.fromPixel(image.pixels[sourceRow * image.width + sourceColumn])
    }
    val brightness = DoubleArray(colors.size) { colors[it].luminance }
    fun color(point: ImagePoint): Rgb = colors[(point.vertical * (height - 1)).roundToInt() * width + (point.horizontal * (width - 1)).roundToInt()]
    fun point(column: Int, row: Int) = ImagePoint(column.toDouble() / (width - 1), row.toDouble() / (height - 1))
}

internal fun Rgb.saturation(): Double {
    val maximum = max(red, max(green, blue))
    return if (maximum <= 0.001) 0.0 else (maximum - min(red, min(green, blue))) / maximum
}

internal fun Rgb.hue(): Double {
    val maximum = max(red, max(green, blue))
    val range = maximum - min(red, min(green, blue))
    if (range < 0.001) return 0.0
    val sector = when (maximum) {
        red -> (green - blue) / range
        green -> (blue - red) / range + 2
        else -> (red - green) / range + 4
    }
    return ((sector * 60) % 360 + 360) % 360
}

internal fun hueDistance(first: Double, second: Double): Double = abs(first - second).let { min(it, 360 - it) }
