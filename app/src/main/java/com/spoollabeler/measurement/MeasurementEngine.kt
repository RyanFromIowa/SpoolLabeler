package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor
import java.time.Instant

enum class MeasurementQuality { APPROXIMATE, UNABLE }

data class ColorEstimate(val rgb: Rgb, val lab: LabColor, val method: String)

data class PatchReading(
    val reference: ReferencePatch,
    val sample: PixelSample,
    val excludedReason: String? = null,
    val heldOutError: Double? = null,
    val initialHeldOutError: Double? = null,
    val consistencyWarning: String? = null,
) {
    val usageDescription: String get() = excludedReason ?: consistencyWarning?.let { "used with warning: $it" } ?: "used"
}

data class ColorMeasurement(
    val quality: MeasurementQuality,
    val raw: PixelSample,
    val correctedRgb: Rgb?,
    val correctedLab: LabColor?,
    val patches: List<PatchReading>,
    val meanFitError: Double?,
    val meanHeldOutError: Double?,
    val warnings: List<String>,
    val measuredAt: Instant,
    val method: String = "jpeg-srgb-zero-offset-linear-trimmed-v2",
    val referenceId: String = DkcProReference.ID,
) {
    val primaryEstimate: ColorEstimate? get() = if (quality == MeasurementQuality.APPROXIMATE) {
        ColorEstimate(raw.rgb, ColorMath.linearToLab(ColorMath.toLinear(raw.rgb)), "camera-jpeg-srgb-trimmed-v1")
    } else null
}

object MeasurementEngine {
    fun measure(image: PixelImage, regions: PhotoRegions, measuredAt: Instant = Instant.now()): ColorMeasurement {
        val projection = CardProjection(regions.cardCorners)
        val raw = PixelSampling.filament(image, regions.filament)
        var patches = DkcProReference.patches.map { reference ->
            val sample = PixelSampling.patch(image, projection, reference)
            PatchReading(reference, sample, when {
                sample.clippedFraction > 0.25 -> "Clipped pixels"
                sample.brightnessSpread > 0.16 -> "Uneven patch / possible glare"
                else -> null
            })
        }
        val warnings = mutableListOf(
            "Approximate camera-sRGB baseline: experimental card correction is not applied to the primary color.",
            "Uses processed sRGB image pixels, not RAW sensor readings. Card fit is not independent proof of filament accuracy.",
        )
        fun unable(message: String) = ColorMeasurement(MeasurementQuality.UNABLE, raw, null, null, patches, null, null, warnings + message, measuredAt)
        if (raw.clippedFraction > 0.50) return unable("Most selected filament pixels are clipped. Try another area of the outer wrap.")
        if (raw.brightnessSpread > 0.65) return unable("The filament selection mixes very different brightness levels. Mark a smaller area without spool plastic.")
        if (raw.brightnessSpread > 0.22) warnings += "Filament brightness varies; highlights/shadows were trimmed. Check the sample rectangle."
        if (raw.regionDisagreement > 0.18) warnings += "Different parts of the filament sample disagree. Check for rim, glare, shadow, or mixed colors; adjust the rectangle if needed."
        var accepted = patches.filter { it.excludedReason == null }
        if (accepted.size < 12 || accepted.count { it.reference.index > 6 } < 7) return unable("Too few consistent card patches. Check card corners and sample placement.")
        val firstPairs = accepted.map { ColorPair(it.sample.rgb, it.reference.color) }
        val firstErrors = runCatching { LinearColorCorrection.heldOutErrors(firstPairs) }.getOrElse { return unable(it.message ?: "Could not fit card colors.") }
        patches = PatchConsistency.check(patches, accepted.indices.associate { accepted[it].reference.index to firstErrors[it] })
        accepted = patches.filter { it.excludedReason == null }
        val inconsistentColors = patches.filter { it.excludedReason == "Inconsistent with other patches" || it.consistencyWarning != null }
        if (inconsistentColors.isNotEmpty()) {
            warnings += "Card check could not reliably predict: ${inconsistentColors.joinToString { it.reference.name }}. Treat similar filament colors cautiously."
        }
        val retainedOutliers = patches.filter { it.consistencyWarning != null }
        if (retainedOutliers.isNotEmpty()) {
            warnings += "Card mismatch remains for: ${retainedOutliers.joinToString { it.reference.name }}. These inconsistent patches were kept to preserve minimum reference coverage; correction is less reliable for these colors."
        }
        val pairs = accepted.map { ColorPair(it.sample.rgb, it.reference.color) }
        val fit = runCatching { LinearColorCorrection.fit(pairs) }.getOrElse { return unable(it.message ?: "Color correction failed.") }
        val heldOut = runCatching { LinearColorCorrection.heldOutErrors(pairs) }.getOrElse { return unable("Card validation failed: ${it.message}") }
        val errorsByIndex = accepted.indices.associate { accepted[it].reference.index to heldOut[it] }
        patches = patches.map { it.copy(heldOutError = errorsByIndex[it.reference.index]) }
        val meanHeldOut = heldOut.average()
        if (meanHeldOut > 25.0) return unable("Card correction is too inconsistent. Check marked corners and orientation before trusting this result.")
        val meanFit = pairs.map { ColorMath.distance(ColorMath.linearToLab(fit.apply(it.observed)), it.reference) }.average()
        val corrected = fit.apply(raw.rgb)
        if (corrected.channels().any { it < 0.0 || it > 1.0 }) warnings += "Corrected color is outside display sRGB; the hexadecimal preview is clipped, but Lab uses the un-clipped correction."
        if (patches.any { it.excludedReason != null }) warnings += "${patches.count { it.excludedReason != null }} card patches excluded from the fit. See diagnostics for reasons; exclusion does not necessarily mean glare."
        if (meanHeldOut > 12.0) warnings += "Card validation has noticeable residual error. Treat this result as a broad estimate."
        return ColorMeasurement(MeasurementQuality.APPROXIMATE, raw, ColorMath.toEncoded(corrected), ColorMath.linearToLab(corrected), patches, meanFit, meanHeldOut, warnings, measuredAt)
    }
}
