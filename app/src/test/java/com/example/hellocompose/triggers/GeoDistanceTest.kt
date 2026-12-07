package com.example.hellocompose.triggers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoDistanceTest {

    @Test
    fun zeroForSamePoint() {
        assertEquals(0.0, GeoDistance.meters(55.75, 37.61, 55.75, 37.61), 0.001)
    }

    @Test
    fun aboutOneDegreeOfLatitude() {
        val meters = GeoDistance.meters(55.0, 37.0, 56.0, 37.0)
        assertTrue("meters=$meters", meters in 111_000.0..112_000.0)
    }

    @Test
    fun symmetric() {
        val a = GeoDistance.meters(55.75, 37.61, 55.76, 37.62)
        val b = GeoDistance.meters(55.76, 37.62, 55.75, 37.61)
        assertEquals(a, b, 0.001)
    }
}
