package com.spoollabeler.capture

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CameraManager

class CameraCapabilityReader(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)

    fun read(): List<CameraCapabilities> = manager.cameraIdList.map { cameraId ->
        val details = manager.getCameraCharacteristics(cameraId)
        val facing = when (details.get(CameraCharacteristics.LENS_FACING)) {
            CameraMetadata.LENS_FACING_BACK -> "Back"
            CameraMetadata.LENS_FACING_FRONT -> "Front"
            else -> "External / unknown"
        }
        val sizes = details.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.JPEG).orEmpty()
            .map { OutputSize(it.width, it.height) }
            .sortedByDescending { it.width.toLong() * it.height }
        CameraCapabilities(
            cameraId = cameraId,
            lensFacing = facing,
            apertures = details.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList().orEmpty(),
            exposureLockAvailable = details.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE),
            whiteBalanceLockAvailable = details.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE),
            rawAvailable = details.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                ?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true,
            jpegSizes = sizes,
        )
    }
}
