package com.spoollabeler.label

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.spoollabeler.domain.SpoolLabel
import java.time.Instant
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SpoolLabelQrTest {
    @Test fun reviewedWordsRoundTripWithoutClaimingMeasuredColor() {
        val label = SpoolLabel("Olive Green", "PLA+", listOf("Army men", "Military vehicles"), "A \"brand\"", "Matte", Instant.EPOCH)
        val payload = SpoolLabelQr.encode(label)
        val json = JSONObject(payload)
        assertEquals(1, json.getInt("v"))
        assertEquals(label.brand, json.getString("brand"))
        assertEquals("printed-label-user-reviewed", json.getString("source"))
        assertFalse(json.has("lab"))
        assertFalse(json.has("color_hex"))
        assertFalse(json.has("confidence"))
        val matrix = QrCode.encode(payload, 201)
        assertEquals(201, matrix.width)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt()
        }
        val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(matrix.width, matrix.height, pixels))))
        assertEquals(payload, decoded.text)
    }
}
