package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor
import java.io.DataInputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class SwatchTargetAuditTest {
    @Test fun fixedTargetAuditReproducesActualMeasurementEngine() {
        val directory = System.getenv("SPOOL_LABELER_SWATCH_AUDIT_DIR")
        assumeTrue("Set SPOOL_LABELER_SWATCH_AUDIT_DIR to the private generated audit directory.", directory != null)
        val root = File(directory!!)
        val lines = File(root, "android-audit.csv").readLines().drop(1).filter(String::isNotBlank)
        assertTrue("Audit has no swatch observations", lines.isNotEmpty())
        val images = mutableMapOf<String, PixelImage>()
        for (line in lines) {
            val fields = line.split(',')
            assertEquals("Unexpected audit columns", 24, fields.size)
            val image = images.getOrPut(fields[0]) {
                DataInputStream(File(root, fields[0] + ".argb").inputStream().buffered()).use { input ->
                    val width = input.readInt()
                    val height = input.readInt()
                    PixelImage(width, height, IntArray(width * height) { input.readInt() })
                }
            }
            val corners = fields.subList(2, 10).map(String::toDouble).chunked(2).map { ImagePoint(it[0], it[1]) }
            val bounds = fields.subList(10, 14).map(String::toDouble)
            val regions = PhotoRegions(corners, SampleBox(ImagePoint(bounds[0], bounds[1]), ImagePoint(bounds[2], bounds[3])))
            fun lab(start: Int) = LabColor(fields[start].toDouble(), fields[start + 1].toDouble(), fields[start + 2].toDouble())
            val expected = lab(14)
            val observed = lab(17)
            val target = lab(20)
            val excluded = fields[23].split(';').filter(String::isNotBlank).map(String::toInt).toSet()
            val measured = MeasurementEngine.measure(image, regions)
            val description = fields[0] + " " + fields[1]
            assertEquals(description, MeasurementQuality.APPROXIMATE, measured.quality)
            assertTrue(description + " corrected mismatch", ColorMath.distance(expected, measured.correctedLab!!) < 1e-6)
            assertTrue(description + " sample mismatch", ColorMath.distance(observed, ColorMath.linearToLab(ColorMath.toLinear(measured.raw.rgb))) < 1e-6)
            assertEquals(description, measured.raw.rgb, measured.primaryEstimate!!.rgb)
            assertTrue(description + " primary mismatch", ColorMath.distance(observed, measured.primaryEstimate!!.lab) < 1e-6)
            assertEquals(description, excluded, measured.patches.filter { it.excludedReason != null }.map { it.reference.index }.toSet())
            println("FIXED_TARGET|$description|observed=" + ColorMath.distance(observed, target) + "|production=" + ColorMath.distance(measured.correctedLab!!, target))
        }
    }
}
