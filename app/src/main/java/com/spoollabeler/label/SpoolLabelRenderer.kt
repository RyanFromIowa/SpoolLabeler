package com.spoollabeler.label

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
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
