package com.spoollabeler.capture

import org.junit.Assert.*
import org.junit.Test

class CameraCapabilitiesTest {
    private fun camera(apertures: List<Float>, exposure: Boolean? = true, whiteBalance: Boolean? = true) =
        CameraCapabilities("test", "Back", apertures, exposure, whiteBalance, false, emptyList())

    @Test fun differingAperturesUseSameControlPolicy() {
        assertEquals(camera(listOf(1.7f)).captureStrategy, camera(listOf(1.9f)).captureStrategy)
        assertEquals("f/1.9", camera(listOf(1.9f)).apertureDescription)
    }

    @Test fun absentMetadataIsNotReplacedWithPixelValues() {
        val capabilities = camera(emptyList(), null, null)
        assertEquals("Not reported", capabilities.apertureDescription)
        assertFalse(capabilities.canLockBoth)
    }

    @Test fun missingLockSelectsFallbackPolicy() {
        assertFalse(camera(listOf(1.9f), true, false).canLockBoth)
        assertTrue(camera(emptyList(), false, true).captureStrategy.startsWith("Use automatic"))
    }

    @Test fun invalidOptionalAperturesAreIgnored() {
        assertEquals("f/1.9", camera(listOf(Float.NaN, -1f, 1.9f)).apertureDescription)
    }
}
