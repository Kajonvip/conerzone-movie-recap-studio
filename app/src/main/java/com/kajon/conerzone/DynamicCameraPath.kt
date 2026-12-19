package com.kajon.conerzone

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Converts sparse object-detector observations into stable camera-center keyframes.
 *
 * This planner is deliberately independent of Media3. The renderer can request a
 * center at any timestamp and use it for a short, clipped export segment.
 */
data class CameraTrackingPoint(
    val timeMs: Long,
    val centerX: Float,
    val centerY: Float
)

data class CameraCenter(
    val timeMs: Long,
    val x: Float,
    val y: Float
)

object DynamicCameraPath {
    /**
     * Removes invalid points, sorts timestamps, and smooths jitter with an EMA.
     * The returned path always uses normalized coordinates in [0, 1].
     */
    fun smooth(
        observations: List<CameraTrackingPoint>,
        smoothing: Float = 0.32f,
        maxStepPerSecond: Float = 0.22f
    ): List<CameraCenter> {
        val points = observations
            .filter { it.timeMs >= 0L && it.centerX.isFinite() && it.centerY.isFinite() }
            .sortedBy { it.timeMs }
            .distinctBy { it.timeMs }
        if (points.isEmpty()) return emptyList()

        val alpha = smoothing.coerceIn(0.05f, 1f)
        val maxStep = maxStepPerSecond.coerceIn(0.01f, 1f)
        val result = ArrayList<CameraCenter>(points.size)
        var x = points.first().centerX.coerceIn(0f, 1f)
        var y = points.first().centerY.coerceIn(0f, 1f)
        var previousTime = points.first().timeMs
        result += CameraCenter(previousTime, x, y)

        points.drop(1).forEach { point ->
            val targetX = point.centerX.coerceIn(0f, 1f)
            val targetY = point.centerY.coerceIn(0f, 1f)
            val elapsedSeconds = ((point.timeMs - previousTime).coerceAtLeast(1L)) / 1000f
            val limit = maxStep * elapsedSeconds
            val nextX = x + ((targetX - x) * alpha).coerceIn(-limit, limit)
            val nextY = y + ((targetY - y) * alpha).coerceIn(-limit, limit)
            x = nextX.coerceIn(0f, 1f)
            y = nextY.coerceIn(0f, 1f)
            previousTime = point.timeMs
            result += CameraCenter(point.timeMs, x, y)
        }
        return result
    }

    /** Linearly interpolates the smoothed path for a render segment timestamp. */
    fun centerAt(path: List<CameraCenter>, timeMs: Long): CameraCenter {
        if (path.isEmpty()) return CameraCenter(timeMs, 0.5f, 0.5f)
        if (timeMs <= path.first().timeMs) return path.first().copy(timeMs = timeMs)
        if (timeMs >= path.last().timeMs) return path.last().copy(timeMs = timeMs)

        val rightIndex = path.indexOfFirst { it.timeMs >= timeMs }
        val left = path[rightIndex - 1]
        val right = path[rightIndex]
        val duration = (right.timeMs - left.timeMs).coerceAtLeast(1L).toFloat()
        val progress = ((timeMs - left.timeMs) / duration).coerceIn(0f, 1f)
        return CameraCenter(
            timeMs,
            (left.x + (right.x - left.x) * progress).coerceIn(0f, 1f),
            (left.y + (right.y - left.y) * progress).coerceIn(0f, 1f)
        )
    }

    /**
     * Returns Media3 Crop bounds for a normalized center and zoom level.
     * Crop uses the normalized OpenGL range [-1, 1].
     */
    fun cropBounds(centerX: Float, centerY: Float, zoom: Float): FloatArray {
        val halfWidth = (1f / zoom.coerceIn(1f, 1.6f)).coerceIn(0.625f, 1f)
        val cx = centerX.coerceIn(0f, 1f) * 2f - 1f
        val cy = centerY.coerceIn(0f, 1f) * 2f - 1f
        val left = (cx - halfWidth).coerceIn(-1f, 1f - 2f * halfWidth)
        val bottom = (cy - halfWidth).coerceIn(-1f, 1f - 2f * halfWidth)
        return floatArrayOf(left, left + 2f * halfWidth, bottom, bottom + 2f * halfWidth)
    }
}
