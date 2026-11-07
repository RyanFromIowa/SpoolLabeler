package com.spoollabeler.measurement

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.roundToInt
import kotlin.random.Random

class RegionDetectorTest {
    @Test fun blankPhotoDoesNotInventRegions() {
        val result = RegionDetector.detect(PixelImage(640, 480, IntArray(640 * 480) { 0xffb5a483.toInt() }))
        assertFalse(result.complete)
        assertTrue(result.points.isEmpty())
    }

    @Test fun findsMovedGridAndWrapWithoutSavedCoordinates() {
        val result = RegionDetector.detect(scene(cardLeft = 0.08, cardTop = 0.22))
        assertTrue(result.toString(), result.complete)
        assertEquals(6, result.points.size)
        assertTrue(result.card!!.corners.first().horizontal < 0.12)
        val sample = result.filament!!.sample
        assertTrue(sample.start.horizontal > 0.52)
        assertTrue(sample.start.vertical > 0.48)
        assertTrue(sample.end.vertical < 0.80)
    }

    @Test fun lightWindingsAreNotDisplacedByDarkRimShadow() {
        val image = scene(lightWrap = true)
        val result = RegionDetector.detect(image)
        assertTrue(result.toString(), result.complete)
        val sample = result.filament!!.sample
        assertTrue("Do not sample the narrow shaded strip", sample.start.vertical > 0.55)
        assertTrue(PixelSampling.filament(image, sample).rgb.luminance > 0.60)
    }

    @Test fun coherentWindingsExpandBeyondOneWindowWithoutIncludingRims() {
        val result = RegionDetector.detect(scene())
        assertTrue(result.toString(), result.complete)
        val sample = result.filament!!.sample
        assertTrue("Expand across supported windings", sample.end.horizontal - sample.start.horizontal > 0.15)
        assertTrue("Expand down supported windings: $sample", sample.end.vertical - sample.start.vertical > 0.12)
        assertTrue("Keep the rectangle inside the wrap", sample.start.horizontal >= 0.61 && sample.end.horizontal <= 0.85)
        assertTrue("Exclude the upper rim", sample.start.vertical > 0.50)
        assertTrue("Exclude the lower rim", sample.end.vertical < 0.79)
    }

    @Test fun blackWindingsRemainEligibleWithoutBrightnessFloor() {
        val image = scene()
        val pixels = image.pixels.copyOf()
        for (row in 240 until 379) for (column in 391 until 544) {
            val value = if (row % 5 < 2) 20 else 8
            pixels[row * image.width + column] = 0xff000000.toInt() or (value shl 16) or (value shl 8) or value
        }
        val blackImage = PixelImage(image.width, image.height, pixels)
        val result = RegionDetector.detect(blackImage)
        assertTrue(result.toString(), result.complete)
        assertTrue(PixelSampling.filament(blackImage, result.filament!!.sample).rgb.luminance < 0.10)
    }

    @Test fun missingWrapKeepsOnlyCardForManualCompletion() {
        val result = RegionDetector.detect(scene(wrap = false))
        assertNotNull(result.card)
        assertNull(result.filament)
        assertEquals(4, result.points.size)
    }

    @Test fun flatDarkObjectIsNotMistakenForWoundFilament() {
        val result = RegionDetector.detect(scene(ridges = false))
        assertNotNull(result.card)
        assertFalse(result.complete)
    }

    @Test fun unorderedColorsAreNotAcceptedAsReferenceGrid() {
        assertNull(CardDetector.detect(scene(reverseColors = true)))
    }

    @Test fun randomTextureIsNotWindingEvidence() {
        val original = scene(wrap = false)
        val random = Random(42)
        val pixels = original.pixels.copyOf()
        for (row in 240 until 400) for (column in 350 until 600) {
            val value = random.nextInt(15, 85)
            pixels[row * original.width + column] = 0xff000000.toInt() or (value shl 16) or (value shl 8) or value
        }
        val result = RegionDetector.detect(PixelImage(original.width, original.height, pixels))
        assertNotNull(result.card)
        assertFalse(result.complete)
    }

    @Test fun twoPlausibleGridsRequireManualSelection() {
        val first = scene(cardLeft = 0.05, cardTop = 0.24, wrap = false)
        val second = scene(cardLeft = 0.57, cardTop = 0.24, wrap = false)
        val pixels = first.pixels.copyOf()
        for (row in 0 until first.height) for (column in 340 until first.width) pixels[row * first.width + column] = second.pixels[row * first.width + column]
        assertNull(CardDetector.detect(PixelImage(first.width, first.height, pixels)))
    }

    @Test fun cancellationCheckpointStopsDetection() {
        val stopped = runCatching { RegionDetector.detect(scene()) { throw CancellationException("Cancelled") } }.exceptionOrNull()
        assertTrue(stopped is CancellationException)
    }

    private fun scene(cardLeft: Double = 0.10, cardTop: Double = 0.30, wrap: Boolean = true, ridges: Boolean = true, reverseColors: Boolean = false, lightWrap: Boolean = false): PixelImage {
        val width = 640
        val height = 480
        val pixels = IntArray(width * height) { 0xffcfbd97.toInt() }
        fun fill(left: Double, top: Double, right: Double, bottom: Double, color: Int) {
            for (row in (top * height).roundToInt() until (bottom * height).roundToInt().coerceAtMost(height)) {
                for (column in (left * width).roundToInt() until (right * width).roundToInt().coerceAtMost(width)) pixels[row * width + column] = color
            }
        }
        val cardWidth = 0.32
        val cardHeight = 0.40
        fill(cardLeft, cardTop, cardLeft + cardWidth, cardTop + cardHeight, 0xff202020.toInt())
        DkcProReference.patches.forEachIndexed { index, patch ->
            val source = if (reverseColors && index in 6..11) DkcProReference.patches[17 - index] else patch
            val rgb = ColorMath.toEncoded(ColorMath.labToLinear(source.color)).channels().map { (it.coerceIn(0.0, 1.0) * 255).roundToInt() }
            val color = 0xff000000.toInt() or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]
            val patchHeight = if (index < 6) 0.34 else 0.17
            fill(cardLeft + (patch.center.horizontal - 0.067) * cardWidth, cardTop + (patch.center.vertical - patchHeight / 2) * cardHeight,
                cardLeft + (patch.center.horizontal + 0.067) * cardWidth, cardTop + (patch.center.vertical + patchHeight / 2) * cardHeight, color)
        }
        if (wrap) {
            fill(0.54, 0.48, 0.92, 0.50, 0xff252525.toInt())
            fill(0.54, 0.79, 0.92, 0.81, 0xff252525.toInt())
            for (row in 240 until 379) {
                val value = if (ridges) if (row % 5 < 2) 85 else 40 else 50
                val color = if (lightWrap) {
                    val brightRidge = row % 5 < 2
                    val red = if (row < 260) if (brightRidge) 95 else 75 else if (brightRidge) 250 else 230
                    val green = if (row < 260) if (brightRidge) 65 else 45 else if (brightRidge) 205 else 180
                    val blue = if (row < 260) if (brightRidge) 35 else 20 else if (brightRidge) 100 else 80
                    0xff000000.toInt() or (red shl 16) or (green shl 8) or blue
                } else 0xff000000.toInt() or (value shl 16) or ((value / 2) shl 8) or (value + 45)
                fill(0.61, row.toDouble() / height, 0.85, (row + 1).toDouble() / height, color)
            }
        }
        return PixelImage(width, height, pixels)
    }
}
