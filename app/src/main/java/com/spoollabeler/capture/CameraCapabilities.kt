package com.spoollabeler.capture

data class OutputSize(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0)
    }
}

data class CameraCapabilities(
    val cameraId: String,
    val lensFacing: String,
    val apertures: List<Float>,
    val exposureLockAvailable: Boolean?,
    val whiteBalanceLockAvailable: Boolean?,
    val rawAvailable: Boolean,
    val jpegSizes: List<OutputSize>,
) {
    val canLockBoth: Boolean
        get() = exposureLockAvailable == true && whiteBalanceLockAvailable == true

    val apertureDescription: String
        get() = apertures.filter { it.isFinite() && it > 0f }.distinct().sorted()
            .joinToString { "f/$it" }.ifEmpty { "Not reported" }

    val captureStrategy: String
        get() = if (canLockBoth) {
            "Exposure and white-balance locks reported; actual capture behavior needs validation."
        } else {
            "Use automatic controls where locks are unavailable; measurement still needs validation."
        }
}
