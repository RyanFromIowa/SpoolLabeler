package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor
import org.junit.Assert.*
import org.junit.Test

class ColorMathTest {
    @Test fun d65WhiteAndBlackMatchKnownValues() {
        val white = ColorMath.linearToLab(ColorMath.toLinear(Rgb(1.0, 1.0, 1.0)))
        assertEquals(100.0, white.lightness, 0.001)
        assertEquals(0.0, white.greenRed, 0.001)
        assertEquals(0.0, white.blueYellow, 0.001)
        assertEquals(0.0, ColorMath.linearToLab(Rgb(0.0, 0.0, 0.0)).lightness, 0.001)
    }

    @Test fun srgbRedMatchesReferenceConversion() {
        val red = ColorMath.linearToLab(ColorMath.toLinear(Rgb(1.0, 0.0, 0.0)))
        assertEquals(53.2408, red.lightness, 0.001)
        assertEquals(80.0925, red.greenRed, 0.001)
        assertEquals(67.2032, red.blueYellow, 0.001)
    }

    @Test fun rgbAndLabRoundTripIncludingDarkValues() {
        listOf(Rgb(0.01, 0.02, 0.03), Rgb(0.8, 0.2, 0.4), Rgb(0.4, 0.4, 0.4)).forEach { color ->
            val result = ColorMath.toEncoded(ColorMath.labToLinear(ColorMath.linearToLab(ColorMath.toLinear(color))))
            color.channels().zip(result.channels()).forEach { (expected, actual) -> assertEquals(expected, actual, 0.00001) }
        }
    }

    @Test fun hexClampsOnlyTheDisplayRepresentation() {
        val color = Rgb(-0.1, 0.5, 1.2)
        assertEquals("#0080FF", color.hex())
        assertEquals(-0.1, color.red, 0.0)
        assertEquals(1.2, color.blue, 0.0)
    }

    @Test fun deltaE76HasExpectedEuclideanDistance() {
        assertEquals(5.0, ColorMath.distance(LabColor(50.0, 0.0, 0.0), LabColor(50.0, 3.0, 4.0)), 0.0)
    }

    @Test fun publishedReferenceHasAllEighteenPatchesAndExplicitAssumption() {
        assertEquals(18, DkcProReference.patches.size)
        assertEquals(LabColor(48.0, 59.0, 39.0), DkcProReference.patches[6].color)
        assertTrue(DkcProReference.CONVENTION.contains("assumed"))
    }
}
