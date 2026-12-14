package com.caprun.app

import com.caprun.app.domain.model.TelemetryPoint
import com.caprun.app.rendering.RouteProjection
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProjectionTest {

    @Test
    fun returnsNullForFewerThanTwoGpsPoints() {
        assertNull(RouteProjection.fromTrack(emptyList()))
        assertNull(RouteProjection.fromTrack(listOf(TelemetryPoint(0, 0, lat = -6.2, lon = 106.8))))
    }

    @Test
    fun preservesNormalizedBoundsAndNorthUpOrientation() {
        val pts = listOf(
            TelemetryPoint(0, 0, lat = -6.21, lon = 106.80),
            TelemetryPoint(1000, 1000, lat = -6.20, lon = 106.81),
        )
        val proj = RouteProjection.fromTrack(pts, paddingFraction = 0.12f)
        assertNotNull(proj)
        val south = proj!!.project(-6.21, 106.80)
        val north = proj.project(-6.20, 106.81)
        assertTrue(south.x in 0.05f..0.95f && south.y in 0.05f..0.95f)
        assertTrue(north.x in 0.05f..0.95f && north.y in 0.05f..0.95f)
        assertTrue("North point must have smaller Y than south point", north.y < south.y)
        assertTrue("East point must have larger X than west point", north.x > south.x)
    }
}
