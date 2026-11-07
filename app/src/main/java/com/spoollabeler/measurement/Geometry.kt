package com.spoollabeler.measurement

import kotlin.math.abs

data class ImagePoint(val horizontal: Double, val vertical: Double) {
    init { require(horizontal.isFinite() && vertical.isFinite() && horizontal in 0.0..1.0 && vertical in 0.0..1.0) }
}

data class SampleBox(val start: ImagePoint, val end: ImagePoint) {
    init {
        require(end.horizontal - start.horizontal >= 0.015 && end.vertical - start.vertical >= 0.015) {
            "Mark the upper-left and lower-right of a filament area, not the plastic spool."
        }
    }
}

data class PhotoRegions(val cardCorners: List<ImagePoint>, val filament: SampleBox) {
    init {
        require(cardCorners.size == 4) { "Mark all four card corners." }
        val turns = cardCorners.indices.map { index ->
            val first = cardCorners[index]
            val second = cardCorners[(index + 1) % 4]
            val third = cardCorners[(index + 2) % 4]
            (second.horizontal - first.horizontal) * (third.vertical - second.vertical) -
                (second.vertical - first.vertical) * (third.horizontal - second.horizontal)
        }
        require(turns.all { it > 0.001 }) { "Mark card corners clockwise: upper-left, upper-right, lower-right, lower-left." }
        val area = abs(cardCorners.indices.sumOf { index ->
            val first = cardCorners[index]
            val second = cardCorners[(index + 1) % 4]
            first.horizontal * second.vertical - second.horizontal * first.vertical
        }) / 2
        require(area >= 0.02) { "The card is too small to sample. Include the whole card more closely." }
        val sampleCorners = listOf(
            filament.start, ImagePoint(filament.end.horizontal, filament.start.vertical),
            filament.end, ImagePoint(filament.start.horizontal, filament.end.vertical),
        )
        val axes = listOf(cardCorners, sampleCorners).flatMap { polygon ->
            polygon.indices.map { index ->
                val first = polygon[index]
                val second = polygon[(index + 1) % polygon.size]
                (first.vertical - second.vertical) to (second.horizontal - first.horizontal)
            }
        }
        require(axes.any { (horizontal, vertical) ->
            val cardExtent = cardCorners.map { it.horizontal * horizontal + it.vertical * vertical }
            val sampleExtent = sampleCorners.map { it.horizontal * horizontal + it.vertical * vertical }
            cardExtent.max() < sampleExtent.min() || sampleExtent.max() < cardExtent.min()
        }) { "Choose filament entirely outside the reference card." }
    }
}

internal object LinearAlgebra {
    fun solve(matrix: Array<DoubleArray>, values: DoubleArray): DoubleArray {
        val size = values.size
        val augmented = Array(size) { row -> matrix[row].copyOf(size + 1).also { it[size] = values[row] } }
        repeat(size) { column ->
            val pivot = (column until size).maxBy { abs(augmented[it][column]) }
            require(abs(augmented[pivot][column]) > 1e-10) { "Card geometry or color fit is degenerate." }
            val temporary = augmented[column]
            augmented[column] = augmented[pivot]
            augmented[pivot] = temporary
            val divisor = augmented[column][column]
            for (entry in column..size) augmented[column][entry] /= divisor
            repeat(size) { row ->
                if (row != column) {
                    val factor = augmented[row][column]
                    for (entry in column..size) augmented[row][entry] -= factor * augmented[column][entry]
                }
            }
        }
        return DoubleArray(size) { augmented[it][size] }
    }
}

class CardProjection(corners: List<ImagePoint>) {
    private val coefficients: DoubleArray
    init {
        require(corners.size == 4)
        val unitCorners = listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0)
        val matrix = Array(8) { DoubleArray(8) }
        val values = DoubleArray(8)
        repeat(4) { index ->
            val (horizontal, vertical) = unitCorners[index]
            val target = corners[index]
            matrix[index * 2] = doubleArrayOf(horizontal, vertical, 1.0, 0.0, 0.0, 0.0, -target.horizontal * horizontal, -target.horizontal * vertical)
            matrix[index * 2 + 1] = doubleArrayOf(0.0, 0.0, 0.0, horizontal, vertical, 1.0, -target.vertical * horizontal, -target.vertical * vertical)
            values[index * 2] = target.horizontal
            values[index * 2 + 1] = target.vertical
        }
        coefficients = LinearAlgebra.solve(matrix, values)
    }
    fun map(horizontal: Double, vertical: Double): ImagePoint {
        val denominator = coefficients[6] * horizontal + coefficients[7] * vertical + 1
        require(abs(denominator) > 1e-8) { "Invalid card perspective." }
        return ImagePoint(
            (coefficients[0] * horizontal + coefficients[1] * vertical + coefficients[2]) / denominator,
            (coefficients[3] * horizontal + coefficients[4] * vertical + coefficients[5]) / denominator,
        )
    }
}
