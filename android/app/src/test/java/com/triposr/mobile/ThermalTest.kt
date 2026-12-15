package com.triposr.mobile

import com.triposr.mobile.Thermal.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The heat guard's decisions: when work pauses, and when it may continue. */
class ThermalTest {
    private val nan = Float.NaN

    @Test fun coolPhoneRuns() {
        assertEquals(Level.OK, Thermal.level(0, 0.4f, 31f, false))
        assertEquals(Level.OK, Thermal.level(-1, nan, nan, false)) // nothing reported: never blocks
    }

    @Test fun warmIsOnlyLogged() {
        assertEquals(Level.WARM, Thermal.level(1, 0.6f, 35f, false))
        assertEquals(Level.WARM, Thermal.level(0, 0.8f, 35f, false))
        assertEquals(Level.WARM, Thermal.level(0, 0.5f, 38f, false))
    }

    @Test fun pausesBeforeSevere() {
        assertEquals(Level.HOT, Thermal.level(2, 0.96f, 38f, false)) // headroom forecast
        assertEquals(Level.HOT, Thermal.level(3, nan, nan, false))  // system says severe
        assertEquals(Level.HOT, Thermal.level(0, 0.5f, 42f, false)) // battery
    }

    @Test fun chargingIsStricter() {
        assertEquals(Level.WARM, Thermal.level(0, 0.5f, 40.5f, false))
        assertEquals(Level.HOT, Thermal.level(0, 0.5f, 40.5f, true))
    }

    @Test fun critical() {
        assertEquals(Level.CRITICAL, Thermal.level(4, 0.5f, 35f, false))
        assertEquals(Level.CRITICAL, Thermal.level(0, 1.02f, 35f, false))
        assertEquals(Level.CRITICAL, Thermal.level(0, 0.5f, 45f, false))
    }

    @Test fun resumesOnlyWhenClearlyCooler() {
        assertFalse(Thermal.cooled(0, 0.5f, 41f, false))   // just under the pause line: keep waiting
        assertFalse(Thermal.cooled(0, 0.9f, 36f, false))
        assertFalse(Thermal.cooled(2, 0.5f, 36f, false))
        assertFalse(Thermal.cooled(0, 0.5f, 38f, true))
        assertTrue(Thermal.cooled(0, 0.7f, 38f, false))
        assertTrue(Thermal.cooled(1, nan, nan, false))
    }
}
