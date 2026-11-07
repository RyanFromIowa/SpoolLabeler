package com.spoollabeler.measurement

import kotlin.math.min

data class PhotoViewport(
    val imageWidth: Int,
    val imageHeight: Int,
    val viewWidth: Int,
    val viewHeight: Int,
    val zoom: Double = 1.0,
    val center: ImagePoint = ImagePoint(0.5, 0.5),
) {
    init {
        require(imageWidth > 0 && imageHeight > 0 && viewWidth > 0 && viewHeight > 0)
        require(zoom.isFinite() && zoom in 1.0..6.0)
    }
    private val scale = min(viewWidth.toDouble() / imageWidth, viewHeight.toDouble() / imageHeight) * zoom
    val displayedWidth = imageWidth * scale
    val displayedHeight = imageHeight * scale
    val left = origin(viewWidth, displayedWidth, center.horizontal)
    val top = origin(viewHeight, displayedHeight, center.vertical)

    fun horizontal(point: ImagePoint): Double = left + point.horizontal * displayedWidth
    fun vertical(point: ImagePoint): Double = top + point.vertical * displayedHeight

    fun imageAt(horizontal: Double, vertical: Double): ImagePoint? {
        val normalizedHorizontal = (horizontal - left) / displayedWidth
        val normalizedVertical = (vertical - top) / displayedHeight
        if (normalizedHorizontal !in 0.0..1.0 || normalizedVertical !in 0.0..1.0) return null
        return ImagePoint(normalizedHorizontal, normalizedVertical)
    }

    fun movePoint(point: ImagePoint, horizontal: Double, vertical: Double): ImagePoint = ImagePoint(
        (point.horizontal + horizontal / displayedWidth).coerceIn(0.0, 1.0),
        (point.vertical + vertical / displayedHeight).coerceIn(0.0, 1.0),
    )

    fun pan(horizontal: Double, vertical: Double): PhotoViewport = copy(center = ImagePoint(
        ((viewWidth / 2.0 - left - horizontal) / displayedWidth).coerceIn(0.0, 1.0),
        ((viewHeight / 2.0 - top - vertical) / displayedHeight).coerceIn(0.0, 1.0),
    ))

    fun zoomTo(value: Double, anchorHorizontal: Double = viewWidth / 2.0, anchorVertical: Double = viewHeight / 2.0): PhotoViewport {
        val anchor = imageAt(anchorHorizontal, anchorVertical) ?: ImagePoint(
            ((viewWidth / 2.0 - left) / displayedWidth).coerceIn(0.0, 1.0),
            ((viewHeight / 2.0 - top) / displayedHeight).coerceIn(0.0, 1.0),
        )
        val resized = copy(zoom = value.coerceIn(1.0, 6.0), center = anchor)
        return resized.copy(center = ImagePoint(
            (anchor.horizontal + (viewWidth / 2.0 - anchorHorizontal) / resized.displayedWidth).coerceIn(0.0, 1.0),
            (anchor.vertical + (viewHeight / 2.0 - anchorVertical) / resized.displayedHeight).coerceIn(0.0, 1.0),
        ))
    }

    private fun origin(available: Int, displayed: Double, position: Double): Double =
        if (displayed <= available) (available - displayed) / 2 else
            (available / 2.0 - position * displayed).coerceIn(available - displayed, 0.0)
}
