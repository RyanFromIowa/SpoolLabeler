package com.spoollabeler.measurement

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.spoollabeler.AppUiState
import com.spoollabeler.AppViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RegionEditor(bitmap: Bitmap, state: AppUiState, model: AppViewModel, onClose: () -> Unit) {
    val points = state.measurementPoints
    var selected by remember { mutableIntStateOf(if (points.size == 6) 0 else points.size) }
    var movePhoto by remember { mutableStateOf(false) }
    var zoom by remember { mutableDoubleStateOf(1.0) }
    var center by remember { mutableStateOf(ImagePoint(0.5, 0.5)) }
    var dimensions by remember { mutableStateOf(IntSize(1, 1)) }
    val names = listOf("Card upper-left", "Card upper-right", "Card lower-right", "Card lower-left", "Filament upper-left", "Filament lower-right")
    fun applyViewport(view: PhotoViewport) { zoom = view.zoom; center = view.center }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Adjust photo regions", style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    names.indices.forEach { index ->
                        FilterChip(
                            selected = selected == index,
                            onClick = {
                                selected = index
                                movePhoto = false
                                if (zoom > 1.0) points.getOrNull(index)?.let { center = it }
                            },
                            enabled = index <= points.size,
                            label = { Text((index + 1).toString()) },
                            modifier = Modifier.weight(1f).semantics { contentDescription = "Point "+(index + 1)+": "+names[index] },
                        )
                    }
                }
                Text("${selected + 1}: ${names[selected]}", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !movePhoto, onClick = { movePhoto = false }, label = { Text("Adjust point") })
                    FilterChip(selected = movePhoto, onClick = { movePhoto = true }, label = { Text("Move photo") })
                }
                Text(if (movePhoto) "Drag to pan; pinch to zoom. Points stay fixed." else if (selected < points.size) "Tap to reposition this point, or drag anywhere to nudge it." else "Tap to place this point. Then select any numbered point to adjust it.", style = MaterialTheme.typography.bodySmall)
                RegionPhoto(
                    bitmap, points, state.measurement, Modifier.fillMaxWidth().weight(1f).onSizeChanged { dimensions = it },
                    selected = selected, movePhoto = movePhoto, zoom = zoom, center = center,
                    onViewportChange = ::applyViewport,
                    onTap = { point ->
                        if (selected < points.size) model.updateMeasurementPoint(selected, point)
                        else if (selected == points.size) {
                            model.markMeasurementPoint(point)
                            selected = (selected + 1).coerceAtMost(5)
                        }
                    },
                    onMovePoint = { point -> model.updateMeasurementPoint(selected, point) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Zoom "+String.format(Locale.ROOT, "%.1f", zoom)+"x", modifier = Modifier.weight(1f))
                    TextButton(onClick = { zoom = 1.0; center = ImagePoint(0.5, 0.5) }) { Text("Fit photo") }
                    TextButton(enabled = selected < points.size, onClick = { center = points[selected]; zoom = maxOf(zoom, 3.0) }) { Text("Find point") }
                }
                Slider(value = zoom.toFloat(), onValueChange = { value ->
                    applyViewport(PhotoViewport(bitmap.width, bitmap.height, dimensions.width.coerceAtLeast(1), dimensions.height.coerceAtLeast(1), zoom, center).zoomTo(value.toDouble()))
                }, valueRange = 1f..6f)
                Text("Edits are kept immediately. Recalculate after changing points.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Done adjusting") }
            }
        }
    }
}

@Composable
fun RegionPhoto(
    bitmap: Bitmap,
    points: List<ImagePoint>,
    measurement: ColorMeasurement?,
    modifier: Modifier,
    selected: Int? = null,
    movePhoto: Boolean = false,
    zoom: Double = 1.0,
    center: ImagePoint = ImagePoint(0.5, 0.5),
    enabled: Boolean = true,
    onViewportChange: (PhotoViewport) -> Unit = {},
    onTap: (ImagePoint) -> Unit,
    onMovePoint: (ImagePoint) -> Unit = {},
) {
    val latestPoints by rememberUpdatedState(points)
    val latestZoom by rememberUpdatedState(zoom)
    val latestCenter by rememberUpdatedState(center)
    val latestTap by rememberUpdatedState(onTap)
    val latestMove by rememberUpdatedState(onMovePoint)
    val latestView by rememberUpdatedState(onViewportChange)
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val outlines = remember(points.take(4)) {
        if (points.size < 4) emptyList() else runCatching {
            val projection = CardProjection(points.take(4))
            DkcProReference.patches.map { reference ->
                listOf(-1.0 to -1.0, 1.0 to -1.0, 1.0 to 1.0, -1.0 to 1.0).map { (horizontal, vertical) ->
                    projection.map(reference.center.horizontal + horizontal * PixelSampling.PATCH_WIDTH / 2, reference.center.vertical + vertical * PixelSampling.PATCH_HEIGHT / 2)
                }
            }
        }.getOrDefault(emptyList())
    }
    Canvas(modifier.semantics { contentDescription = "Reference photo with numbered card corners and filament sample" }
        .pointerInput(bitmap, movePhoto, enabled, selected) {
            if (enabled && !movePhoto) detectTapGestures { position ->
                PhotoViewport(bitmap.width, bitmap.height, size.width, size.height, latestZoom, latestCenter)
                    .imageAt(position.x.toDouble(), position.y.toDouble())?.let(latestTap)
            }
        }
        .pointerInput(bitmap, movePhoto, enabled, selected) {
            if (enabled && movePhoto) detectTransformGestures { centroid, pan, scale, _ ->
                val view = PhotoViewport(bitmap.width, bitmap.height, size.width, size.height, latestZoom, latestCenter)
                    .zoomTo(latestZoom * scale, centroid.x.toDouble(), centroid.y.toDouble())
                    .pan(pan.x.toDouble(), pan.y.toDouble())
                latestView(view)
            } else if (enabled && selected != null) detectDragGestures { change, drag ->
                latestPoints.getOrNull(selected)?.let { point ->
                    change.consume()
                    latestMove(PhotoViewport(bitmap.width, bitmap.height, size.width, size.height, latestZoom, latestCenter)
                        .movePoint(point, drag.x.toDouble(), drag.y.toDouble()))
                }
            }
        }) {
        val view = PhotoViewport(bitmap.width, bitmap.height, size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1), zoom, center)
        fun offset(point: ImagePoint) = Offset(view.horizontal(point).toFloat(), view.vertical(point).toFloat())
        fun polygon(vertices: List<ImagePoint>, emphasized: Boolean = false) {
            if (vertices.size < 2) return
            val path = Path().apply {
                val first = offset(vertices.first())
                moveTo(first.x, first.y)
                vertices.drop(1).forEach { point -> val target = offset(point); lineTo(target.x, target.y) }
                close()
            }
            drawPath(path, Color.Black, style = Stroke(if (emphasized) 5.dp.toPx() else 3.dp.toPx()))
            drawPath(path, Color.White, style = Stroke(if (emphasized) 2.dp.toPx() else 1.dp.toPx()))
        }
        clipRect {
            drawRect(Color(0xFF252525))
            drawImage(image, dstOffset = IntOffset(view.left.roundToInt(), view.top.roundToInt()), dstSize = IntSize(view.displayedWidth.roundToInt().coerceAtLeast(1), view.displayedHeight.roundToInt().coerceAtLeast(1)))
            outlines.forEachIndexed { index, vertices ->
                polygon(vertices)
                if (measurement?.patches?.getOrNull(index)?.excludedReason != null) {
                    drawLine(Color.White, offset(vertices[0]), offset(vertices[2]), 2.dp.toPx())
                    drawLine(Color.White, offset(vertices[1]), offset(vertices[3]), 2.dp.toPx())
                }
            }
            if (points.size >= 4) polygon(points.take(4), true)
            if (points.size == 6) {
                val start = points[4]
                val end = points[5]
                polygon(listOf(start, ImagePoint(end.horizontal, start.vertical), end, ImagePoint(start.horizontal, end.vertical)), true)
            }
            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 18.dp.toPx()
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setShadowLayer(2.dp.toPx(), 0f, 0f, android.graphics.Color.BLACK)
            }
            points.forEachIndexed { index, point ->
                val position = offset(point)
                if (index == selected) {
                    drawCircle(Color.Black, 15.dp.toPx(), position, style = Stroke(5.dp.toPx()))
                    drawCircle(Color.White, 15.dp.toPx(), position, style = Stroke(2.dp.toPx()))
                    drawLine(Color.Black, position - Offset(22.dp.toPx(), 0f), position + Offset(22.dp.toPx(), 0f), 5.dp.toPx())
                    drawLine(Color.White, position - Offset(22.dp.toPx(), 0f), position + Offset(22.dp.toPx(), 0f), 2.dp.toPx())
                    drawLine(Color.Black, position - Offset(0f, 22.dp.toPx()), position + Offset(0f, 22.dp.toPx()), 5.dp.toPx())
                    drawLine(Color.White, position - Offset(0f, 22.dp.toPx()), position + Offset(0f, 22.dp.toPx()), 2.dp.toPx())
                }
                drawCircle(Color.Black, 5.dp.toPx(), position)
                drawCircle(Color.White, 3.dp.toPx(), position)
                drawContext.canvas.nativeCanvas.drawText((index + 1).toString(), position.x + 10.dp.toPx(), position.y - 10.dp.toPx(), textPaint)
            }
        }
    }
}
