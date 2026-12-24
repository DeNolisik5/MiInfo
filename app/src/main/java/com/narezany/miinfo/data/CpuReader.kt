package com.narezany.miinfo.data

import java.io.File

/** Reads small text files from procfs/sysfs. Failures are normal on modern Android. */
internal fun readTextFile(path: String): String? =
    runCatching { File(path).readText() }.getOrNull()?.takeIf { it.isNotBlank() }

internal fun readLongFile(path: String): Long? =
    readTextFile(path)?.trim()?.toLongOrNull()?.takeIf { it > 0L }

/**
 * CPU information comes from sysfs when the OEM allows it, with /proc/cpuinfo as a fallback.
 * No root is required; on some devices frequencies are simply hidden by SELinux.
 */
class CpuReader {
    fun cpuIds(): List<Int> {
        val present = Formats.parseCpuList(readTextFile("/sys/devices/system/cpu/present"))
        if (present.isNotEmpty()) return present
        val possible = Formats.parseCpuList(readTextFile("/sys/devices/system/cpu/possible"))
        if (possible.isNotEmpty()) return possible
        return (0 until Runtime.getRuntime().availableProcessors().coerceAtLeast(1)).toList()
    }

    fun readCore(id: Int): CoreInfo {
        val base = "/sys/devices/system/cpu/cpu$id/cpufreq"
        val max = readLongFile("$base/cpuinfo_max_freq") ?: readLongFile("$base/scaling_max_freq")
        val min = readLongFile("$base/cpuinfo_min_freq") ?: readLongFile("$base/scaling_min_freq")
        return CoreInfo(index = id, minKHz = min, maxKHz = max)
    }

    fun readCurrentFrequencies(ids: List<Int>): List<Long?> {
        val procFallback by lazy { readProcCpuMhz() }
        return ids.mapIndexed { index, id ->
            readLongFile("/sys/devices/system/cpu/cpu$id/cpufreq/scaling_cur_freq")
                ?: procFallback.getOrNull(index)
        }
    }

    fun readGovernor(id: Int): String? =
        readTextFile("/sys/devices/system/cpu/cpu$id/cpufreq/scaling_governor")?.trim()?.takeIf { it.isNotBlank() }

    fun readLoadAverage(): String? =
        readTextFile("/proc/loadavg")
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.take(3)
            ?.joinToString(" ")
            ?.takeIf { it.isNotBlank() }

    /** Parses the first /proc/cpuinfo block into key -> value pairs. */
    fun cpuInfoFields(): Map<String, String> {
        val text = readTextFile("/proc/cpuinfo") ?: return emptyMap()
        val result = linkedMapOf<String, String>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim()
            val value = line.substring(colon + 1).trim()
            if (key.equals("cpu MHz", ignoreCase = true)) continue
            if (key.isNotEmpty() && value.isNotEmpty() && !result.containsKey(key)) {
                result[key] = value
            }
        }
        return result
    }

    private fun readProcCpuMhz(): List<Long> {
        val text = readTextFile("/proc/cpuinfo") ?: return emptyList()
        val result = mutableListOf<Long>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("cpu MHz", ignoreCase = true)) {
                val value = line.substringAfter(':', "").trim().toDoubleOrNull() ?: continue
                if (value > 0.0) {
                    val khz = (value * 1000.0).toLong()
                    if (khz > 0L) result += khz
                }
            }
        }
        return result
    }
}
