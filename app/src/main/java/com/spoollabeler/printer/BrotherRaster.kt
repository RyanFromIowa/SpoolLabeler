package com.spoollabeler.printer

import java.io.ByteArrayOutputStream

data class PrinterStatus(
    val error1: Int,
    val error2: Int,
    val mediaWidth: Int,
    val mediaType: Int,
    val mediaLength: Int,
    val statusType: Int,
    val phase: Int,
) {
    fun requireReady(paper: PrinterPaper? = null, checkIdle: Boolean = true) {
        val problems = buildList {
            if (error1 and 0x01 != 0) add("No roll loaded")
            if (error1 and 0x02 != 0) add("Roll is empty")
            if (error1 and 0x04 != 0) add("Cutter jam")
            if (error1 and 0x10 != 0 || checkIdle && phase != 0) add("Printer is busy")
            if (error1 and 0x20 != 0) add("Printer is turning off")
            if (error2 and 0x01 != 0) add("Wrong roll: check the paper setting")
            if (error2 and 0x10 != 0) add("Roll cover is open")
            if (error2 and 0x40 != 0) add("Cannot feed paper; check the roll")
            if (error1 != 0 || error2 != 0) {
                if (isEmpty()) add("Printer error ($error1 / $error2)")
            }
        }
        check(problems.isEmpty()) { problems.joinToString(". ") }
        if (paper != null) {
            check(mediaWidth == 62 && mediaType == paper.mediaType + 0x40 && mediaLength == paper.mediaLength) {
                "Loaded roll does not match ${paper.title}. Nothing was printed."
            }
        }
    }
}

object BrotherRaster {
    const val PRINT_WIDTH = 696
    const val PRINT_HEIGHT = 271
    const val HEAD_BYTES = 90
    private const val HEAD_MARGIN = 12
    val statusRequest: ByteArray get() = byteArrayOf(0x1b, 0x69, 0x53)

    fun parseStatus(packet: ByteArray): PrinterStatus {
        require(packet.size == 32 && packet[0] == 0x80.toByte() && packet[1] == 0x20.toByte() &&
            packet[2] == 0x42.toByte() && packet[3] == 0x34.toByte() && packet[4] == 0x39.toByte()) {
            "The device did not return a valid QL-810W status packet."
        }
        fun unsigned(offset: Int) = packet[offset].toInt() and 0xff
        return PrinterStatus(unsigned(8), unsigned(9), unsigned(10), unsigned(11), unsigned(17), unsigned(18), unsigned(19))
    }

    fun encode(pixels: IntArray, paper: PrinterPaper): ByteArray {
        require(pixels.size == PRINT_WIDTH * PRINT_HEIGHT) { "Expected the shared 696 × 271 pixel printable area." }
        val output = ByteArrayOutputStream()
        fun command(vararg values: Int) { values.forEach { output.write(it) } }
        output.write(ByteArray(200))
        command(0x1b, 0x40)
        command(0x1b, 0x69, 0x61, 1)
        command(0x1b, 0x69, 0x21, 0)
        command(0x1b, 0x69, 0x7a, 0x8e, paper.mediaType, 62, paper.mediaLength,
            PRINT_HEIGHT and 0xff, PRINT_HEIGHT shr 8, 0, 0, 0, 0)
        command(0x1b, 0x69, 0x4d, 0x40)
        command(0x1b, 0x69, 0x41, 1)
        command(0x1b, 0x69, 0x4b, if (paper.twoColor) 0x09 else 0x08)
        command(0x1b, 0x69, 0x64, if (paper.twoColor) 35 else 0, 0)
        command(0x4d, 0)
        repeat(PRINT_HEIGHT) { row ->
            val raster = ByteArray(HEAD_BYTES)
            repeat(PRINT_WIDTH) { column ->
                val color = pixels[row * PRINT_WIDTH + column]
                val red = color shr 16 and 0xff
                val green = color shr 8 and 0xff
                val blue = color and 0xff
                if (red * 299 + green * 587 + blue * 114 < 128000) {
                    val pin = HEAD_MARGIN + PRINT_WIDTH - 1 - column
                    raster[pin / 8] = (raster[pin / 8].toInt() or (0x80 shr (pin % 8))).toByte()
                }
            }
            if (paper.twoColor) command(0x77, 1, HEAD_BYTES) else command(0x67, 0, HEAD_BYTES)
            output.write(raster)
            if (paper.twoColor) {
                command(0x77, 2, HEAD_BYTES)
                output.write(ByteArray(HEAD_BYTES))
            }
        }
        command(0x1a)
        return output.toByteArray()
    }
}
