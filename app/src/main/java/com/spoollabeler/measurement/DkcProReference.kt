package com.spoollabeler.measurement

import com.spoollabeler.domain.LabColor

data class ReferencePatch(val index: Int, val name: String, val color: LabColor, val center: ImagePoint)

object DkcProReference {
    const val ID = "dgk-dkc-pro-18-d65-assumed-v1"
    const val CONVENTION = "CIELAB D65 / 2° assumed; DGK guide does not specify the reference illuminant/observer."
    const val SOURCE = "https://dgkcolor.tools/wp-content/uploads/2019/09/Complete-Guide-to-the-DKC-Pro-Color-Chart_Final.pdf"
    val patches: List<ReferencePatch> = listOf(
        "White" to LabColor(97.0, 0.0, 1.0), "Gray 73" to LabColor(73.0, 0.0, 0.0),
        "Gray 62" to LabColor(62.0, 0.0, 0.0), "Gray 50" to LabColor(50.0, 0.0, 0.0),
        "Gray 38" to LabColor(38.0, 0.0, 0.0), "Black" to LabColor(23.0, 0.0, 0.0),
        "Red" to LabColor(48.0, 59.0, 39.0), "Yellow" to LabColor(92.0, 1.0, 95.0),
        "Green" to LabColor(64.0, -40.0, 54.0), "Cyan" to LabColor(57.0, -41.0, -42.0),
        "Blue" to LabColor(18.0, -3.0, -25.0), "Magenta" to LabColor(49.0, 60.0, -3.0),
        "CIE TSC 01" to LabColor(41.0, 51.0, 26.0), "CIE TSC 02" to LabColor(61.0, 29.0, 57.0),
        "CIE TSC 06" to LabColor(52.0, -24.0, -24.0), "CIE TSC 08" to LabColor(52.0, 47.0, -14.0),
        "CIE TSC 09" to LabColor(69.0, 14.0, 17.0), "CIE TSC 10" to LabColor(64.0, 12.0, 17.0),
    ).mapIndexed { index, (name, color) ->
        ReferencePatch(index + 1, name, color, ImagePoint(0.127 + index % 6 * 0.157, when (index / 6) { 0 -> 0.35; 1 -> 0.61; else -> 0.84 }))
    }
}
