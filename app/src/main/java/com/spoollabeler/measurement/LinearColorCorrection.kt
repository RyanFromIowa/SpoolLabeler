package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor

data class ColorPair(val observed: Rgb, val reference: LabColor)

class LinearColorCorrection private constructor(private val coefficients: Array<DoubleArray>) {
    fun apply(encoded: Rgb): Rgb {
        val linear = ColorMath.toLinear(encoded)
        val features = doubleArrayOf(linear.red, linear.green, linear.blue)
        val channels = coefficients.map { channel -> channel.indices.sumOf { channel[it] * features[it] } }
        return Rgb(channels[0], channels[1], channels[2])
    }

    companion object {
        fun fit(pairs: List<ColorPair>, regularization: Double = 0.003): LinearColorCorrection {
            require(pairs.size >= 8 && regularization > 0 && regularization.isFinite()) { "Not enough usable card patches." }
            val linearSources = pairs.map { ColorMath.toLinear(it.observed) }
            repeat(3) { channel ->
                val values = linearSources.map { it.channels()[channel] }
                require(values.max() - values.min() > 0.08) { "Card colors do not span enough range. Check corner placement." }
            }
            val features = linearSources.map { doubleArrayOf(it.red, it.green, it.blue) }
            val targets = pairs.map { ColorMath.labToLinear(it.reference).channels() }
            val normal = Array(3) { row -> DoubleArray(3) { column ->
                features.sumOf { it[row] * it[column] } + if (row == column) regularization else 0.0
            } }
            val coefficients = Array(3) { channel ->
                val values = DoubleArray(3) { feature ->
                    features.indices.sumOf { index -> features[index][feature] * targets[index][channel] } +
                        if (feature == channel) regularization else 0.0
                }
                LinearAlgebra.solve(normal, values)
            }
            return LinearColorCorrection(coefficients)
        }

        fun heldOutErrors(pairs: List<ColorPair>): List<Double> {
            require(pairs.size >= 9)
            return pairs.indices.map { excluded ->
                val fit = fit(pairs.filterIndexed { index, _ -> index != excluded })
                ColorMath.distance(ColorMath.linearToLab(fit.apply(pairs[excluded].observed)), pairs[excluded].reference)
            }
        }
    }
}
