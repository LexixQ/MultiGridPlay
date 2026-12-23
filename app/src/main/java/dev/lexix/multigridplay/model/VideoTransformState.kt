package dev.lexix.multigridplay.model

import java.util.Locale

/**
 * Pure immutable per-slot visual transform model for Pinch-to-Zoom & Pan (#7)
 * and 90-degree rotation + horizontal/vertical mirror flip (#8).
 */
data class VideoTransformState(
    val zoomScale: Float = MIN_ZOOM,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false
) {
    val isZoomed: Boolean
        get() = zoomScale > ZOOM_EPSILON

    val isTransformed: Boolean
        get() = isZoomed || rotationDegrees != 0 || flipHorizontal || flipVertical

    fun withZoomAndPan(
        rawScale: Float,
        rawPanX: Float,
        rawPanY: Float,
        viewWidth: Float,
        viewHeight: Float
    ): VideoTransformState {
        val safeScale = if (rawScale.isFinite()) rawScale.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
        if (safeScale <= ZOOM_EPSILON) {
            return copy(zoomScale = MIN_ZOOM, panX = 0f, panY = 0f)
        }
        val maxPanX = ((safeScale - 1f) * viewWidth.coerceAtLeast(0f)) / 2f
        val maxPanY = ((safeScale - 1f) * viewHeight.coerceAtLeast(0f)) / 2f
        val clampedX = if (rawPanX.isFinite()) rawPanX.coerceIn(-maxPanX, maxPanX) else 0f
        val clampedY = if (rawPanY.isFinite()) rawPanY.coerceIn(-maxPanY, maxPanY) else 0f
        return copy(zoomScale = safeScale, panX = clampedX, panY = clampedY)
    }

    fun rotate90(): VideoTransformState {
        val next = (rotationDegrees + 90) % 360
        return copy(rotationDegrees = if (next < 0) next + 360 else next)
    }

    fun toggleFlipHorizontal(): VideoTransformState = copy(flipHorizontal = !flipHorizontal)

    fun toggleFlipVertical(): VideoTransformState = copy(flipVertical = !flipVertical)

    fun resetZoomAndPan(): VideoTransformState = copy(zoomScale = MIN_ZOOM, panX = 0f, panY = 0f)

    fun resetAll(): VideoTransformState = VideoTransformState()

    fun formatZoomLabel(): String = String.format(Locale.US, "%.1fx", zoomScale)

    companion object {
        const val MIN_ZOOM: Float = 1.0f
        const val MAX_ZOOM: Float = 4.0f
        private const val ZOOM_EPSILON: Float = 1.01f
    }
}
