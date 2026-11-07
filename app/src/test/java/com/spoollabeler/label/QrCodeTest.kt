package com.spoollabeler.label

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.spoollabeler.domain.DemoQrCodec
import com.spoollabeler.domain.DemoSample
import com.spoollabeler.domain.Material
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class QrCodeTest {
    @Test fun everyDemoPayloadRoundTripsThroughQr() {
        for (sample in DemoSample.entries) {
            val payload = DemoQrCodec.encode(sample.label(Material.PETG, Instant.EPOCH))
            val matrix = QrCode.encode(payload, 201)
            val pixels = IntArray(matrix.width * matrix.height) { index ->
                if (matrix[index % matrix.width, index / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt()
            }
            val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
            val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)))
            assertEquals(payload, decoded.text)
        }
    }
}
