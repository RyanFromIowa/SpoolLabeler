package com.spoollabeler.domain

import java.time.Instant
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class DemoQrCodecTest {
    @Test fun demoCannotBeMistakenForMeasuredColor() {
        val label = DemoSample.GREEN.label(Material.PETG, Instant.parse("2026-11-01T18:00:00Z"))
        val encoded = DemoQrCodec.encode(label)
        assertTrue(encoded.contains("\"v\":0"))
        assertTrue(encoded.contains("\"demo\":true"))
        assertTrue(encoded.contains("\"method\":\"synthetic-fixture\""))
        assertTrue(encoded.contains("\"material\":\"PETG\""))
        assertFalse(encoded.contains("measuredAt"))
    }

    @Test fun decimalFormatIsIndependentOfDeviceLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val label = DemoSample.GREEN.label(Material.PLA, Instant.EPOCH)
            assertTrue(DemoQrCodec.encode(label).contains("[55.00,-40.00,30.00]"))
        } finally {
            Locale.setDefault(original)
        }
    }
}
