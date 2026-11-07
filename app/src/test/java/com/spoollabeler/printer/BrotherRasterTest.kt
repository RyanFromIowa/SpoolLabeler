package com.spoollabeler.printer

import org.junit.Assert.*
import org.junit.Test

class BrotherRasterTest {
    private val white = IntArray(BrotherRaster.PRINT_WIDTH * BrotherRaster.PRINT_HEIGHT) { -1 }

    @Test fun validatesAndNormalizesIpv4() {
        assertEquals("192.168.68.56", PrinterSettings(" 192.168.068.056 ").validatedAddress())
        listOf("", "http://192.168.68.56", "192.168.68.56:9100", "192.168.68", "192.168.68.256",
            "0.0.0.0", "255.255.255.255", "printer.local", "1.2.3.-1").forEach { invalid ->
            assertTrue(invalid, runCatching { PrinterSettings(invalid).validatedAddress() }.isFailure)
        }
    }

    @Test fun continuousUsesTwoPlanesButNeverPrintsRed() {
        val pixels = white.copyOf().also { it[0] = 0xff000000.toInt() }
        val job = BrotherRaster.encode(pixels, PrinterPaper.DK_2251)
        val start = job.size - 1 - BrotherRaster.PRINT_HEIGHT * 186
        assertTrue(start > 200)
        assertArrayEquals(byteArrayOf(0x77, 1, 90), job.copyOfRange(start, start + 3))
        assertEquals(0x10, job[start + 3 + 88].toInt() and 0xff)
        assertArrayEquals(byteArrayOf(0x77, 2, 90), job.copyOfRange(start + 93, start + 96))
        repeat(BrotherRaster.PRINT_HEIGHT) { row ->
            assertTrue(job.copyOfRange(start + row * 186 + 96, start + (row + 1) * 186).all { it == 0.toByte() })
        }
        assertEquals(0x1a, job.last().toInt())
        assertTrue(contains(job, byteArrayOf(0x1b, 0x69, 0x4b, 0x09)))
        assertTrue(contains(job, byteArrayOf(0x1b, 0x69, 0x64, 35, 0)))
        assertTrue(contains(job, byteArrayOf(0x1b, 0x69, 0x7a, 0x8e.toByte(), 0x0a, 62, 0, 15, 1, 0, 0, 0, 0)))
    }

    @Test fun dieCutUsesOnePlaneAndNoFeedMargin() {
        val job = BrotherRaster.encode(white, PrinterPaper.DK_1209)
        val start = job.size - 1 - BrotherRaster.PRINT_HEIGHT * 93
        repeat(BrotherRaster.PRINT_HEIGHT) { row ->
            val offset = start + row * 93
            assertArrayEquals(byteArrayOf(0x67, 0, 90), job.copyOfRange(offset, offset + 3))
            assertTrue(job.copyOfRange(offset + 3, offset + 93).all { it == 0.toByte() })
        }
        assertTrue(contains(job, byteArrayOf(0x1b, 0x69, 0x4b, 0x08)))
        assertTrue(contains(job, byteArrayOf(0x1b, 0x69, 0x64, 0, 0)))
        assertTrue(contains(job, byteArrayOf(0x1b, 0x69, 0x7a, 0x8e.toByte(), 0x0b, 62, 29, 15, 1, 0, 0, 0, 0)))
    }

    @Test fun rasterMirrorsPixelsAndLeavesHeadMarginsClear() {
        val pixels = white.copyOf().also { it[BrotherRaster.PRINT_WIDTH - 1] = 0xff000000.toInt() }
        val job = BrotherRaster.encode(pixels, PrinterPaper.DK_1209)
        val start = job.size - 1 - BrotherRaster.PRINT_HEIGHT * 93 + 3
        assertEquals(0x08, job[start + 1].toInt() and 0xff)
        assertEquals(0, job[start].toInt())
        assertEquals(0, job[start + 89].toInt())
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsWrongRasterSize() {
        BrotherRaster.encode(IntArray(10), PrinterPaper.DK_1209)
    }

    @Test fun validatesStatusHeaderAndModel() {
        val packet = statusPacket()
        assertEquals(62, BrotherRaster.parseStatus(packet).mediaWidth)
        packet[4] = 0x38
        assertTrue(runCatching { BrotherRaster.parseStatus(packet) }.isFailure)
        assertTrue(runCatching { BrotherRaster.parseStatus(ByteArray(31)) }.isFailure)
    }

    @Test fun checksMediaAndHumanReadableFaults() {
        val packet = statusPacket()
        BrotherRaster.parseStatus(packet).requireReady(PrinterPaper.DK_2251)
        assertTrue(runCatching { BrotherRaster.parseStatus(packet).requireReady(PrinterPaper.DK_1209) }.isFailure)
        packet[9] = 0x10
        assertTrue(runCatching { BrotherRaster.parseStatus(packet).requireReady() }.exceptionOrNull()!!.message!!.contains("cover"))
    }

    @Test fun printingPhaseIsAllowedWhileWaitingForCompletion() {
        val packet = statusPacket().also { it[19] = 1 }
        val status = BrotherRaster.parseStatus(packet)
        assertTrue(runCatching { status.requireReady() }.isFailure)
        status.requireReady(checkIdle = false)
    }

    private fun contains(bytes: ByteArray, sequence: ByteArray): Boolean =
        bytes.indices.any { offset -> offset + sequence.size <= bytes.size &&
            sequence.indices.all { index -> bytes[offset + index] == sequence[index] } }
}

internal fun statusPacket(type: Int = 0): ByteArray = ByteArray(32).also { packet ->
    packet[0] = 0x80.toByte()
    packet[1] = 0x20
    packet[2] = 0x42
    packet[3] = 0x34
    packet[4] = 0x39
    packet[10] = 62
    packet[11] = 0x4a
    packet[18] = type.toByte()
}
