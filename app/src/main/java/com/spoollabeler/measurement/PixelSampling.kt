package com.spoollabeler.measurement

import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PixelImage(val width: Int, val height: Int, val pixels: IntArray) {
    init { require(width >= 32 && height >= 32 && width.toLong() * height == pixels.size.toLong()) }
    fun index(point: ImagePoint): Int = (point.vertical * (height - 1)).roundToInt() * width + (point.horizontal * (width - 1)).roundToInt()
}

data class PixelSample(
    val rgb: Rgb,
    val sampledPixels: Int,
    val retainedPixels: Int,
    val brightnessSpread: Double,
    val clippedFraction: Double,
    val regionDisagreement: Double = 0.0,
    val comparedRegions: Int = 0,
)

object PixelSampling {
    const val PATCH_WIDTH = 0.075
    const val PATCH_HEIGHT = 0.10
    fun patch(image: PixelImage, projection: CardProjection, reference: ReferencePatch): PixelSample =
        sample(image, 17) { horizontal, vertical ->
            projection.map(reference.center.horizontal + (horizontal - 0.5) * PATCH_WIDTH, reference.center.vertical + (vertical - 0.5) * PATCH_HEIGHT)
        }

    fun filament(image: PixelImage, box: SampleBox): PixelSample {
        fun point(horizontal: Double, vertical: Double) = ImagePoint(
            box.start.horizontal + horizontal * (box.end.horizontal - box.start.horizontal),
            box.start.vertical + vertical * (box.end.vertical - box.start.vertical),
        )
        val overall = sample(image, 41, ::point)
        val regions = (0 until 3).flatMap { row ->
            (0 until 3).mapNotNull { column ->
                runCatching {
                    sample(image, 13) { horizontal, vertical -> point((column + horizontal) / 3, (row + vertical) / 3) }.rgb
                }.getOrNull()
            }
        }
        val differences = regions.map { region ->
            sqrt(region.channels().zip(overall.rgb.channels()).sumOf { (local, global) -> (local - global) * (local - global) })
        }.sorted()
        return overall.copy(
            regionDisagreement = if (differences.isEmpty()) 0.0 else quantile(differences, 0.80),
            comparedRegions = regions.size,
        )
    }

    private fun sample(image: PixelImage, grid: Int, map: (Double, Double) -> ImagePoint): PixelSample {
        val indices = buildSet {
            repeat(grid) { row -> repeat(grid) { column ->
                add(image.index(map(column.toDouble() / (grid - 1), row.toDouble() / (grid - 1))))
            } }
        }
        require(indices.size >= 32) { "The selected area has too few distinct pixels." }
        val colors = indices.map { Rgb.fromPixel(image.pixels[it]) }
        val brightness = colors.map { it.luminance }.sorted()
        val lower = quantile(brightness, 0.10)
        val upper = quantile(brightness, 0.80)
        val retained = colors.filter { it.luminance in lower..upper }
        require(retained.size >= 16) { "Too few pixels remain after removing highlights and shadows." }
        fun median(channel: (Rgb) -> Double): Double = quantile(retained.map(channel).sorted(), 0.5)
        val clipped = colors.count { color -> color.channels().all { it >= 254.0 / 255 } || color.channels().all { it <= 1.0 / 255 } }
        return PixelSample(
            Rgb(median { it.red }, median { it.green }, median { it.blue }),
            colors.size, retained.size, quantile(brightness, 0.90) - lower, clipped.toDouble() / colors.size,
        )
    }

    fun quantile(sorted: List<Double>, fraction: Double): Double {
        require(sorted.isNotEmpty() && fraction in 0.0..1.0)
        val position = (sorted.size - 1) * fraction
        val lower = position.toInt()
        val upper = (lower + 1).coerceAtMost(sorted.lastIndex)
        return sorted[lower] + (sorted[upper] - sorted[lower]) * (position - lower)
    }
}
