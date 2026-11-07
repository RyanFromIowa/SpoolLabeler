package com.spoollabeler.measurement

import java.io.DataInputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LightingPhotoTest {
    @Test fun inspectCardConsistencyAcrossLightingAndAngles() {
        val directory = System.getenv("SPOOL_LABELER_LIGHTING_FIXTURE_DIR")
        assumeTrue("Optional private lighting fixtures are unavailable.", directory != null)
        val manifest = javaClass.getResourceAsStream("/lighting-fixtures.csv")!!.bufferedReader().use { it.readLines().drop(1).filter(String::isNotBlank) }
        manifest.forEach { line ->
            val fields = line.split(',')
            val image = DataInputStream(File(directory!!, fields[0] + ".argb").inputStream().buffered()).use { input ->
                val width = input.readInt()
                val height = input.readInt()
                PixelImage(width, height, IntArray(width * height) { input.readInt() })
            }
            val corners = fields.drop(1).map(String::toDouble).chunked(2).map { ImagePoint(it[0], it[1]) }
            val projection = CardProjection(corners)
            val diagnosticBox = SampleBox(ImagePoint(0.01, 0.01), ImagePoint(0.05, 0.05))
            val result = MeasurementEngine.measure(image, PhotoRegions(corners, diagnosticBox))
            assertEquals(18, result.patches.size)
            if (fields[0] == "PXL_20261106_231420406.jpg") {
                assertEquals(setOf(7, 8, 10, 15), result.patches.filter { it.consistencyWarning != null }.map { it.reference.index }.toSet())
                assertTrue(result.warnings.any { it.contains("Card mismatch remains for:") && it.contains("Yellow") && it.contains("Cyan") })
            }
            val usable = result.patches.filter { it.excludedReason == null || it.excludedReason == "Inconsistent with other patches" }
            val pairs = usable.map { ColorPair(it.sample.rgb, it.reference.color) }
            val initialErrors = LinearColorCorrection.heldOutErrors(pairs)
            val limit = maxOf(15.0, PixelSampling.quantile(initialErrors.sorted(), 0.5) * 2.5)
            println("LIGHTING_SUMMARY|${fields[0]}|${result.quality}|$limit|${result.meanHeldOutError}|${result.patches.count { it.excludedReason == null }}")
            usable.zip(initialErrors).forEach { (patch, error) ->
                println("LIGHTING_PATCH|${fields[0]}|${patch.reference.index}|${patch.reference.name}|${patch.sample.rgb.hex()}|${patch.sample.brightnessSpread}|${patch.sample.clippedFraction}|$error|${patch.excludedReason ?: "used"}")
            }
            result.patches.filter { it.excludedReason != null && it !in usable }.forEach { patch ->
                println("LIGHTING_PATCH|${fields[0]}|${patch.reference.index}|${patch.reference.name}|${patch.sample.rgb.hex()}|${patch.sample.brightnessSpread}|${patch.sample.clippedFraction}|unavailable|${patch.excludedReason}")
            }
            for ((horizontal, vertical) in listOf(-0.015 to 0.0, 0.015 to 0.0, 0.0 to -0.015, 0.0 to 0.015)) {
                val shifted = usable.map { patch ->
                    val reference = patch.reference
                    val center = ImagePoint(reference.center.horizontal + horizontal, reference.center.vertical + vertical)
                    ColorPair(PixelSampling.patch(image, projection, reference.copy(center = center)).rgb, reference.color)
                }
                val errors = LinearColorCorrection.heldOutErrors(shifted)
                val shiftedLimit = maxOf(15.0, PixelSampling.quantile(errors.sorted(), 0.5) * 2.5)
                println("LIGHTING_SHIFT|${fields[0]}|$horizontal|$vertical|$shiftedLimit|" + usable.zip(errors).filter { it.first.reference.index in listOf(8, 10) }.joinToString("|") { "${it.first.reference.name}=${it.second}" })
            }
        }
    }
}
