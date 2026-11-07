package com.spoollabeler.measurement

import java.io.File
import java.io.DataInputStream
import kotlin.math.hypot
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class ReferencePhotoTest {
    private data class Fixture(val name: String, val image: PixelImage, val coordinates: List<ImagePoint>)

    private fun fixtures(): List<Fixture> {
        val directory = System.getenv("SPOOL_LABELER_FIXTURE_DIR")
        assumeTrue("Set SPOOL_LABELER_FIXTURE_DIR to the private reference-photo directory.", directory != null)
        val manifest = javaClass.getResourceAsStream("/measurement-fixtures.csv")!!.bufferedReader().use { it.readLines().drop(1).filter(String::isNotBlank) }
        return manifest.map { line ->
            val fields = line.split(',')
            val coordinates = fields.drop(1).map(String::toDouble).chunked(2).map { ImagePoint(it[0], it[1]) }
            val image = DataInputStream(File(directory!!, fields[0] + ".argb").inputStream().buffered()).use { input ->
                val width = input.readInt()
                val height = input.readInt()
                PixelImage(width, height, IntArray(width * height) { input.readInt() })
            }
            Fixture(fields[0], image, coordinates)
        }
    }

    @Test fun suppliedPhotosProduceInspectableApproximateResults() {
        val results = fixtures().map { fixture ->
            val points = fixture.coordinates
            val result = MeasurementEngine.measure(fixture.image, PhotoRegions(points.take(4), SampleBox(points[4], points[5])))
            println("${fixture.name}: ${result.quality}, raw=${result.raw.rgb.hex()}, Lab=${result.correctedLab}, heldOut=${result.meanHeldOutError}")
            println("Excluded patches: " + result.patches.filter { it.excludedReason != null }.joinToString { "${it.reference.index} ${it.reference.name}: ${it.excludedReason}" })
            assertEquals(fixture.name + result.warnings.joinToString(), MeasurementQuality.APPROXIMATE, result.quality)
            result
        }
        val redDifference = ColorMath.distance(results.first().correctedLab!!, results.last().correctedLab!!)
        assertTrue("Repeated red photos diverged: $redDifference", redDifference < 12.0)
    }

    @Test fun automaticSelectionFindsGridAndWrapInAllSuppliedPhotos() {
        val results = fixtures().map { fixture ->
            val automatic = RegionDetector.detect(fixture.image)
            println("${fixture.name} auto: $automatic")
            assertTrue(fixture.name + automatic.message, automatic.complete)
            automatic.card!!.corners.zip(fixture.coordinates.take(4)).forEach { (found, marked) ->
                assertTrue("Card corner outside broad manual tolerance", hypot(found.horizontal - marked.horizontal, found.vertical - marked.vertical) < 0.06)
            }
            val sample = automatic.filament!!.sample
            val center = ImagePoint((sample.start.horizontal + sample.end.horizontal) / 2, (sample.start.vertical + sample.end.vertical) / 2)
            assertTrue(center.horizontal in (fixture.coordinates[4].horizontal - 0.04)..(fixture.coordinates[5].horizontal + 0.04))
            assertTrue(center.vertical in (fixture.coordinates[4].vertical - 0.04)..(fixture.coordinates[5].vertical + 0.04))
            val result = MeasurementEngine.measure(fixture.image, PhotoRegions(automatic.card.corners, sample))
            val manual = MeasurementEngine.measure(fixture.image, PhotoRegions(fixture.coordinates.take(4), SampleBox(fixture.coordinates[4], fixture.coordinates[5])))
            println("Automatic result: ${result.quality} raw=${result.raw.rgb.hex()} Lab=${result.correctedLab} residual=${result.meanHeldOutError}")
            assertEquals(MeasurementQuality.APPROXIMATE, result.quality)
            assertTrue("Automatic/manual selection diverged; neither is absolute ground truth", ColorMath.distance(manual.correctedLab!!, result.correctedLab!!) < 15)
            result
        }
        assertTrue(ColorMath.distance(results.first().correctedLab!!, results.last().correctedLab!!) < 12)
    }

    @Test fun maskedObjectsProducePartialOrMissingDetection() {
        val image = fixtures().first().image
        fun masked(removeCard: Boolean): PixelImage = PixelImage(image.width, image.height, IntArray(image.pixels.size) { index ->
            val onLeft = index % image.width < image.width * 0.55
            if (onLeft == removeCard) 0xffcbb493.toInt() else image.pixels[index]
        })
        val missingWrap = RegionDetector.detect(masked(false))
        assertNotNull(missingWrap.card)
        assertNull(missingWrap.filament)
        assertEquals(4, missingWrap.points.size)
        assertTrue(RegionDetector.detect(masked(true)).points.isEmpty())
    }

    @Test fun modestReframingAndExposureDoNotRequireSavedCorners() {
        val fixture = fixtures().first()
        val image = fixture.image
        val pixels = IntArray(image.pixels.size) { index ->
            val horizontal = (index % image.width).toDouble() / (image.width - 1)
            val vertical = (index / image.width).toDouble() / (image.height - 1)
            val sourceHorizontal = (horizontal - 0.09) / 0.84
            val sourceVertical = (vertical - 0.03) / 0.84
            if (sourceHorizontal !in 0.0..1.0 || sourceVertical !in 0.0..1.0) 0xffcbb493.toInt() else {
                val color = image.pixels[(sourceVertical * (image.height - 1)).roundToInt() * image.width + (sourceHorizontal * (image.width - 1)).roundToInt()]
                val channels = Rgb.fromPixel(color).channels().map { (it * 0.82 * 255).roundToInt() }
                0xff000000.toInt() or (channels[0] shl 16) or (channels[1] shl 8) or channels[2]
            }
        }
        val result = RegionDetector.detect(PixelImage(image.width, image.height, pixels))
        assertTrue(result.toString(), result.complete)
        val expectedHorizontal = 0.09 + fixture.coordinates.first().horizontal * 0.84
        assertEquals(expectedHorizontal, result.card!!.corners.first().horizontal, 0.04)
    }
}
