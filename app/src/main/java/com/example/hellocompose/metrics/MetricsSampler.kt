package com.example.hellocompose.metrics

import android.content.Context
import android.os.Debug
import android.os.SystemClock
import java.io.File

data class MetricsSnapshot(
    val cpuAppPercent: Double,      // 100 % = one core fully busy
    val cpuDevicePercent: Double,   // 0..100 % of all cores
    val cores: Int,
    val pssMb: Int,
    val heapMb: Int,
    val threads: Int,
    val gpuPercent: Int?,
    val gpuSource: String
)

/**
 * Lightweight in-process metrics: CPU time deltas from /proc, PSS from Debug,
 * GPU utilisation from vendor sysfs when the OS exposes it (usually not without root).
 *
 * Vosk speech recognition is CPU-only, so GPU load is informative, not required.
 */
class MetricsSampler(private val context: Context) {

    private var previousAppTicks = -1L
    private var previousTotalTicks = -1L
    private var previousSampleAt = 0L

    private val cores: Int = Runtime.getRuntime().availableProcessors()

    fun sample(): MetricsSnapshot {
        val appTicks = readProcessTicks()
        val totalTicks = readTotalTicks()
        val now = SystemClock.elapsedRealtime()

        var devicePercent = 0.0
        var appPercent = 0.0
        if (previousAppTicks >= 0 && previousTotalTicks >= 0 &&
            now > previousSampleAt && totalTicks > previousTotalTicks
        ) {
            val deltaApp = (appTicks - previousAppTicks).coerceAtLeast(0)
            val deltaTotal = totalTicks - previousTotalTicks
            devicePercent = 100.0 * deltaApp / deltaTotal
            appPercent = devicePercent * cores
        }
        previousAppTicks = appTicks
        previousTotalTicks = totalTicks
        previousSampleAt = now

        val memory = Debug.MemoryInfo()
        Debug.getMemoryInfo(memory)

        val runtime = Runtime.getRuntime()
        val heapMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt()

        val (gpuPercent, gpuSource) = readGpu()

        return MetricsSnapshot(
            cpuAppPercent = appPercent,
            cpuDevicePercent = devicePercent,
            cores = cores,
            pssMb = memory.totalPss / 1024,
            heapMb = heapMb,
            threads = Thread.activeCount(),
            gpuPercent = gpuPercent,
            gpuSource = gpuSource
        )
    }

    private fun readProcessTicks(): Long {
        val stat = runCatching { File("/proc/self/stat").readText() }.getOrNull() ?: return -1
        return parseProcessTicks(stat)
    }

    private fun readTotalTicks(): Long {
        val stat = runCatching { File("/proc/stat").readText() }.getOrNull() ?: return -1
        return parseTotalTicks(stat)
    }

    private fun readGpu(): Pair<Int?, String> {
        for ((path, source) in GPU_SOURCES) {
            val text = runCatching { File(path).readText().trim() }.getOrNull() ?: continue
            val percent = parseGpuValue(text) ?: continue
            return percent to source
        }
        return null to "система не отдаёт без root"
    }

    companion object {

        private val GPU_SOURCES = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpubusy" to "Adreno sysfs",
            "/sys/kernel/gpu/gpu_busy" to "MTK sysfs",
            "/sys/class/devfreq/gpufreq/load" to "devfreq"
        )

        /** utime and stime from /proc/<pid>/stat (fields 14 and 15). */
        fun parseProcessTicks(stat: String): Long {
            val close = stat.lastIndexOf(')')
            if (close < 0 || close + 2 >= stat.length) return -1
            val fields = stat.substring(close + 2).split(' ')
            // fields[0] = state (field 3), so utime (14) -> index 11, stime (15) -> index 12
            val utime = fields.getOrNull(11)?.toLongOrNull() ?: return -1
            val stime = fields.getOrNull(12)?.toLongOrNull() ?: return -1
            return utime + stime
        }

        /** Sum of all jiffies across all CPUs from the first line of /proc/stat. */
        fun parseTotalTicks(procStat: String): Long {
            val cpuLine = procStat.lineSequence().firstOrNull { it.startsWith("cpu ") } ?: return -1
            return cpuLine.trim().split(Regex("\\s+")).drop(1)
                .mapNotNull { it.toLongOrNull() }
                .sum()
        }

        /**
         * Accepts several vendor formats:
         *  - "busy total" (Adreno) -> percentage
         *  - single integer percentage (MediaTek)
         */
        fun parseGpuValue(raw: String): Int? {
            val parts = raw.trim().split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
            return when {
                parts.isEmpty() -> null
                parts.size >= 2 -> {
                    val busy = parts[0]
                    val total = parts[1]
                    if (total <= 0.0) null else (100.0 * busy / total).toInt().coerceIn(0, 100)
                }
                parts[0] <= 100.0 -> parts[0].toInt().coerceIn(0, 100)
                else -> null
            }
        }

        fun formatPercent(value: Double): String {
            val rounded = value.toInt()
            return if (value == rounded.toDouble()) rounded.toString()
            else String.format(java.util.Locale.US, "%.1f", value)
        }
    }
}
