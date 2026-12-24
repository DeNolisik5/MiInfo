package com.narezany.miinfo.data

import kotlin.math.abs
import kotlin.math.roundToInt

/** Extra data collected through root when the user enables root mode. */
internal data class RootExtras(
    val groups: Map<DeviceSection, List<InfoGroup>> = emptyMap(),
    val coreMin: Map<Int, Long> = emptyMap(),
    val coreMax: Map<Int, Long> = emptyMap(),
    val coreCurrent: Map<Int, Long> = emptyMap(),
    val governors: Map<Int, String> = emptyMap(),
    val socTemperatureC: Float? = null,
    val gpuFrequencyKHz: Long? = null,
)

internal fun readRootExtras(root: RootShell, cpuIds: List<Int>): RootExtras {
    val cpuMin = linkedMapOf<Int, Long>()
    val cpuMax = linkedMapOf<Int, Long>()
    val cpuCur = linkedMapOf<Int, Long>()
    val governors = linkedMapOf<Int, String>()

    val cpuPaths = buildList {
        for (id in cpuIds) {
            val base = "/sys/devices/system/cpu/cpu$id/cpufreq"
            add("$base/cpuinfo_min_freq")
            add("$base/cpuinfo_max_freq")
            add("$base/scaling_cur_freq")
            add("$base/scaling_governor")
        }
    }
    val cpuFiles = root.readFiles(cpuPaths)
    for (id in cpuIds) {
        val base = "/sys/devices/system/cpu/cpu$id/cpufreq"
        parseLong(cpuFiles["$base/cpuinfo_min_freq"])?.let { cpuMin[id] = it }
        parseLong(cpuFiles["$base/cpuinfo_max_freq"])?.let { cpuMax[id] = it }
        parseLong(cpuFiles["$base/scaling_cur_freq"])?.let { cpuCur[id] = it }
        cpuFiles["$base/scaling_governor"]?.trim()?.takeIf { it.isNotBlank() }?.let { governors[id] = it }
    }

    val thermalRaw = root.run(
        "for z in /sys/class/thermal/thermal_zone*; do " +
            "if [ -r \"\$z/temp\" ]; then " +
            "t=\$(cat \"\$z/type\" 2>/dev/null); " +
            "v=\$(cat \"\$z/temp\" 2>/dev/null); " +
            "echo \"\$t|\$v\"; " +
            "fi; done",
        timeoutSeconds = 8L,
    )
    val thermalRows = mutableListOf<InfoRow>()
    var socTemp: Float? = null
    var thermalCount = 0
    thermalRaw?.lineSequence()?.forEach { line ->
        if (thermalCount >= 14) return@forEach
        val parts = line.split('|', limit = 2)
        if (parts.size != 2) return@forEach
        val type = parts[0].trim().ifBlank { "thermal_zone" }
        val raw = parts[1].trim().toDoubleOrNull() ?: return@forEach
        val celsius = when {
            abs(raw) > 1000.0 -> (raw / 1000.0).toFloat()
            abs(raw) > 200.0 -> (raw / 10.0).toFloat()
            else -> raw.toFloat()
        }
        if (celsius !in -60f..200f) return@forEach
        thermalRows += InfoRow(type, Formats.temperature(celsius))
        thermalCount++
        val lower = type.lowercase()
        if (socTemp == null && listOf("cpu", "soc", "tsens", "board", "gpu").any { it in lower }) {
            socTemp = celsius
        }
    }

    val gpuPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
        "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq",
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/kernel/gpu/gpu_freq",
        "/sys/kernel/gpu/gpu_max_clock",
        "/sys/kernel/gpu/gpu_min_clock",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/drm/card0/device/pp_dpm_sclk",
    )
    val gpuLabels = listOf(
        "Текущая частота (kgsl)" to "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "Текущая частота (devfreq)" to "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "Макс. частота (devfreq)" to "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
        "Мин. частота (devfreq)" to "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq",
        "Загрузка GPU" to "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "Частота (gpu sysfs)" to "/sys/kernel/gpu/gpu_freq",
        "Макс. частота (gpu sysfs)" to "/sys/kernel/gpu/gpu_max_clock",
        "Мин. частота (gpu sysfs)" to "/sys/kernel/gpu/gpu_min_clock",
        "Загрузка (gpu sysfs)" to "/sys/kernel/gpu/gpu_busy",
        "Уровни частот (drm)" to "/sys/class/drm/card0/device/pp_dpm_sclk",
    )
    val gpuFiles = root.readFiles(gpuPaths)
    val gpuRows = mutableListOf<InfoRow>()
    var gpuCurrentKHz: Long? = null
    for ((label, path) in gpuLabels) {
        val raw = gpuFiles[path]?.trim()?.takeIf { it.isNotBlank() } ?: continue
        val display = when {
            label.startsWith("Загрузка") -> raw.let { if (it.endsWith("%")) it else "$it%" }
            label.startsWith("Уровни") -> raw.lineSequence().take(5).joinToString(" · ")
            else -> {
                val value = parseLong(raw)
                if (value != null) {
                    val khz = if (value > 10_000_000L) value / 1000L else value
                    if (label.startsWith("Текущая") && gpuCurrentKHz == null) gpuCurrentKHz = khz
                    Formats.freq(khz)
                } else {
                    raw
                }
            }
        }
        gpuRows += InfoRow(label, display)
    }

    val batteryPaths = listOf(
        "/sys/class/power_supply/battery/charge_full",
        "/sys/class/power_supply/battery/charge_full_design",
        "/sys/class/power_supply/battery/current_now",
        "/sys/class/power_supply/battery/voltage_now",
        "/sys/class/power_supply/battery/temp",
        "/sys/class/power_supply/battery/cycle_count",
    )
    val batteryFiles = root.readFiles(batteryPaths)
    val batteryRows = mutableListOf<InfoRow>()
    parseLong(batteryFiles["/sys/class/power_supply/battery/charge_full"])?.let { raw ->
        val mah = if (raw > 100_000L) raw / 1000f else raw.toFloat()
        batteryRows += InfoRow("Полная ёмкость (sysfs)", Formats.chargeMah(mah))
    }
    parseLong(batteryFiles["/sys/class/power_supply/battery/charge_full_design"])?.let { raw ->
        val mah = if (raw > 100_000L) raw / 1000f else raw.toFloat()
        batteryRows += InfoRow("Проектная ёмкость (sysfs)", Formats.chargeMah(mah))
    }
    parseLong(batteryFiles["/sys/class/power_supply/battery/current_now"])?.let { raw ->
        val sign = if (raw < 0) "−" else ""
        val ma = abs(raw) / 1000f
        batteryRows += InfoRow("Ток (sysfs)", sign + Formats.current(ma))
    }
    parseLong(batteryFiles["/sys/class/power_supply/battery/voltage_now"])?.let { raw ->
        val mv = if (raw > 100_000L) raw / 1000L else raw
        batteryRows += InfoRow("Напряжение (sysfs)", "${Formats.number(mv / 1000.0, 2)} В")
    }
    parseLong(batteryFiles["/sys/class/power_supply/battery/temp"])?.let { raw ->
        val celsius = if (raw > 1000L) raw / 1000f else if (raw > 200L) raw / 10f else raw.toFloat()
        batteryRows += InfoRow("Температура (sysfs)", Formats.temperature(celsius))
    }
    parseLong(batteryFiles["/sys/class/power_supply/battery/cycle_count"])?.let { raw ->
        batteryRows += InfoRow("Циклы заряда", raw.toString())
    }

    val selinuxRaw = root.run("getenforce")?.trim()?.takeIf { it.isNotBlank() }
    val selinuxLabel = when (selinuxRaw?.lowercase()) {
        "enforcing" -> "Enforcing (принудительный)"
        "permissive" -> "Permissive (разрешённый)"
        "disabled" -> "Disabled (отключён)"
        else -> selinuxRaw ?: "—"
    }
    val rootUser = root.run("id")?.trim()?.takeIf { it.isNotBlank() } ?: "—"
    val cmdline = rootFilesRead(root, listOf("/proc/cmdline", "/proc/version", "/proc/swaps"))
    val cmdlineText = cmdline["/proc/cmdline"]?.trim()?.takeIf { it.isNotBlank() }
    val procVersion = cmdline["/proc/version"]?.trim()?.takeIf { it.isNotBlank() }

    val deviceRootRows = buildList {
        add(InfoRow("SELinux (root)", selinuxLabel))
        add(InfoRow("Пользователь (root)", rootUser))
        if (cmdlineText != null) {
            add(InfoRow("Командная строка ядра", cmdlineText.take(240) + if (cmdlineText.length > 240) "…" else ""))
        }
        if (procVersion != null) {
            add(InfoRow("/proc/version (root)", procVersion.take(240)))
        }
        add(InfoRow("Доступ root", "Получен"))
    }

    val memoryRootRows = buildList {
        val swaps = cmdline["/proc/swaps"]?.lineSequence()?.drop(1)?.filter { it.isNotBlank() }?.take(6)?.toList().orEmpty()
        for (line in swaps) {
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size >= 4) {
                val sizeKb = cols[2].toLongOrNull()
                val usedKb = cols[3].toLongOrNull()
                val label = if (cols[0].contains("zram")) "ZRAM-подкачка" else "Swap: ${cols[0]}"
                if (sizeKb != null && usedKb != null) {
                    add(InfoRow(label, "${Formats.bytes(usedKb * 1024L)} из ${Formats.bytes(sizeKb * 1024L)}"))
                }
            }
        }
    }

    val mountsRaw = root.run("head -n 120 /proc/mounts", timeoutSeconds = 6L)
    val storageRootRows = buildList {
        val mounts = linkedMapOf<String, String>()
        mountsRaw?.lineSequence()?.forEach { line ->
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size >= 4) {
                mounts[cols[1]] = "${cols[2]} · ${cols[3].split(',').take(2).joinToString(",")}"
            }
        }
        for (mountPoint in listOf("/data", "/system", "/vendor", "/product", "/metadata", "/cache", "/proc", "/sys")) {
            val value = mounts[mountPoint] ?: continue
            add(InfoRow(mountPoint, value))
        }
        val count = mountsRaw?.lineSequence()?.count { it.isNotBlank() } ?: 0
        if (count > 0) add(InfoRow("Всего монтирований", count.toString()))
    }

    val groups: Map<DeviceSection, List<InfoGroup>> = buildMap {
        val cpuGroups = mutableListOf<InfoGroup>()
        val cpuRows = buildList {
            for (id in cpuIds) {
                val min = cpuMin[id]
                val max = cpuMax[id]
                val cur = cpuCur[id]
                val gov = governors[id]
                val range = when {
                    min != null && max != null -> "${Formats.freq(min)} – ${Formats.freq(max)}"
                    max != null -> "до ${Formats.freq(max)}"
                    else -> "—"
                }
                val parts = buildList {
                    add(range)
                    if (cur != null) add("сейчас ${Formats.freq(cur)}")
                    if (!gov.isNullOrBlank()) add(gov)
                }
                add(InfoRow("Ядро $id", parts.joinToString(" · ")))
            }
        }
        if (cpuRows.isNotEmpty()) cpuGroups += InfoGroup("Точные данные CPU (root)", cpuRows)
        if (thermalRows.isNotEmpty()) cpuGroups += InfoGroup("Термические зоны (root)", thermalRows)
        if (cpuGroups.isNotEmpty()) put(DeviceSection.CPU, cpuGroups)
        put(DeviceSection.DEVICE, listOf(InfoGroup("Root и ядро", deviceRootRows)))
        if (gpuRows.isNotEmpty()) put(DeviceSection.GPU, listOf(InfoGroup("Графика (root sysfs)", gpuRows)))
        if (batteryRows.isNotEmpty()) put(DeviceSection.BATTERY, listOf(InfoGroup("Батарея (root sysfs)", batteryRows)))
        if (memoryRootRows.isNotEmpty()) put(DeviceSection.MEMORY, listOf(InfoGroup("Подкачка (root)", memoryRootRows)))
        if (storageRootRows.isNotEmpty()) put(DeviceSection.STORAGE, listOf(InfoGroup("Монтирование (root)", storageRootRows)))
    }

    return RootExtras(
        groups = groups,
        coreMin = cpuMin,
        coreMax = cpuMax,
        coreCurrent = cpuCur,
        governors = governors,
        socTemperatureC = socTemp,
        gpuFrequencyKHz = gpuCurrentKHz,
    )
}

private fun rootFilesRead(root: RootShell, paths: List<String>): Map<String, String> = root.readFiles(paths)

private fun parseLong(raw: String?): Long? =
    raw?.trim()?.lineSequence()?.firstOrNull()?.trim()?.toLongOrNull()?.takeIf { it != 0L }

internal data class RootLiveData(
    val coreFreqKHz: List<Long?>,
    val socTemperatureC: Float?,
    val gpuFrequencyKHz: Long?,
)

internal fun readRootLive(root: RootShell, cpuIds: List<Int>): RootLiveData {
    if (cpuIds.isEmpty()) return RootLiveData(emptyList(), null, null)
    val ids = cpuIds.joinToString(" ")
    // One su invocation per live tick: CPU frequencies, thermal zones and GPU clock together.
    val command = "for id in $ids; do " +
        "echo \"===CORE:\$id===\"; " +
        "cat /sys/devices/system/cpu/cpu\$id/cpufreq/scaling_cur_freq 2>/dev/null; " +
        "done; " +
        "for z in /sys/class/thermal/thermal_zone*; do " +
        "t=\$(cat \"\$z/type\" 2>/dev/null); v=\$(cat \"\$z/temp\" 2>/dev/null); " +
        "echo \"===THERMAL:\$t===\"; echo \"\$v\"; done; " +
        "echo \"===GPU===\"; " +
        "cat /sys/class/kgsl/kgsl-3d0/gpuclk 2>/dev/null; " +
        "cat /sys/class/kgsl/kgsl-3d0/devfreq/cur_freq 2>/dev/null; " +
        "cat /sys/kernel/gpu/gpu_freq 2>/dev/null"
    val raw = root.run(command, timeoutSeconds = 3L)
        ?: return RootLiveData(cpuIds.map { null }, null, null)
    val freqsById = mutableMapOf<Int, Long>()
    var currentCore: Int? = null
    var thermalType: String? = null
    var readingGpu = false
    var temp: Float? = null
    var gpuKHz: Long? = null
    for (line in raw.lineSequence()) {
        val trimmed = line.trim()
        when {
            trimmed.startsWith("===CORE:") && trimmed.endsWith("===") -> {
                currentCore = trimmed.removePrefix("===CORE:").removeSuffix("===").toIntOrNull()
                thermalType = null
                readingGpu = false
            }
            trimmed.startsWith("===THERMAL:") && trimmed.endsWith("===") -> {
                currentCore = null
                readingGpu = false
                thermalType = trimmed.removePrefix("===THERMAL:").removeSuffix("===")
            }
            trimmed == "===GPU===" -> {
                currentCore = null
                thermalType = null
                readingGpu = true
            }
            trimmed.isNotEmpty() -> {
                val coreId = currentCore
                if (coreId != null) {
                    trimmed.toLongOrNull()?.takeIf { it > 0L }?.let { freqsById[coreId] = it }
                } else if (readingGpu) {
                    if (gpuKHz == null) {
                        val value = trimmed.toLongOrNull()?.takeIf { it > 0L }
                        if (value != null) gpuKHz = if (value > 10_000_000L) value / 1000L else value
                    }
                } else if (temp == null) {
                    val type = thermalType?.lowercase()
                    val value = trimmed.toDoubleOrNull()
                    if (type != null && isSocThermalType(type) && value != null) {
                        val celsius = when {
                            abs(value) > 1000.0 -> (value / 1000.0).toFloat()
                            abs(value) > 200.0 -> (value / 10.0).toFloat()
                            else -> value.toFloat()
                        }
                        if (celsius in -60f..200f) temp = celsius
                    }
                }
            }
        }
    }
    return RootLiveData(
        coreFreqKHz = cpuIds.map { freqsById[it] },
        socTemperatureC = temp,
        gpuFrequencyKHz = gpuKHz,
    )
}

private fun isSocThermalType(type: String): Boolean =
    listOf("cpu", "soc", "tsens", "board", "gpu").any { it in type }
