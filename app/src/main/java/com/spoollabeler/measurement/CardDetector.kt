package com.spoollabeler.measurement

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class CardDetection(val corners: List<ImagePoint>, val gridScore: Double)

object CardDetector {
    fun detect(image: PixelImage, checkpoint: () -> Unit = {}): CardDetection? {
        val raster = DetectionRaster(image, 480)
        val candidates = mutableListOf<CardDetection>()
        for (threshold in listOf(0.12, 0.18, 0.24, 0.30, 0.38)) {
            checkpoint()
            for (quad in darkQuadrilaterals(raster, threshold)) {
                val middle = ImagePoint(quad.sumOf { it.horizontal } / 4, quad.sumOf { it.vertical } / 4)
                for (expansion in listOf(1.0, 1.025, 1.05)) {
                    val corners = quad.map { point -> ImagePoint(
                        (middle.horizontal + (point.horizontal - middle.horizontal) * expansion).coerceIn(0.0, 1.0),
                        (middle.vertical + (point.vertical - middle.vertical) * expansion).coerceIn(0.0, 1.0),
                    ) }
                    val score = gridScore(raster, corners) ?: continue
                    candidates += CardDetection(corners, score)
                }
            }
        }
        val best = candidates.maxByOrNull { it.gridScore } ?: return null
        val centerHorizontal = best.corners.sumOf { it.horizontal } / 4
        val centerVertical = best.corners.sumOf { it.vertical } / 4
        val competing = candidates.any { candidate ->
            val distance = hypot(candidate.corners.sumOf { it.horizontal } / 4 - centerHorizontal, candidate.corners.sumOf { it.vertical } / 4 - centerVertical)
            distance > 0.15 && candidate.gridScore > best.gridScore - 0.06
        }
        return if (competing) null else best
    }

    private fun gridScore(raster: DetectionRaster, corners: List<ImagePoint>): Double? = runCatching {
        val projection = CardProjection(corners)
        val samples = DkcProReference.patches.map { patch ->
            val colors = listOf(-0.018 to -0.025, 0.018 to -0.025, 0.0 to 0.0, -0.018 to 0.025, 0.018 to 0.025).map { (horizontal, vertical) ->
                raster.color(projection.map(patch.center.horizontal + horizontal, patch.center.vertical + vertical))
            }
            Rgb(colors.map { it.red }.sorted()[2], colors.map { it.green }.sorted()[2], colors.map { it.blue }.sorted()[2])
        }
        val expectedHues = listOf(0.0, 60.0, 115.0, 200.0, 240.0, 325.0)
        val hueScores = expectedHues.indices.map { index ->
            val color = samples[index + 6]
            if (color.saturation() < 0.22) 0.0 else (1 - hueDistance(color.hue(), expectedHues[index]) / 65).coerceIn(0.0, 1.0)
        }
        if (hueScores.count { it > 0.45 } < 5 || hueScores.average() < 0.65) return null
        val neutrals = samples.take(6)
        val descending = neutrals.zipWithNext().count { (first, second) -> first.luminance > second.luminance + 0.015 }
        if (descending < 4 || neutrals.first().luminance - neutrals.last().luminance < 0.18) return null
        if (neutrals.take(5).count { it.saturation() < 0.40 } < 4) return null
        val separators = (0 until 5).count { column ->
            val horizontal = (DkcProReference.patches[column].center.horizontal + DkcProReference.patches[column + 1].center.horizontal) / 2
            val gap = (-3..3).minOf { offset -> raster.color(projection.map(horizontal + offset * 0.009, 0.61)).luminance }
            gap < min(samples[column + 6].luminance, samples[column + 7].luminance) * 0.85
        }
        if (separators < 3) return null
        hueScores.average() * 0.65 + descending / 5.0 * 0.20 + separators / 5.0 * 0.15
    }.getOrNull()

    private fun darkQuadrilaterals(raster: DetectionRaster, threshold: Double): List<List<ImagePoint>> {
        val visited = BooleanArray(raster.colors.size)
        val queue = IntArray(raster.colors.size)
        val quads = mutableListOf<List<ImagePoint>>()
        for (seed in raster.colors.indices) {
            if (visited[seed] || raster.brightness[seed] >= threshold) continue
            var head = 0
            var tail = 1
            queue[0] = seed
            visited[seed] = true
            val boundary = mutableListOf<PixelPoint>()
            var minimumColumn = raster.width
            var maximumColumn = 0
            var minimumRow = raster.height
            var maximumRow = 0
            while (head < tail) {
                val index = queue[head++]
                val column = index % raster.width
                val row = index / raster.width
                minimumColumn = min(minimumColumn, column); maximumColumn = max(maximumColumn, column)
                minimumRow = min(minimumRow, row); maximumRow = max(maximumRow, row)
                var edge = false
                for (neighbor in intArrayOf(
                    if (column > 0) index - 1 else -1, if (column + 1 < raster.width) index + 1 else -1,
                    if (row > 0) index - raster.width else -1, if (row + 1 < raster.height) index + raster.width else -1,
                    if (column > 0 && row > 0) index - raster.width - 1 else -1,
                    if (column + 1 < raster.width && row > 0) index - raster.width + 1 else -1,
                    if (column > 0 && row + 1 < raster.height) index + raster.width - 1 else -1,
                    if (column + 1 < raster.width && row + 1 < raster.height) index + raster.width + 1 else -1,
                )) {
                    if (neighbor < 0 || raster.brightness[neighbor] >= threshold) { edge = true; continue }
                    if (!visited[neighbor]) { visited[neighbor] = true; queue[tail++] = neighbor }
                }
                if (edge) boundary += PixelPoint(column.toDouble(), row.toDouble())
            }
            val area = (maximumColumn - minimumColumn).toDouble() * (maximumRow - minimumRow) / raster.colors.size
            val aspect = (maximumColumn - minimumColumn).toDouble() / (maximumRow - minimumRow).coerceAtLeast(1)
            if (tail < 200 || area !in 0.025..0.60 || aspect !in 0.8..2.5 || boundary.size < 4) continue
            val hull = convexHull(boundary).toMutableList()
            while (hull.size > 4) {
                val remove = hull.indices.minBy { index -> abs(cross(hull[(index + hull.size - 1) % hull.size], hull[index], hull[(index + 1) % hull.size])) }
                hull.removeAt(remove)
            }
            if (hull.size != 4) continue
            val first = hull.indices.minBy { hull[it].horizontal + hull[it].vertical }
            val ordered = List(4) { hull[(first + it) % 4] }
            if (ordered[1].horizontal < ordered[3].horizontal) continue
            val corners = ordered.map { ImagePoint(it.horizontal / (raster.width - 1), it.vertical / (raster.height - 1)) }
            if (corners.indices.any { index ->
                val firstCorner = corners[index]; val secondCorner = corners[(index + 1) % 4]; val thirdCorner = corners[(index + 2) % 4]
                (secondCorner.horizontal - firstCorner.horizontal) * (thirdCorner.vertical - secondCorner.vertical) - (secondCorner.vertical - firstCorner.vertical) * (thirdCorner.horizontal - secondCorner.horizontal) <= 0.001
            }) continue
            quads += corners
        }
        return quads
    }

    private data class PixelPoint(val horizontal: Double, val vertical: Double)
    private fun cross(first: PixelPoint, second: PixelPoint, third: PixelPoint): Double =
        (second.horizontal - first.horizontal) * (third.vertical - first.vertical) - (second.vertical - first.vertical) * (third.horizontal - first.horizontal)

    private fun convexHull(points: List<PixelPoint>): List<PixelPoint> {
        val sorted = points.distinct().sortedWith(compareBy<PixelPoint> { it.horizontal }.thenBy { it.vertical })
        fun half(entries: List<PixelPoint>): List<PixelPoint> {
            val result = mutableListOf<PixelPoint>()
            for (point in entries) {
                while (result.size >= 2 && cross(result[result.size - 2], result.last(), point) <= 0) result.removeAt(result.lastIndex)
                result += point
            }
            return result.dropLast(1)
        }
        return half(sorted) + half(sorted.reversed())
    }
}
