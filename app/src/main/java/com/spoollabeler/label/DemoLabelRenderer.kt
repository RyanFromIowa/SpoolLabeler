package com.spoollabeler.label

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.spoollabeler.domain.DemoLabel
import com.spoollabeler.domain.DemoQrCodec
import com.spoollabeler.domain.SpoolLabel
import com.spoollabeler.printer.BrotherRaster
import java.util.Locale
import kotlin.math.roundToInt

data class LabelGeometry(val widthMm: Float = 62f, val heightMm: Float = 29f, val dpi: Int = 300) {
    init {
        require(widthMm.isFinite() && heightMm.isFinite() && widthMm > 0 && heightMm > 0)
        require(dpi in 72..1200)
    }
    fun pixels(mm: Float): Int = (mm / 25.4f * dpi).roundToInt()
}

object DemoLabelRenderer {
    fun render(label: DemoLabel, geometry: LabelGeometry = LabelGeometry()): Bitmap =
        LabelContentRenderer.render(label.name, label.uses, label.material.name, "DEMO / NOT MEASURED", DemoQrCodec.encode(label), geometry)
}

object SpoolLabelRenderer {
    private val MATERIAL_SIZES = listOf(54f, 50f, 46f, 42f, 38f, 34f, 32f)

    fun render(label: SpoolLabel, geometry: LabelGeometry = LabelGeometry()): Bitmap {
        val scale = geometry.dpi / 300f
        val width = (BrotherRaster.PRINT_WIDTH * scale).roundToInt()
        val height = (BrotherRaster.PRINT_HEIGHT * scale).roundToInt()
        val fullWidth = geometry.pixels(geometry.widthMm)
        val fullHeight = geometry.pixels(geometry.heightMm)
        require(fullWidth >= width && fullHeight >= height) { "Printable area does not fit the label." }
        val margin = geometry.pixels(1f).toFloat()
        val textWidth = width - 2 * margin
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 62f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val body = Paint(title).apply { textSize = 36f * scale; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
        val titleLines = TextWrap.lines(label.colorName.uppercase(Locale.ROOT), textWidth, 2, title::measureText)
        val useLines = TextWrap.lines(label.uses.joinToString(", "), textWidth, 3, body::measureText)
        val titleBaseline = margin - title.fontMetrics.ascent
        val titleBottom = titleBaseline + (titleLines.size - 1) * title.fontSpacing + title.fontMetrics.descent
        val bodyBaseline = titleBottom + 8f * scale - body.fontMetrics.ascent
        val bodyBottom = bodyBaseline + (useLines.size - 1) * body.fontSpacing + body.fontMetrics.descent
        // Material is nearly as large as the color name (54 vs 62 dots). It steps down only when a long name or
        // extra example lines leave no room, and never below the previous 32-dot size.
        val material = MATERIAL_SIZES.map { size -> Paint(title).apply { textSize = size * scale } }.firstOrNull { candidate ->
            val baseline = height - margin - candidate.fontMetrics.descent
            bodyBottom + 8f * scale <= baseline + candidate.fontMetrics.ascent && candidate.measureText(label.material) <= textWidth
        }
        requireNotNull(material) { "Text does not fit. Shorten the material, a color example or the color name before printing." }
        val materialBaseline = height - margin - material.fontMetrics.descent
        val bitmap = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.translate((fullWidth - width) / 2f, (fullHeight - height) / 2f)
        titleLines.forEachIndexed { index, line -> canvas.drawText(line, margin, titleBaseline + index * title.fontSpacing, title) }
        useLines.forEachIndexed { index, line -> canvas.drawText(line, margin, bodyBaseline + index * body.fontSpacing, body) }
        canvas.drawText(label.material, margin, materialBaseline, material)
        return bitmap
    }
}

private object LabelContentRenderer {
    fun render(name: String, uses: List<String>, materialName: String, notice: String, qrPayload: String, geometry: LabelGeometry): Bitmap {
        val scale = geometry.dpi / 300f
        val fullWidth = geometry.pixels(geometry.widthMm)
        val fullHeight = geometry.pixels(geometry.heightMm)
        val width = (BrotherRaster.PRINT_WIDTH * scale).roundToInt()
        val height = (BrotherRaster.PRINT_HEIGHT * scale).roundToInt()
        require(fullWidth >= width && fullHeight >= height) { "Printable area does not fit the label." }
        val margin = geometry.pixels(1f).toFloat()
        val qrSize = geometry.pixels(17f)
        val textWidth = width - 3 * margin - qrSize
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 62f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val body = Paint(title).apply {
            textSize = 36f * scale
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val material = Paint(title).apply { textSize = 32f * scale }
        val small = Paint(body).apply { textSize = 19f * scale }
        val titleLines = TextWrap.lines(name.uppercase(Locale.ROOT), textWidth, 2, title::measureText)
        val useLines = TextWrap.lines(uses.joinToString(", "), textWidth, 3, body::measureText)
        val gap = 8f * scale
        val titleBaseline = margin - title.fontMetrics.ascent
        val titleBottom = titleBaseline + (titleLines.size - 1) * title.fontSpacing + title.fontMetrics.descent
        val bodyBaseline = titleBottom + gap - body.fontMetrics.ascent
        val contentBottom = bodyBaseline + (useLines.size - 1) * body.fontSpacing + body.fontMetrics.descent
        val footerBaseline = height - margin - small.fontMetrics.descent
        val materialBaseline = footerBaseline + small.fontMetrics.ascent - gap - material.fontMetrics.descent
        val materialTop = materialBaseline + material.fontMetrics.ascent
        require(contentBottom + gap <= materialTop) { "Label text does not fit. Shorten the color name or use examples, then preview again." }
        require(material.measureText(materialName) <= textWidth) { "Material does not fit the label. Shorten it before printing." }
        require(small.measureText(notice) <= textWidth) { "Source notice does not fit the label." }
        require(qrSize + 2 * margin <= height) { "QR does not fit the label." }
        val matrix = QrCode.encode(qrPayload, qrSize)
        require(matrix.width == qrSize && matrix.height == qrSize) { "QR data is too long for the fixed label." }
        val bitmap = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.translate(((fullWidth - width) / 2).toFloat(), ((fullHeight - height) / 2).toFloat())
        var baseline = titleBaseline
        for (line in titleLines) {
            canvas.drawText(line, margin, baseline, title)
            baseline += title.fontSpacing
        }
        baseline = bodyBaseline
        for (line in useLines) {
            canvas.drawText(line, margin, baseline, body)
            baseline += body.fontSpacing
        }
        canvas.drawText(materialName, margin, materialBaseline, material)
        canvas.drawText(notice, margin, footerBaseline, small)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) Color.BLACK else Color.WHITE
        }
        val qr = Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(qr, width - margin - matrix.width, margin, Paint())
        qr.recycle()
        return bitmap
    }
}
