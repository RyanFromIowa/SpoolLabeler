package com.spoollabeler.measurement

import java.io.DataInputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class PairedRawCardTest {
    @Test fun pairedPhotoJpegDiagnosticMatchesProductionSamplingAndMath() {
        val fixture = System.getenv("SPOOL_LABELER_PAIRED_JPEG_FIXTURE")
        assumeTrue("Optional private paired-capture fixture is unavailable.", fixture != null)
        val image = DataInputStream(File(fixture!!).inputStream().buffered()).use { input ->
            val width = input.readInt()
            val height = input.readInt()
            PixelImage(width, height, IntArray(width * height) { input.readInt() })
        }
        val projection = CardProjection(listOf(
            ImagePoint(0.0, 391.0 / 1100), ImagePoint(398.0 / 828, 401.0 / 1100),
            ImagePoint(399.0 / 828, 663.0 / 1100), ImagePoint(5.0 / 828, 679.0 / 1100),
        ))
        val pairs = DkcProReference.patches.map { reference ->
            ColorPair(PixelSampling.patch(image, projection, reference).rgb, reference.color)
        }
        val errors = LinearColorCorrection.heldOutErrors(pairs)
        assertEquals(13.30842532870724, errors.average(), 1e-7)
        assertEquals(34.1524267282942, errors[7], 1e-7)
        assertEquals(35.2435971100716, errors[9], 1e-7)
        assertEquals(0.0, pairs[9].observed.red, 0.0)
    }
}
