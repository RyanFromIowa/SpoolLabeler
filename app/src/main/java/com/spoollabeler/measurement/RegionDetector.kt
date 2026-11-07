package com.spoollabeler.measurement

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class FilamentDetection(val sample: SampleBox, val textureScore: Double)

object FilamentDetector {
    fun detect(image: PixelImage, card: CardDetection, checkpoint: () -> Unit = {}): FilamentDetection? {
        val raster = DetectionRaster(image, 900)
        val cardRight = card.corners.maxOf { it.horizontal }
        val cardTop = card.corners.minOf { it.vertical }
        val cardBottom = card.corners.maxOf { it.vertical }
        val cardWidth = cardRight - card.corners.minOf { it.horizontal }
        val cardHeight = cardBottom - cardTop
        val windowWidth = max(24, (cardWidth * raster.width * 0.28).roundToInt())
        val windowHeight = max(22, (cardHeight * raster.height * 0.16).roundToInt())
        val firstColumn = ((cardRight + cardWidth * 0.12) * raster.width).roundToInt().coerceAtLeast(2)
        val lastColumn = raster.width - windowWidth - 3
        val firstRow = ((cardTop + cardHeight * 0.38) * raster.height).roundToInt().coerceAtLeast(2)
        val lastRow = min(raster.height - windowHeight - 3, ((cardBottom + cardHeight * 0.15) * raster.height).roundToInt() - windowHeight)
        if (firstColumn >= lastColumn || firstRow >= lastRow) return null
        val candidates = mutableListOf<WrapCandidate>()
        val stride = max(4, windowHeight / 4)
        for (row in firstRow..lastRow step stride) {
            checkpoint()
            for (column in firstColumn..lastColumn step stride) {
                evaluate(raster, column, row, windowWidth, windowHeight)?.let { candidates += it }
            }
        }
        val highest = candidates.maxOfOrNull { it.score } ?: return null
        if (highest < 0.58) return null
        val remaining = candidates.filter { it.score >= max(0.58, highest - 0.15) }.toMutableList()
        val clusters = mutableListOf<List<WrapCandidate>>()
        while (remaining.isNotEmpty()) {
            val cluster = mutableListOf(remaining.removeAt(remaining.lastIndex))
            var cursor = 0
            while (cursor < cluster.size) {
                val current = cluster[cursor++]
                val neighbors = remaining.filter {
                    abs(it.column - current.column) <= stride && abs(it.row - current.row) <= stride &&
                        colorDistance(it.color, current.color) < 0.15
                }
                cluster.addAll(neighbors)
                remaining.removeAll(neighbors.toSet())
            }
            if (cluster.size >= 3) clusters += cluster
        }
        val cluster = clusters.maxByOrNull { it.size } ?: return null
        val centerColumn = cluster.map { it.column }.sorted()[cluster.size / 2]
        val centerRow = cluster.map { it.row }.sorted()[cluster.size / 2]
        val best = cluster.minBy { candidate ->
            abs(candidate.column - centerColumn).toDouble() / windowWidth + abs(candidate.row - centerRow).toDouble() / windowHeight + (1 - candidate.score) * 0.2
        }
        if (clusters.any { other ->
            other !== cluster && other.size >= cluster.size * 0.65 &&
                abs(other.map { it.column }.average() - centerColumn) > windowWidth * 1.5
        }) return null
        val supported = candidates.filter { it.score >= 0.58 && colorDistance(it.color, best.color) < 0.30 }
            .associateBy { it.column to it.row }
        val rowSpans = mutableMapOf<Int, IntRange>()
        for (direction in listOf(-1, 1)) {
            var row = best.row
            while ((best.column to row) in supported) {
                checkpoint()
                var left = best.column
                var right = best.column
                while ((left - stride to row) in supported) left -= stride
                while ((right + stride to row) in supported) right += stride
                rowSpans[row] = left..right
                row += direction * stride
            }
        }
        val rows = rowSpans.keys.sorted()
        var sampleLeft = best.column
        var sampleRight = best.column
        var sampleTop = best.row
        var sampleBottom = best.row
        var largestArea = windowWidth * windowHeight
        for (topIndex in rows.indices) {
            if (rows[topIndex] > best.row) break
            checkpoint()
            var left = Int.MIN_VALUE
            var right = Int.MAX_VALUE
            for (bottomIndex in topIndex until rows.size) {
                val span = rowSpans.getValue(rows[bottomIndex])
                left = max(left, span.first)
                right = min(right, span.last)
                if (rows[bottomIndex] < best.row) continue
                val area = (right - left + windowWidth) * (rows[bottomIndex] - rows[topIndex] + windowHeight)
                if (area > largestArea) {
                    largestArea = area
                    sampleLeft = left
                    sampleRight = right
                    sampleTop = rows[topIndex]
                    sampleBottom = rows[bottomIndex]
                }
            }
        }
        val insetHorizontal = max(1, ((sampleRight - sampleLeft + windowWidth) * 0.10).roundToInt())
        val insetVertical = max(1, ((sampleBottom - sampleTop + windowHeight) * 0.20).roundToInt())
        return FilamentDetection(SampleBox(
            raster.point(sampleLeft + insetHorizontal, sampleTop + insetVertical),
            raster.point(sampleRight + windowWidth - insetHorizontal, sampleBottom + windowHeight - insetVertical),
        ), best.score)
    }

    private data class WrapCandidate(val column: Int, val row: Int, val color: Rgb, val score: Double)

    private fun colorDistance(first: Rgb, second: Rgb): Double =
        sqrt(first.channels().zip(second.channels()).sumOf { (left, right) -> (left - right) * (left - right) })

    private fun evaluate(raster: DetectionRaster, column: Int, row: Int, width: Int, height: Int): WrapCandidate? {
        var verticalGradient = 0.0
        var horizontalGradient = 0.0
        val rowMeans = DoubleArray(height)
        val colors = mutableListOf<Rgb>()
        for (offsetRow in 0 until height) {
            var rowSum = 0.0
            for (offsetColumn in 0 until width step 2) {
                val index = (row + offsetRow) * raster.width + column + offsetColumn
                rowSum += raster.brightness[index]
                verticalGradient += abs(raster.brightness[index + raster.width] - raster.brightness[index - raster.width])
                horizontalGradient += abs(raster.brightness[index + 1] - raster.brightness[index - 1])
                if (offsetRow % 4 == 0 && offsetColumn % 6 == 0) colors += raster.colors[index]
            }
            rowMeans[offsetRow] = rowSum / ((width + 1) / 2)
        }
        val count = height * ((width + 1) / 2)
        verticalGradient /= count
        horizontalGradient /= count
        val anisotropy = verticalGradient / (horizontalGradient + 0.002)
        if (verticalGradient < 0.0035 || anisotropy < 1.65) return null
        val changes = rowMeans.toList().zipWithNext().map { (first, second) -> abs(second - first) }
        val meanChange = changes.average()
        if (meanChange < 0.0015) return null
        val peaks = (1 until changes.lastIndex).count { index -> changes[index] > max(0.0015, meanChange * 0.8) && changes[index] >= changes[index - 1] && changes[index] > changes[index + 1] }
        if (peaks < 4) return null
        val color = Rgb(colors.map { it.red }.sorted()[colors.size / 2], colors.map { it.green }.sorted()[colors.size / 2], colors.map { it.blue }.sorted()[colors.size / 2])
        val backgroundSamples = (0 until height step 4).map { offset -> raster.colors[(row + offset) * raster.width + raster.width - 3] }
        val background = Rgb(
            backgroundSamples.map { it.red }.sorted()[backgroundSamples.size / 2],
            backgroundSamples.map { it.green }.sorted()[backgroundSamples.size / 2],
            backgroundSamples.map { it.blue }.sorted()[backgroundSamples.size / 2],
        )
        val separation = colorDistance(background, color)
        if (separation < 0.075) return null
        val hueCoherence = if (color.saturation() > 0.25) colors.count { it.saturation() > 0.20 && hueDistance(it.hue(), color.hue()) < 35 }.toDouble() / colors.size else
            colors.count { it.saturation() < 0.40 }.toDouble() / colors.size
        if (hueCoherence < 0.80) return null
        val score = min(1.0, anisotropy / 5) * 0.35 + min(1.0, peaks / 9.0) * 0.25 + min(1.0, separation / 0.70) * 0.20 + hueCoherence * 0.20
        return WrapCandidate(column, row, color, score)
    }

}

data class RegionDetection(
    val card: CardDetection?,
    val filament: FilamentDetection?,
    val message: String,
    val method: String = "shelf-grid-wrap-v3",
) {
    val points: List<ImagePoint> get() = card?.corners.orEmpty() + filament?.sample?.let { listOf(it.start, it.end) }.orEmpty()
    val complete: Boolean get() = card != null && filament != null
}

object RegionDetector {
    fun detect(image: PixelImage, checkpoint: () -> Unit = {}): RegionDetection {
        val card = CardDetector.detect(image, checkpoint)
            ?: return RegionDetection(null, null, "Could not confidently find one upright DKC-Pro grid. Mark the card and filament manually, or try another photo.")
        val filament = FilamentDetector.detect(image, card, checkpoint)
            ?: return RegionDetection(card, null, "Card found. Filament wrap was uncertain; mark its upper-left and lower-right, or adjust the regions.")
        if (runCatching { PhotoRegions(card.corners, filament.sample) }.isFailure) {
            return RegionDetection(card, null, "Card found, but the filament candidate overlaps it. Select the filament area manually.")
        }
        return RegionDetection(card, filament, "Card grid and a filament-wrap area found automatically. Inspect the outlines; adjust them if needed.")
    }
}
