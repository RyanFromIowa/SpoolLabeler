package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MeasurementEngineTest {
    private val corners = listOf(ImagePoint(0.05, 0.10), ImagePoint(0.55, 0.10), ImagePoint(0.55, 0.90), ImagePoint(0.05, 0.90))
    private val box = SampleBox(ImagePoint(0.65, 0.40), ImagePoint(0.90, 0.70))

    @Test fun perspectiveMapsCornersExactly() {
        val quad = listOf(ImagePoint(0.1, 0.2), ImagePoint(0.7, 0.1), ImagePoint(0.8, 0.8), ImagePoint(0.05, 0.7))
        val projection = CardProjection(quad)
        listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0).zip(quad).forEach { (source, expected) ->
            val result = projection.map(source.first, source.second)
            assertEquals(expected.horizontal, result.horizontal, 1e-8)
            assertEquals(expected.vertical, result.vertical, 1e-8)
        }
    }

    @Test fun rejectsCrossedCornersAndCardAsSample() {
        assertTrue(runCatching { PhotoRegions(listOf(corners[0], corners[2], corners[1], corners[3]), box) }.isFailure)
        assertTrue(runCatching { PhotoRegions(corners, SampleBox(ImagePoint(0.20, 0.30), ImagePoint(0.30, 0.50))) }.isFailure)
        assertTrue(runCatching { SampleBox(box.end, box.start) }.isFailure)
    }

    @Test fun rejectsPartialOverlapEvenWhenSampleCenterIsOutsideCard() {
        val overlapping = SampleBox(ImagePoint(0.50, 0.30), ImagePoint(0.90, 0.70))
        assertTrue(runCatching { PhotoRegions(corners, overlapping) }.isFailure)
        assertTrue(runCatching { PhotoRegions(corners, box) }.isSuccess)
    }

    @Test fun identityCorrectionAndHeldOutChecksRemainNearIdentity() {
        val pairs = DkcProReference.patches.map { ColorPair(ColorMath.toEncoded(ColorMath.labToLinear(it.color)), it.color) }
        val fit = LinearColorCorrection.fit(pairs)
        val input = Rgb(0.55, 0.30, 0.25)
        val output = ColorMath.toEncoded(fit.apply(input))
        input.channels().zip(output.channels()).forEach { (expected, actual) -> assertEquals(expected, actual, 0.0001) }
        assertTrue(LinearColorCorrection.heldOutErrors(pairs).max() < 0.01)
        assertEquals(Rgb(0.0, 0.0, 0.0), fit.apply(Rgb(0.0, 0.0, 0.0)))
    }

    @Test fun correctionRecoversSyntheticExposureAndColorBias() {
        val pairs = DkcProReference.patches.map {
            val target = ColorMath.labToLinear(it.color)
            ColorPair(ColorMath.toEncoded(Rgb(target.red * 0.75, target.green * 0.90, target.blue * 0.65)), it.color)
        }
        val expected = Rgb(0.18, 0.22, 0.30)
        val observed = ColorMath.toEncoded(Rgb(expected.red * 0.75, expected.green * 0.90, expected.blue * 0.65))
        val result = LinearColorCorrection.fit(pairs).apply(observed)
        expected.channels().zip(result.channels()).forEach { (reference, actual) -> assertEquals(reference, actual, 0.003) }
    }

    @Test fun collapsedCardRangeCannotProduceCorrection() {
        val pairs = DkcProReference.patches.map { ColorPair(Rgb(0.4, 0.4, 0.4), it.color) }
        assertTrue(runCatching { LinearColorCorrection.fit(pairs) }.isFailure)
    }

    @Test fun medianSamplingIgnoresSparseGlare() {
        val pixels = IntArray(200 * 200) { index -> if (index % 11 == 0) -1 else 0xff804020.toInt() }
        val sample = PixelSampling.filament(PixelImage(200, 200, pixels), box)
        assertEquals(128.0 / 255, sample.rgb.red, 0.001)
        assertEquals(64.0 / 255, sample.rgb.green, 0.001)
    }

    @Test fun darkFilamentIsNotRejectedJustForBeingDark() {
        val (image, regions) = syntheticScene(0xff171717.toInt())
        val result = MeasurementEngine.measure(image, regions, Instant.EPOCH)
        assertEquals(result.warnings.joinToString(), MeasurementQuality.APPROXIMATE, result.quality)
        assertTrue(result.correctedLab!!.lightness < 20)
        assertNotNull(result.meanHeldOutError)
        assertEquals(Instant.EPOCH, result.measuredAt)
    }

    @Test fun localHighlightsAndShadowsDoNotReplaceTheRepresentativeColor() {
        val pixels = IntArray(300 * 300) { index ->
            val column = index % 300
            when {
                column < 25 -> 0xfff8f8f8.toInt()
                column > 275 -> 0xff080808.toInt()
                else -> 0xff804020.toInt()
            }
        }
        val sample = PixelSampling.filament(PixelImage(300, 300, pixels), SampleBox(ImagePoint(0.0, 0.0), ImagePoint(1.0, 1.0)))
        assertEquals(128.0 / 255, sample.rgb.red, 0.001)
        assertEquals(64.0 / 255, sample.rgb.green, 0.001)
        assertTrue(sample.regionDisagreement < 0.01)
        assertEquals(9, sample.comparedRegions)
    }

    @Test fun tinyManualSampleDoesNotInventSubregionAgreement() {
        val image = PixelImage(100, 100, IntArray(100 * 100) { 0xff171717.toInt() })
        val sample = PixelSampling.filament(image, SampleBox(ImagePoint(0.10, 0.10), ImagePoint(0.17, 0.17)))
        assertEquals(0, sample.comparedRegions)
        assertEquals(23.0 / 255, sample.rgb.red, 0.001)
    }

    @Test fun spatiallyMixedSampleProducesAnAgreementWarning() {
        val (image, regions) = syntheticScene(0xff804020.toInt())
        val pixels = image.pixels.copyOf()
        for (row in 0 until image.height) for (column in (image.width * 0.79).toInt() until image.width) {
            pixels[row * image.width + column] = 0xff208040.toInt()
        }
        val result = MeasurementEngine.measure(PixelImage(image.width, image.height, pixels), regions)
        assertEquals(MeasurementQuality.APPROXIMATE, result.quality)
        assertTrue(result.raw.regionDisagreement > 0.18)
        assertTrue(result.warnings.any { it.contains("parts of the filament sample disagree") })
    }

    @Test fun fullyClippedSampleIsUnableRatherThanFabricatedMeasurement() {
        val (image, regions) = syntheticScene(-1)
        val result = MeasurementEngine.measure(image, regions)
        assertEquals(MeasurementQuality.UNABLE, result.quality)
        assertNull(result.correctedLab)
        assertNull(result.primaryEstimate)
        assertTrue(result.warnings.last().contains("clipped"))
    }

    @Test fun primaryEstimateUsesSampledCameraColorWithoutExperimentalCorrection() {
        val expected = Rgb.fromPixel(0xff5e43b7.toInt())
        val (image, regions) = syntheticScene(0xff5e43b7.toInt())
        val result = MeasurementEngine.measure(image, regions)
        val estimate = result.primaryEstimate!!
        assertEquals(expected, estimate.rgb)
        assertEquals(ColorMath.linearToLab(ColorMath.toLinear(expected)), estimate.lab)
        assertEquals("camera-jpeg-srgb-trimmed-v1", estimate.method)
        val changedCorrection = result.copy(correctedRgb = Rgb(0.0, 1.0, 0.0), correctedLab = LabColor(50.0, -80.0, 0.0))
        assertEquals(estimate, changedCorrection.primaryEstimate)
        assertNull(result.copy(quality = MeasurementQuality.UNABLE).primaryEstimate)
    }

    private fun syntheticScene(filament: Int): Pair<PixelImage, PhotoRegions> {
        val width = 1000
        val height = 750
        val pixels = IntArray(width * height) { filament }
        DkcProReference.patches.forEach { reference ->
            val encoded = ColorMath.toEncoded(ColorMath.labToLinear(reference.color))
            val rgb = encoded.channels().map { (it.coerceIn(0.0, 1.0) * 255).toInt() }
            val color = 0xff000000.toInt() or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]
            val center = CardProjection(corners).map(reference.center.horizontal, reference.center.vertical)
            val centerColumn = (center.horizontal * (width - 1)).toInt()
            val centerRow = (center.vertical * (height - 1)).toInt()
            for (row in centerRow - 38..centerRow + 38) for (column in centerColumn - 25..centerColumn + 25) pixels[row * width + column] = color
        }
        return PixelImage(width, height, pixels) to PhotoRegions(corners, box)
    }
}
