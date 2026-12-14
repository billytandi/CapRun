package com.caprun.app.rendering

import com.caprun.app.domain.model.TelemetryPoint
import kotlin.math.cos
import kotlin.math.max

data class ProjectedPoint(val x: Float, val y: Float)

class RouteProjection private constructor(
    val normalizedPoints: List<ProjectedPoint>,
    private val minX: Double,
    private val minY: Double,
    private val scale: Double,
    private val cosLat: Double,
    private val offsetX: Float,
    private val offsetY: Float,
) {
    fun project(lat: Double, lon: Double): ProjectedPoint {
        val rawX = (lon * cosLat) - minX
        val rawY = lat - minY
        // Flip Y so north is up.
        val nx = (offsetX + (rawX * scale)).toFloat()
        val ny = (1f - (offsetY + (rawY * scale))).toFloat()
        return ProjectedPoint(nx, ny)
    }

    companion object {
        fun fromTrack(points: List<TelemetryPoint>, paddingFraction: Float = 0.12f): RouteProjection? {
            val coords = points.mapNotNull { pt ->
                val la = pt.lat ?: return@mapNotNull null
                val lo = pt.lon ?: return@mapNotNull null
                if (la.isNaN() || lo.isNaN()) null else (la to lo)
            }
            if (coords.size < 2) return null

            val avgLatRad = Math.toRadians(coords.map { it.first }.average())
            val cosLat = cos(avgLatRad).coerceAtLeast(0.1)

            val xs = coords.map { it.second * cosLat }
            val ys = coords.map { it.first }
            val minX = xs.min()
            val maxX = xs.max()
            val minY = ys.min()
            val maxY = ys.max()

            val spanX = (maxX - minX).coerceAtLeast(1e-7)
            val spanY = (maxY - minY).coerceAtLeast(1e-7)
            val maxSpan = max(spanX, spanY)

            val inner = (1.0 - paddingFraction * 2.0).coerceIn(0.2, 0.98)
            val scale = inner / maxSpan

            val drawW = spanX * scale
            val drawH = spanY * scale
            val offsetX = ((1.0 - drawW) / 2.0).toFloat()
            val offsetY = ((1.0 - drawH) / 2.0).toFloat()

            // Downsample for fast crisp drawing even on ultra-distance tracks.
            val maxDrawPts = 320
            val step = if (coords.size > maxDrawPts) coords.size.toDouble() / maxDrawPts else 1.0
            val sampled = if (coords.size > maxDrawPts) {
                List(maxDrawPts) { i -> coords[(i * step).toInt().coerceIn(0, coords.lastIndex)] }
            } else {
                coords
            }

            val proj = RouteProjection(
                normalizedPoints = emptyList(),
                minX = minX,
                minY = minY,
                scale = scale,
                cosLat = cosLat,
                offsetX = offsetX,
                offsetY = offsetY,
            )
            return RouteProjection(
                normalizedPoints = sampled.map { proj.project(it.first, it.second) },
                minX = minX,
                minY = minY,
                scale = scale,
                cosLat = cosLat,
                offsetX = offsetX,
                offsetY = offsetY,
            )
        }
    }
}
