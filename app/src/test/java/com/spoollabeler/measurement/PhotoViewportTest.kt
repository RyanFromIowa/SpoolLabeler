package com.spoollabeler.measurement

import org.junit.Assert.*
import org.junit.Test

class PhotoViewportTest {
    private val viewport = PhotoViewport(1600, 1200, 400, 800)

    @Test fun fitsPhotoWithoutStretchingAndRejectsLetterboxTaps() {
        assertEquals(400.0, viewport.displayedWidth, 0.0001)
        assertEquals(300.0, viewport.displayedHeight, 0.0001)
        assertEquals(250.0, viewport.top, 0.0001)
        assertNull(viewport.imageAt(200.0, 100.0))
        assertEquals(ImagePoint(0.5, 0.5), viewport.imageAt(200.0, 400.0))
    }

    @Test fun normalizedCoordinatesRoundTripWithZoomAndPan() {
        val transformed = viewport.zoomTo(4.0).pan(-120.0, 80.0)
        val point = ImagePoint(0.60, 0.40)
        val result = transformed.imageAt(transformed.horizontal(point), transformed.vertical(point))!!
        assertEquals(point.horizontal, result.horizontal, 1e-9)
        assertEquals(point.vertical, result.vertical, 1e-9)
    }

    @Test fun pinchKeepsAnchorInPlaceWhenNotAtImageBoundary() {
        val initial = viewport.zoomTo(2.0)
        val anchor = initial.imageAt(160.0, 360.0)!!
        val transformed = initial.zoomTo(4.0, 160.0, 360.0)
        assertEquals(160.0, transformed.horizontal(anchor), 0.0001)
        assertEquals(360.0, transformed.vertical(anchor), 0.0001)
    }

    @Test fun panClampsAtPhotoEdgesRatherThanLosingImage() {
        val transformed = viewport.zoomTo(4.0).pan(100000.0, -100000.0)
        assertEquals(0.0, transformed.left, 0.0001)
        assertEquals(800.0 - transformed.displayedHeight, transformed.top, 0.0001)
        assertNotNull(transformed.imageAt(0.0, 800.0))
    }

    @Test fun draggingUsesZoomedPixelScaleAndClampsPointToPhoto() {
        val transformed = viewport.zoomTo(4.0)
        val moved = transformed.movePoint(ImagePoint(0.5, 0.5), 16.0, -12.0)
        assertEquals(0.51, moved.horizontal, 1e-9)
        assertEquals(0.49, moved.vertical, 1e-9)
        assertEquals(ImagePoint(1.0, 0.0), transformed.movePoint(moved, 100000.0, -100000.0))
    }

    @Test fun fitRestoresWholePhotoAfterPanning() {
        val fitted = viewport.zoomTo(4.0).pan(200.0, -100.0).zoomTo(1.0)
        assertEquals(0.0, fitted.left, 0.0001)
        assertEquals(250.0, fitted.top, 0.0001)
        assertEquals(ImagePoint(0.0, 0.0), fitted.imageAt(0.0, 250.0))
        assertEquals(ImagePoint(1.0, 1.0), fitted.imageAt(400.0, 550.0))
    }

    @Test fun portraitPhotoUsesHorizontalLetterboxing() {
        val portrait = PhotoViewport(1200, 1600, 800, 400)
        assertEquals(250.0, portrait.left, 0.0001)
        assertEquals(0.0, portrait.top, 0.0001)
        assertNull(portrait.imageAt(100.0, 200.0))
        assertEquals(ImagePoint(0.5, 0.5), portrait.imageAt(400.0, 200.0))
    }

    @Test fun zoomIsBoundedToSupportedRange() {
        assertEquals(6.0, viewport.zoomTo(100.0).zoom, 0.0)
        assertEquals(1.0, viewport.zoomTo(0.1).zoom, 0.0)
        assertTrue(runCatching { viewport.copy(viewWidth = 0) }.isFailure)
    }
}
