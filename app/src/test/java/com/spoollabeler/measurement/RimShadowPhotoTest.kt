package com.spoollabeler.measurement

import java.io.DataInputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class RimShadowPhotoTest {
    @Test fun lightFilamentSampleComesFromBroadWrapInsteadOfRimShadow() {
        val fixture = System.getenv("SPOOL_LABELER_RIM_SHADOW_FIXTURE")
        assumeTrue("Optional private capture fixture is unavailable.", fixture != null)
        val image = DataInputStream(File(fixture!!).inputStream().buffered()).use { input ->
            val width = input.readInt()
            val height = input.readInt()
            PixelImage(width, height, IntArray(width * height) { input.readInt() })
        }
        val detected = RegionDetector.detect(image)
        println("Rim-shadow capture: $detected")
        assertTrue(detected.message, detected.complete)
        val sample = detected.filament!!.sample
        assertTrue("Sample overlaps the narrow upper-rim shadow: $sample", sample.start.vertical >= 0.49)
        assertTrue("Sample extends beyond visible winding surface: $sample", sample.end.vertical < 0.59)
        assertTrue(sample.start.horizontal > 0.53 && sample.end.horizontal < 0.90)
        assertTrue("Expand beyond the original narrow seed", sample.end.horizontal - sample.start.horizontal > 0.14)
        assertTrue("Include several winding rows", sample.end.vertical - sample.start.vertical > 0.04)
        val result = MeasurementEngine.measure(image, PhotoRegions(detected.card!!.corners, sample))
        val manual = PixelSampling.filament(image, SampleBox(ImagePoint(0.62, 0.51), ImagePoint(0.82, 0.57)))
        println("Detected raw=${result.raw.rgb.hex()}, lit-wrap raw=${manual.rgb.hex()}")
        val initiallyUsable = result.patches.filter { it.excludedReason == null || it.excludedReason == "Inconsistent with other patches" }
        val initialErrors = LinearColorCorrection.heldOutErrors(initiallyUsable.map { ColorPair(it.sample.rgb, it.reference.color) })
        val rejectionLimit = maxOf(15.0, PixelSampling.quantile(initialErrors.sorted(), 0.5) * 2.5)
        println("Initial leave-one-out rejection threshold=$rejectionLimit; final mean=${result.meanHeldOutError}")
        initiallyUsable.zip(initialErrors).forEach { (patch, initialError) ->
            println("Patch ${patch.reference.index} ${patch.reference.name}: ${patch.excludedReason ?: "used"}; raw=${patch.sample.rgb.hex()}; brightness spread=${patch.sample.brightnessSpread}; clipped=${patch.sample.clippedFraction}; initial held-out=$initialError")
        }
        assertEquals(MeasurementQuality.APPROXIMATE, result.quality)
        assertTrue("Do not select a much darker rim strip", result.raw.rgb.luminance >= manual.rgb.luminance * 0.80)
    }
}
