package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Rgb(val red: Double, val green: Double, val blue: Double) {
    init { require(red.isFinite() && green.isFinite() && blue.isFinite()) }
    fun channels(): List<Double> = listOf(red, green, blue)
    val luminance: Double get() = 0.2126 * red + 0.7152 * green + 0.0722 * blue
    fun hex(): String = channels().joinToString("", prefix = "#") {
        "%02X".format(java.util.Locale.ROOT, (it.coerceIn(0.0, 1.0) * 255).roundToInt())
    }
    companion object {
        fun fromPixel(pixel: Int) = Rgb((pixel shr 16 and 255) / 255.0, (pixel shr 8 and 255) / 255.0, (pixel and 255) / 255.0)
    }
}

object ColorMath {
    private fun linear(channel: Double): Double = if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
    private fun encoded(channel: Double): Double = if (channel <= 0.0031308) channel * 12.92 else 1.055 * channel.pow(1.0 / 2.4) - 0.055
    fun toLinear(rgb: Rgb) = Rgb(linear(rgb.red), linear(rgb.green), linear(rgb.blue))
    fun toEncoded(rgb: Rgb) = Rgb(encoded(rgb.red), encoded(rgb.green), encoded(rgb.blue))
    private fun labCurve(value: Double): Double = if (value > (6.0 / 29).pow(3)) cbrt(value) else value / (3 * (6.0 / 29).pow(2)) + 4.0 / 29
    private fun inverseLabCurve(value: Double): Double = if (value > 6.0 / 29) value.pow(3) else 3 * (6.0 / 29).pow(2) * (value - 4.0 / 29)

    fun linearToLab(rgb: Rgb): LabColor {
        val relativeX = (0.4124564 * rgb.red + 0.3575761 * rgb.green + 0.1804375 * rgb.blue) / 0.95047
        val relativeY = 0.2126729 * rgb.red + 0.7151522 * rgb.green + 0.0721750 * rgb.blue
        val relativeZ = (0.0193339 * rgb.red + 0.1191920 * rgb.green + 0.9503041 * rgb.blue) / 1.08883
        val curveX = labCurve(relativeX)
        val curveY = labCurve(relativeY)
        val curveZ = labCurve(relativeZ)
        return LabColor((116 * curveY - 16).coerceIn(0.0, 100.0), 500 * (curveX - curveY), 200 * (curveY - curveZ))
    }

    fun labToLinear(lab: LabColor): Rgb {
        val curveY = (lab.lightness + 16) / 116
        val absoluteX = 0.95047 * inverseLabCurve(curveY + lab.greenRed / 500)
        val absoluteY = inverseLabCurve(curveY)
        val absoluteZ = 1.08883 * inverseLabCurve(curveY - lab.blueYellow / 200)
        return Rgb(
            3.2404542 * absoluteX - 1.5371385 * absoluteY - 0.4985314 * absoluteZ,
            -0.9692660 * absoluteX + 1.8760108 * absoluteY + 0.0415560 * absoluteZ,
            0.0556434 * absoluteX - 0.2040259 * absoluteY + 1.0572252 * absoluteZ,
        )
    }

    fun distance(first: LabColor, second: LabColor): Double = sqrt(
        (first.lightness - second.lightness).pow(2) + (first.greenRed - second.greenRed).pow(2) + (first.blueYellow - second.blueYellow).pow(2))
}
