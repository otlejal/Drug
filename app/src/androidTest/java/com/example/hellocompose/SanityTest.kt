package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sanity check: proves instrumentation can run at all on the device
 * without launching any Activity. If this hangs, the OEM blocks instrumentation.
 */
@RunWith(AndroidJUnit4::class)
class SanityTest {

    @Test
    fun instrumentationRuns() {
        assertEquals(4, 2 + 2)
    }
}
