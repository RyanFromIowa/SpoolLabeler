package com.spoollabeler.measurement

import java.io.DataInputStream
import java.io.File
import kotlin.math.max
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class CorrectionModelExperimentTest {
    private data class Fixture(val name: String, val image: PixelImage, val corners: List<ImagePoint>)
    private data class Model(val name: String, val encoded: Boolean = false, val expansion: String = "linear", val penalty: Double = 0.003) {
        private fun features(rgb: Rgb): DoubleArray {
            val source = if (encoded) rgb else ColorMath.toLinear(rgb)
            val base = source.channels()
            val extra = when (expansion) {
                "root" -> listOf(sqrt(max(0.0, source.red * source.green)), sqrt(max(0.0, source.red * source.blue)), sqrt(max(0.0, source.green * source.blue)))
                "quadratic" -> listOf(source.red * source.red, source.green * source.green, source.blue * source.blue, source.red * source.green, source.red * source.blue, source.green * source.blue)
                else -> emptyList()
            }
            return (base + extra).toDoubleArray()
        }

        fun fit(pairs: List<ColorPair>): (Rgb) -> Rgb {
            val sources = pairs.map { features(it.observed) }
            val targets = pairs.map { if (encoded) ColorMath.toEncoded(ColorMath.labToLinear(it.reference)).channels() else ColorMath.labToLinear(it.reference).channels() }
            val size = sources.first().size
            val normal = Array(size) { row -> DoubleArray(size) { column -> sources.sumOf { it[row] * it[column] } + if (row == column) penalty else 0.0 } }
            val coefficients = Array(3) { channel ->
                LinearAlgebra.solve(normal, DoubleArray(size) { feature -> sources.indices.sumOf { index -> sources[index][feature] * targets[index][channel] } + if (feature == channel) penalty else 0.0 })
            }
            return { rgb ->
                val input = features(rgb)
                val channels = coefficients.map { channel -> input.indices.sumOf { channel[it] * input[it] } }
                val output = Rgb(channels[0], channels[1], channels[2])
                if (encoded) ColorMath.toLinear(output) else output
            }
        }
    }

    private fun image(file: File): PixelImage = DataInputStream(file.inputStream().buffered()).use { input ->
        val width = input.readInt()
        val height = input.readInt()
        PixelImage(width, height, IntArray(width * height) { input.readInt() })
    }

    private fun fixtures(): List<Fixture> {
        val fixtures = mutableListOf<Fixture>()
        for ((variable, manifest) in listOf("SPOOL_LABELER_FIXTURE_DIR" to "/measurement-fixtures.csv", "SPOOL_LABELER_LIGHTING_FIXTURE_DIR" to "/lighting-fixtures.csv")) {
            val directory = System.getenv(variable) ?: continue
            javaClass.getResourceAsStream(manifest)!!.bufferedReader().useLines { lines -> lines.drop(1).filter(String::isNotBlank).forEach { line ->
                val fields = line.split(',')
                val corners = fields.drop(1).take(8).map(String::toDouble).chunked(2).map { ImagePoint(it[0], it[1]) }
                fixtures += Fixture(fields[0], image(File(directory, fields[0] + ".argb")), corners)
            } }
        }
        System.getenv("SPOOL_LABELER_RIM_SHADOW_FIXTURE")?.let { path ->
            val capture = image(File(path))
            fixtures += Fixture("recovered-rim-shadow", capture, RegionDetector.detect(capture).card!!.corners)
        }
        return fixtures
    }

    @Test fun compareModelsWithoutChangingProductionCorrection() {
        val fixtures = fixtures()
        assumeTrue("Optional private correction fixtures are unavailable.", fixtures.isNotEmpty())
        val models = listOf(Model("linear-baseline"), Model("encoded-matrix", encoded = true), Model("root-linear", expansion = "root"), Model("root-linear-regularized", expansion = "root", penalty = 0.03), Model("root-encoded", encoded = true, expansion = "root"), Model("quadratic-linear", expansion = "quadratic"))
        for (fixture in fixtures) {
            val projection = CardProjection(fixture.corners)
            val readings = DkcProReference.patches.map { reference -> reference to PixelSampling.patch(fixture.image, projection, reference) }
                .filter { (_, sample) -> sample.clippedFraction <= 0.25 && sample.brightnessSpread <= 0.16 }
            val pairs = readings.map { (reference, sample) -> ColorPair(sample.rgb, reference.color) }
            for (model in models) {
                val errors = pairs.indices.map { omitted ->
                    val correction = model.fit(pairs.filterIndexed { index, _ -> index != omitted })
                    ColorMath.distance(ColorMath.linearToLab(correction(pairs[omitted].observed)), pairs[omitted].reference)
                }
                val errorsByIndex = readings.mapIndexed { index, (reference, _) -> reference.index to errors[index] }.toMap()
                val correction = model.fit(pairs)
                assertEquals(Rgb(0.0, 0.0, 0.0), correction(Rgb(0.0, 0.0, 0.0)))
                if (model.name == "linear-baseline") {
                    errors.zip(LinearColorCorrection.heldOutErrors(pairs)).forEach { (observed, expected) -> assertEquals(expected, observed, 1e-8) }
                }
                val white = readings.first { it.first.index == 1 }.second.rgb
                val ramp = (0..100).map { step ->
                    val input = ColorMath.toLinear(white).channels().map { it * step / 100 }
                    ColorMath.linearToLab(correction(ColorMath.toEncoded(Rgb(input[0], input[1], input[2])))).lightness
                }
                val reversals = ramp.zipWithNext().count { (first, second) -> second < first - 0.01 }
                println("MODEL|${fixture.name}|${model.name}|${pairs.size}|${errors.average()}|${errorsByIndex[8]}|${errorsByIndex[10]}|${errorsByIndex.filterKeys { it <= 6 }.values.average()}|${errorsByIndex[6]}|$reversals")
            }
        }
    }
}
