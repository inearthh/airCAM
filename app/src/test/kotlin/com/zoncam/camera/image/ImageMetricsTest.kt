package com.zoncam.camera.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageMetricsTest {

    @Test
    fun fitCropRectToAspect_squareOnLandscape_producesEqualPixelDimensions() {
        val imageW = 4000
        val imageH = 3000
        val fitted = fitCropRectToAspect(
            current = NormalizedCropRect.Full,
            targetAspect = 1f,
            imageWidth = imageW,
            imageHeight = imageH,
        )
        val outW = fitted.pixelWidth(imageW)
        val outH = fitted.pixelHeight(imageH)
        assertEquals(3000, outW)
        assertEquals(3000, outH)
        assertTrue(fitted.left >= 0f && fitted.right <= 1f)
        assertTrue(fitted.top >= 0f && fitted.bottom <= 1f)
        assertFalse(fitted.isFullImage())
    }

    @Test
    fun updateCropRectByHandle_moveClampsInsideImageBounds() {
        val start = NormalizedCropRect(0.2f, 0.2f, 0.6f, 0.6f)
        val moved = updateCropRectByHandle(
            rect = start,
            handle = CropHandle.MOVE,
            dx = 0.8f,
            dy = -0.5f,
            targetAspect = null,
            imageWidth = 1000,
            imageHeight = 1000,
        )
        assertEquals(0.6f, moved.left, 0.001f)
        assertEquals(1.0f, moved.right, 0.001f)
        assertEquals(0.0f, moved.top, 0.001f)
        assertEquals(0.4f, moved.bottom, 0.001f)
    }

    @Test
    fun updateCropRectByHandle_lockedAspectMaintainsRatioOnCornerAndEdgeResize() {
        val imageW = 4000
        val imageH = 3000
        val start = fitCropRectToAspect(NormalizedCropRect.Full, 16f / 9f, imageW, imageH)
        val cornerResized = updateCropRectByHandle(
            rect = start,
            handle = CropHandle.BOTTOM_RIGHT,
            dx = -0.25f,
            dy = -0.10f,
            targetAspect = 16f / 9f,
            imageWidth = imageW,
            imageHeight = imageH,
        )
        val cornerAspect = cornerResized.pixelWidth(imageW).toFloat() / cornerResized.pixelHeight(imageH).toFloat()
        assertEquals(16f / 9f, cornerAspect, 0.02f)

        val edgeResized = updateCropRectByHandle(
            rect = cornerResized,
            handle = CropHandle.LEFT,
            dx = 0.05f,
            dy = 0f,
            targetAspect = 16f / 9f,
            imageWidth = imageW,
            imageHeight = imageH,
        )
        val edgeAspect = edgeResized.pixelWidth(imageW).toFloat() / edgeResized.pixelHeight(imageH).toFloat()
        assertEquals(16f / 9f, edgeAspect, 0.02f)
    }

    @Test
    fun clampCropRect_enforcesMinimumCropFraction() {
        val tiny = clampCropRect(NormalizedCropRect(0.5f, 0.5f, 0.501f, 0.501f))
        assertTrue(tiny.width >= MIN_CROP_FRACTION - 0.0001f)
        assertTrue(tiny.height >= MIN_CROP_FRACTION - 0.0001f)
    }

    @Test
    fun sliderLevelToQuality_higherCompressionProducesLowerJpegQuality() {
        val lowComp = sliderLevelToQuality(1)
        val defaultComp = sliderLevelToQuality(60)
        val maxComp = sliderLevelToQuality(100)
        assertTrue(lowComp > defaultComp)
        assertTrue(defaultComp > maxComp)
        assertEquals(98, lowComp)
        assertEquals(46, defaultComp)
        assertEquals(10, maxComp)
    }

    @Test
    fun formatFileSize_andReductionPercent_formatCleanly() {
        assertEquals("0 B", formatFileSize(-5))
        assertEquals("512 B", formatFileSize(512))
        assertEquals("48.5 KB", formatFileSize((48.5 * 1024).toLong()))
        assertEquals("250 KB", formatFileSize(250 * 1024L))
        assertEquals("3.50 MB", formatFileSize((3.5 * 1024 * 1024).toLong()))
        assertEquals(90, computeReductionPercent(1000L, 100L))
        assertEquals(0, computeReductionPercent(0L, 100L))
    }
}
