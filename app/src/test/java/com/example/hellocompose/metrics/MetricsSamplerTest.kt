package com.example.hellocompose.metrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetricsSamplerTest {

    @Test
    fun parsesProcessTicksFromProcStat() {
        // After the closing ')' the fields are: state, ppid, ... utime(14), stime(15)
        val stat = "1234 (my app) S 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19"
        assertEquals(23L, MetricsSampler.parseProcessTicks(stat))
    }

    @Test
    fun handlesCommasInProcessName() {
        val stat = "777 (app, with, commas) S 1 2 3 4 5 6 7 8 9 10 100 200 300"
        assertEquals(300L, MetricsSampler.parseProcessTicks(stat))
    }

    @Test
    fun sumsAllCpuJiffies() {
        val procStat = buildString {
            appendLine("cpu  10 20 30 40 50 60 70 80 0 0")
            appendLine("cpu0 1 2 3 4 5 6 7 8 0 0")
        }
        assertEquals(360L, MetricsSampler.parseTotalTicks(procStat))
    }

    @Test
    fun parsesAdrenoBusyTotalPair() {
        assertEquals(40, MetricsSampler.parseGpuValue("400 1000"))
    }

    @Test
    fun parsesSinglePercentValue() {
        assertEquals(37, MetricsSampler.parseGpuValue("37"))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(MetricsSampler.parseGpuValue(""))
        assertNull(MetricsSampler.parseGpuValue("n/a"))
        assertNull(MetricsSampler.parseGpuValue("500 0"))
    }

    @Test
    fun formatsPercent() {
        assertEquals("42", MetricsSampler.formatPercent(42.0))
        assertEquals("12.5", MetricsSampler.formatPercent(12.5))
    }
}
