package com.narezany.miinfo.data

import java.util.Locale
import kotlin.math.roundToInt

/** Pure formatting helpers shared by the UI and covered by JVM unit tests. */
object Formats {
    private val BYTE_UNITS = arrayOf("Б", "КБ", "МБ", "ГБ", "ТБ")

    /** Formats a number with a decimal comma (Russian locale) and strips trailing zeroes. */
    fun number(value: Double, decimals: Int = 0): String {
        if (value.isNaN() || value.isInfinite()) return "—"
        val safeDecimals = decimals.coerceIn(0, 4)
        val raw = String.format(Locale.ROOT, "%.${safeDecimals}f", value)
        if (safeDecimals == 0) return raw
        val trimmed = raw.trimEnd('0').trimEnd('.')
        return trimmed.replace('.', ',')
    }

    fun bytes(value: Long): String {
        if (value <= 0L) return "0 Б"
        if (value < 1024L) return "$value Б"
        var v = value.toDouble()
        var unit = 0
        while (v >= 1024.0 && unit < BYTE_UNITS.lastIndex) {
            v /= 1024.0
            unit++
        }
        val decimals = when {
            v >= 100.0 -> 0
            v >= 10.0 -> 1
            else -> 2
        }
        return "${number(v, decimals)} ${BYTE_UNITS[unit]}"
    }

    fun freq(khz: Long?): String {
        if (khz == null || khz <= 0L) return "—"
        return if (khz >= 1_000_000L) {
            "${number(khz / 1_000_000.0, 2)} ГГц"
        } else {
            "${number(khz / 1_000.0, 0)} МГц"
        }
    }

    fun hz(value: Float?): String {
        if (value == null || value <= 0f) return "—"
        val decimals = if (value >= 10f) 0 else 1
        return "${number(value.toDouble(), decimals)} Гц"
    }

    fun bytesPair(used: Long, total: Long): String = "${bytes(used)} из ${bytes(total)}"

    fun percent(part: Long, total: Long): Float {
        if (total <= 0L) return 0f
        return (part.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun duration(ms: Long): String {
        if (ms <= 0L) return "0 с"
        var seconds = ms / 1000L
        val days = seconds / 86_400L
        seconds %= 86_400L
        val hours = seconds / 3_600L
        seconds %= 3_600L
        val minutes = seconds / 60L
        val secs = seconds % 60L

        val parts = mutableListOf<String>()
        if (days > 0) parts += "$days д"
        if (hours > 0) parts += "$hours ч"
        if (minutes > 0) parts += "$minutes мин"
        if (parts.isEmpty()) parts += "$secs с"
        return parts.take(2).joinToString(" ")
    }

    fun temperature(celsius: Float?): String {
        if (celsius == null) return "—"
        return "${number(celsius.toDouble(), 1)} °C"
    }

    fun current(milliamps: Float?): String {
        if (milliamps == null) return "—"
        val absValue = kotlin.math.abs(milliamps)
        return if (absValue >= 1000f) {
            "${number(absValue / 1000.0, 2)} А"
        } else {
            "${number(absValue.toDouble(), 0)} мА"
        }
    }

    fun chargeMah(value: Float?): String {
        if (value == null || value <= 0f) return "—"
        return "${number(value.toDouble(), 0)} мА·ч"
    }

    fun energyMwh(value: Float?): String {
        if (value == null || value <= 0f) return "—"
        return "${number(value.toDouble(), 0)} мВт·ч"
    }

    fun mbpsFromKbps(kbps: Int): String {
        if (kbps <= 0) return "—"
        return "${number(kbps / 1000.0, 1)} Мбит/с"
    }

    /** Russian plural picker: plural(2, "ядро", "ядра", "ядер") == "ядра". */
    fun plural(n: Int, one: String, few: String, many: String): String {
        val mod100 = kotlin.math.abs(n) % 100
        val mod10 = mod100 % 10
        return when {
            mod100 in 11..14 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    fun count(n: Int, one: String, few: String, many: String): String = "$n ${plural(n, one, few, many)}"

    /** Parses a CPU list like "0-3,6-7" into a sorted list of core ids. */
    fun parseCpuList(text: String?): List<Int> {
        if (text.isNullOrBlank()) return emptyList()
        val result = sortedSetOf<Int>()
        for (part in text.trim().split(Regex("\\s*,\\s*"))) {
            if (part.isEmpty()) continue
            val dash = part.indexOf('-')
            if (dash > 0) {
                val first = part.substring(0, dash).trim().toIntOrNull() ?: continue
                val last = part.substring(dash + 1).trim().toIntOrNull() ?: continue
                if (first < 0 || last < first || last - first > 512) continue
                for (i in first..last) result.add(i)
            } else {
                part.trim().toIntOrNull()?.takeIf { it >= 0 }?.let(result::add)
            }
        }
        return result.toList()
    }

    /** Decodes ActivityManager.DeviceConfigurationInfo.reqGlEsVersion (e.g. 0x30002 -> "3.2"). */
    fun decodeGlEsVersion(value: Int): String {
        if (value <= 0) return "—"
        val major = (value ushr 16) and 0xFFFF
        val minor = value and 0xFFFF
        if (major == 0) return "—"
        return if (minor == 0) "$major" else "$major.$minor"
    }

    /** Decodes a Vulkan VK_MAKE_VERSION value (major << 22 | minor << 12 | patch). */
    fun decodeVulkanVersion(value: Int): String? {
        if (value <= 0) return null
        val major = value ushr 22
        val minor = (value ushr 12) and 0x3FF
        val patch = value and 0xFFF
        if (major == 0) return null
        return "$major.$minor.$patch"
    }

    fun roundPercent(part: Long, total: Long): Int = (percent(part, total) * 100f).roundToInt()
}
