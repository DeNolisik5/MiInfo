package com.narezany.miinfo.data

import android.app.ActivityManager
import android.content.Context
import android.app.usage.StorageStatsManager
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class MemoryRead(
    val summary: MemorySummary,
    val groups: List<InfoGroup>,
    val summaryText: String,
)

internal data class StorageRead(
    val volumes: List<StorageVolumeInfo>,
    val groups: List<InfoGroup>,
    val primaryTotalBytes: Long,
    val primaryFreeBytes: Long,
    val summaryText: String,
)

internal data class BatteryRead(
    val info: BatteryInfo,
    val groups: List<InfoGroup>,
    val summaryText: String,
)

internal data class DisplayRead(
    val groups: List<InfoGroup>,
    val summaryText: String,
    val resolution: String,
    val refreshRateText: String,
)

internal data class CameraRead(
    val cameras: List<CameraInfo>,
    val groups: List<InfoGroup>,
    val summaryText: String,
)

internal data class SensorRead(
    val sensors: List<SensorInfo>,
    val summaryText: String,
)

internal data class SimpleSection(
    val groups: List<InfoGroup>,
    val summaryText: String,
)

// ---------------------------------------------------------------------------
// Memory
// ---------------------------------------------------------------------------

internal fun readMemory(am: ActivityManager): MemoryRead {
    val mi = ActivityManager.MemoryInfo()
    runCatching { am.getMemoryInfo(mi) }
    val proc = readProcMemInfo()

    val total = mi.totalMem.takeIf { it > 0L } ?: proc["MemTotal"] ?: 0L
    val available = mi.availMem.takeIf { it > 0L } ?: proc["MemAvailable"] ?: 0L
    val used = (total - available).coerceAtLeast(0L)
    val memory = MemorySummary(total, available, mi.threshold, mi.lowMemory)

    val mainRows = buildList {
        add(InfoRow("Всего ОЗУ", Formats.bytes(total)))
        add(InfoRow("Использовано", Formats.bytes(used)))
        add(InfoRow("Доступно", Formats.bytes(available)))
        add(InfoRow("Занято", "${(Formats.percent(used, total) * 100f).roundToInt()}%"))
        if (mi.threshold > 0L) add(InfoRow("Порог низкой памяти", Formats.bytes(mi.threshold)))
        add(InfoRow("Режим низкой памяти", if (mi.lowMemory) "Да" else "Нет"))
    }

    val procRows = buildList {
        proc["MemFree"]?.let { add(InfoRow("Свободно (MemFree)", Formats.bytes(it))) }
        proc["MemAvailable"]?.let { add(InfoRow("Доступно (MemAvailable)", Formats.bytes(it))) }
        proc["Buffers"]?.let { add(InfoRow("Буферы (Buffers)", Formats.bytes(it))) }
        proc["Cached"]?.let { add(InfoRow("Кэш (Cached)", Formats.bytes(it))) }
        proc["SReclaimable"]?.let { add(InfoRow("Освобождаемая память (SReclaimable)", Formats.bytes(it))) }
        proc["Shmem"]?.let { add(InfoRow("Разделяемая память (Shmem)", Formats.bytes(it))) }
        val swapTotal = proc["SwapTotal"] ?: 0L
        val swapFree = proc["SwapFree"] ?: 0L
        if (swapTotal > 0L) {
            add(InfoRow("Swap всего", Formats.bytes(swapTotal)))
            add(InfoRow("Swap свободно", Formats.bytes(swapFree)))
            add(InfoRow("Swap занято", Formats.bytes((swapTotal - swapFree).coerceAtLeast(0L))))
        }
    }

    val groups = buildList {
        add(InfoGroup("Оперативная память", mainRows))
        if (procRows.isNotEmpty()) add(InfoGroup("Из /proc/meminfo", procRows))
    }

    return MemoryRead(
        summary = memory,
        groups = groups,
        summaryText = Formats.bytesPair(used, total),
    )
}

private fun readProcMemInfo(): Map<String, Long> {
    val text = readTextFile("/proc/meminfo") ?: return emptyMap()
    val result = linkedMapOf<String, Long>()
    for (rawLine in text.lineSequence()) {
        val colon = rawLine.indexOf(':')
        if (colon <= 0) continue
        val key = rawLine.substring(0, colon).trim()
        val parts = rawLine.substring(colon + 1).trim().split(Regex("\\s+"))
        val value = parts.firstOrNull()?.toLongOrNull() ?: continue
        val bytes = when (parts.getOrNull(1)?.lowercase(Locale.ROOT)) {
            "kb" -> value * 1024L
            "mb" -> value * 1024L * 1024L
            else -> value
        }
        result[key] = bytes
    }
    return result
}

// ---------------------------------------------------------------------------
// Storage
// ---------------------------------------------------------------------------

internal fun readStorage(ctx: Context): StorageRead {
    val sm = runCatching { ctx.getSystemService(Context.STORAGE_SERVICE) as? StorageManager }.getOrNull()
    val stats = runCatching { ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager }.getOrNull()
    val publicVolumes = runCatching { sm?.storageVolumes }.getOrNull().orEmpty()

    val volumes = mutableListOf<StorageVolumeInfo>()
    var primaryTotal = 0L
    var primaryFree = 0L

    for (vol in publicVolumes) {
        val mounted = vol.state == Environment.MEDIA_MOUNTED || vol.state == Environment.MEDIA_MOUNTED_READ_ONLY
        var total = 0L
        var free = 0L

        if (mounted) {
            if (stats != null) {
                if (vol.isPrimary) {
                    total = runCatching { stats.getTotalBytes(StorageManager.UUID_DEFAULT) }.getOrDefault(0L)
                    free = runCatching { stats.getFreeBytes(StorageManager.UUID_DEFAULT) }.getOrDefault(0L)
                } else {
                    val uuid = vol.uuid?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                    if (uuid != null) {
                        total = runCatching { stats.getTotalBytes(uuid) }.getOrDefault(0L)
                        free = runCatching { stats.getFreeBytes(uuid) }.getOrDefault(0L)
                    }
                }
            }
            if (total <= 0L) {
                val dir = storageVolumeDirectory(vol)
                val stat = if (dir != null) runCatching { StatFs(dir.path) }.getOrNull() else null
                if (stat != null) {
                    total = stat.totalBytes
                    free = stat.availableBytes
                }
            }
        }
        if (total > 0L) free = free.coerceIn(0L, total)

        val description = runCatching { vol.getDescription(ctx) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: if (vol.isPrimary) "Внутренний накопитель" else "Съёмный накопитель"
        val kind = if (vol.isPrimary) "основной" else "дополнительный"
        val media = if (vol.isRemovable) "съёмный" else "встроенный"
        val stateLabel = storageStateLabel(vol.state)
        val subtitle = if (mounted) "$kind · $media" else "$kind · $media · $stateLabel"

        volumes += StorageVolumeInfo(
            title = description,
            subtitle = subtitle,
            totalBytes = total,
            freeBytes = free,
            removable = vol.isRemovable,
            mounted = mounted,
        )
        if (vol.isPrimary) {
            primaryTotal = total
            primaryFree = free
        }
    }

    // Emergency fallback for devices/OEMs where StorageManager returns no public volumes.
    if (volumes.isEmpty()) {
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        if (stat != null) {
            primaryTotal = stat.totalBytes
            primaryFree = stat.availableBytes
            volumes += StorageVolumeInfo(
                title = "Внутренний накопитель",
                subtitle = "основной · встроенный",
                totalBytes = primaryTotal,
                freeBytes = primaryFree,
                removable = false,
                mounted = true,
            )
        }
    }

    val rows = mutableListOf<InfoRow>()
    for (volume in volumes) {
        val value = if (volume.mounted && volume.totalBytes > 0L) {
            "${Formats.bytes(volume.usedBytes)} из ${Formats.bytes(volume.totalBytes)}"
        } else {
            "Недоступно"
        }
        rows += InfoRow(volume.title, value)
    }
    val dataStat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
    if (dataStat != null) {
        val dataUsed = (dataStat.totalBytes - dataStat.availableBytes).coerceAtLeast(0L)
        rows += InfoRow("Раздел данных (/data)", "${Formats.bytes(dataUsed)} из ${Formats.bytes(dataStat.totalBytes)}")
    }

    val summaryText = if (primaryTotal > 0L) {
        Formats.bytesPair((primaryTotal - primaryFree).coerceAtLeast(0L), primaryTotal)
    } else {
        "—"
    }
    return StorageRead(
        volumes = volumes,
        groups = listOf(InfoGroup("Накопители", rows)),
        primaryTotalBytes = primaryTotal,
        primaryFreeBytes = primaryFree,
        summaryText = summaryText,
    )
}

private fun storageVolumeDirectory(vol: StorageVolume): File? {
    if (vol.isPrimary) return Environment.getDataDirectory()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return runCatching { vol.directory }.getOrNull()
    }
    return null
}

private fun storageStateLabel(state: String?): String = when (state) {
    Environment.MEDIA_MOUNTED -> "смонтирован"
    Environment.MEDIA_MOUNTED_READ_ONLY -> "только чтение"
    Environment.MEDIA_UNMOUNTED -> "не смонтирован"
    Environment.MEDIA_REMOVED -> "извлечён"
    Environment.MEDIA_BAD_REMOVAL -> "извлечён некорректно"
    Environment.MEDIA_SHARED -> "общий доступ"
    Environment.MEDIA_CHECKING -> "проверка"
    Environment.MEDIA_UNMOUNTABLE -> "не монтируется"
    Environment.MEDIA_EJECTING -> "извлечение"
    Environment.MEDIA_NOFS -> "нет файловой системы"
    else -> state?.takeIf { it.isNotBlank() } ?: "нет данных"
}

// ---------------------------------------------------------------------------
// Battery
// ---------------------------------------------------------------------------

private data class BatteryReading(
    val percent: Int,
    val charging: Boolean,
    val statusInt: Int,
    val healthInt: Int,
    val pluggedInt: Int,
    val temperatureC: Float?,
    val voltageMv: Int?,
    val technology: String?,
    val present: Boolean,
    val currentMa: Float?,
    val chargeCounterMah: Float?,
    val estimatedCapacityMah: Float?,
    val energyRemainingMwh: Float?,
)

private fun readBatteryReading(ctx: Context): BatteryReading {
    val bm = runCatching { ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager }.getOrNull()
    val intent = runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()

    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    var percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else -1
    val propertyCapacity = if (bm != null) {
        runCatching { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }.getOrDefault(Int.MIN_VALUE)
    } else {
        Int.MIN_VALUE
    }
    if (percent !in 0..100 && propertyCapacity in 0..100) percent = propertyCapacity
    val safePercent = percent.coerceIn(0, 100).takeIf { percent >= 0 } ?: 0

    val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
    val pluggedInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    val temperatureTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
    val charging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING
    val temperature = if (temperatureTenths != Int.MIN_VALUE) temperatureTenths / 10f else null
    val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }
    val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }
    val present = intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true

    val currentUa = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
    val currentMa = currentUa?.takeIf { it != Int.MIN_VALUE && it != 0 }?.let { abs(it) / 1000f }

    val chargeUah = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) }
        .getOrNull()
        ?.takeIf { it != Int.MIN_VALUE && it > 0 }
    val chargeMah = chargeUah?.let { it / 1000f }
    val estimatedCapacityMah = if (chargeMah != null && safePercent in 1..100) {
        chargeMah * 100f / safePercent
    } else {
        null
    }

    val energyNwh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER) }
            .getOrNull()
            ?.takeIf { it != Int.MIN_VALUE && it > 0 }
    } else {
        null
    }
    val energyMwh = energyNwh?.let { it / 1_000_000f }

    return BatteryReading(
        percent = safePercent,
        charging = charging,
        statusInt = statusInt,
        healthInt = healthInt,
        pluggedInt = pluggedInt,
        temperatureC = temperature,
        voltageMv = voltageMv,
        technology = technology,
        present = present,
        currentMa = currentMa,
        chargeCounterMah = chargeMah,
        estimatedCapacityMah = estimatedCapacityMah,
        energyRemainingMwh = energyMwh,
    )
}

internal fun readLiveStats(ctx: Context, am: ActivityManager, cpuReader: CpuReader, cores: List<CoreInfo>): LiveStats {
    val battery = readBatteryReading(ctx)
    val mi = ActivityManager.MemoryInfo()
    runCatching { am.getMemoryInfo(mi) }
    val current = cpuReader.readCurrentFrequencies(cores.map { it.index })
    return LiveStats(
        batteryPercent = battery.percent,
        batteryCharging = battery.charging,
        batteryTemperatureC = battery.temperatureC,
        ramUsedBytes = (mi.totalMem - mi.availMem).coerceAtLeast(0L),
        ramTotalBytes = mi.totalMem,
        coreCurrentKHz = current,
        loadAverage = cpuReader.readLoadAverage(),
        batteryStatus = batteryStatusLabel(battery.statusInt),
        batteryPlugged = batteryPluggedLabel(battery.pluggedInt),
        batteryHealth = batteryHealthLabel(battery.healthInt),
        batteryVoltageMv = battery.voltageMv,
        batteryCurrentMa = battery.currentMa,
        batteryChargeCounterMah = battery.chargeCounterMah,
        batteryEstimatedCapacityMah = battery.estimatedCapacityMah,
        batteryEnergyRemainingMwh = battery.energyRemainingMwh,
    )
}

internal fun readBattery(ctx: Context): BatteryRead {
    val reading = readBatteryReading(ctx)
    val info = BatteryInfo(
        percent = reading.percent,
        status = batteryStatusLabel(reading.statusInt),
        health = batteryHealthLabel(reading.healthInt),
        plugged = batteryPluggedLabel(reading.pluggedInt),
        temperatureC = reading.temperatureC,
        voltageMv = reading.voltageMv,
        technology = reading.technology,
        currentMa = reading.currentMa,
        chargeCounterMah = reading.chargeCounterMah,
        estimatedCapacityMah = reading.estimatedCapacityMah,
        energyRemainingMwh = reading.energyRemainingMwh,
        charging = reading.charging,
        present = reading.present,
    )
    return BatteryRead(
        info = info,
        groups = listOf(InfoGroup("Батарея", batteryRows(info))),
        summaryText = batterySummary(info),
    )
}

internal fun batteryRows(info: BatteryInfo): List<InfoRow> = buildList {
    add(InfoRow("Уровень заряда", "${info.percent}%"))
    add(InfoRow("Статус", info.status))
    add(InfoRow("Питание", info.plugged))
    add(InfoRow("Здоровье", info.health))
    add(InfoRow("Температура", Formats.temperature(info.temperatureC)))
    info.voltageMv?.let { add(InfoRow("Напряжение", "${Formats.number(it / 1000.0, 2)} В")) }
    info.currentMa?.let {
        val direction = when {
            info.charging -> " (зарядка)"
            info.status == "Разряжается" && info.plugged == "От сети не питается" -> " (разряд)"
            else -> ""
        }
        add(InfoRow("Ток батареи", Formats.current(it) + direction))
    }
    info.chargeCounterMah?.let { add(InfoRow("Счётчик заряда", Formats.chargeMah(it))) }
    info.estimatedCapacityMah?.let { add(InfoRow("Оценка ёмкости", "≈ ${Formats.chargeMah(it)}")) }
    info.energyRemainingMwh?.let { add(InfoRow("Остаток энергии", Formats.energyMwh(it))) }
    add(InfoRow("Технология", info.technology ?: "—"))
    add(InfoRow("Батарея присутствует", if (info.present) "Да" else "Нет"))
}

internal fun batterySummary(info: BatteryInfo): String {
    val state = if (info.charging) "заряжается" else info.status.lowercase(Locale.getDefault())
    return "${info.percent}% · $state"
}

internal fun SystemSnapshot.sectionSummary(section: DeviceSection, live: LiveStats?): String =
    if (section == DeviceSection.BATTERY) {
        batterySummary(battery.withLive(live))
    } else {
        sectionSummaries[section].orEmpty()
    }

private fun batteryStatusLabel(status: Int): String = when (status) {
    BatteryManager.BATTERY_STATUS_CHARGING -> "Заряжается"
    BatteryManager.BATTERY_STATUS_DISCHARGING -> "Разряжается"
    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Не заряжается"
    BatteryManager.BATTERY_STATUS_FULL -> "Заряжено"
    else -> "Неизвестно"
}

private fun batteryHealthLabel(health: Int): String = when (health) {
    BatteryManager.BATTERY_HEALTH_GOOD -> "Хорошее"
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Перегрев"
    BatteryManager.BATTERY_HEALTH_DEAD -> "Неисправна"
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Перенапряжение"
    BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Сбой"
    BatteryManager.BATTERY_HEALTH_COLD -> "Переохлаждение"
    else -> "Неизвестно"
}

private fun batteryPluggedLabel(plugged: Int): String = when (plugged) {
    0 -> "От сети не питается"
    BatteryManager.BATTERY_PLUGGED_AC -> "Сеть переменного тока"
    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Беспроводная зарядка"
    4 -> "Док-станция"
    else -> "Неизвестно"
}

// ---------------------------------------------------------------------------
// Display
// ---------------------------------------------------------------------------

@Suppress("DEPRECATION")
internal fun readDisplay(ctx: Context): DisplayRead {
    val wm = runCatching { ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager }.getOrNull()
    val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching { ctx.display }.getOrNull() ?: runCatching { wm?.defaultDisplay }.getOrNull()
    } else {
        runCatching { wm?.defaultDisplay }.getOrNull()
    }

    var widthPx = 0
    var heightPx = 0
    if (display != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val mode = runCatching { display.mode }.getOrNull()
        if (mode != null && mode.physicalWidth > 0 && mode.physicalHeight > 0) {
            widthPx = mode.physicalWidth
            heightPx = mode.physicalHeight
        }
    }
    if (widthPx <= 0 || heightPx <= 0) {
        val real = DisplayMetrics()
        if (display != null) runCatching { display.getRealMetrics(real) }
        widthPx = real.widthPixels
        heightPx = real.heightPixels
    }
    if (widthPx <= 0 || heightPx <= 0) {
        val metrics = ctx.resources.displayMetrics
        widthPx = metrics.widthPixels
        heightPx = metrics.heightPixels
    }

    val resources = ctx.resources
    val metrics = resources.displayMetrics
    val xdpi = metrics.xdpi.takeIf { it > 0f && it.isFinite() }
    val ydpi = metrics.ydpi.takeIf { it > 0f && it.isFinite() }
    val diagonalInches = if (xdpi != null && ydpi != null) {
        sqrt((widthPx / xdpi).toDouble() * (widthPx / xdpi) + (heightPx / ydpi).toDouble() * (heightPx / ydpi))
    } else {
        0.0
    }

    val modes = runCatching { display?.supportedModes }.getOrNull()?.toList().orEmpty()
    val refreshRates = modes.map { it.refreshRate }.filter { it > 0f }
    val refreshRate = runCatching { display?.refreshRate }.getOrNull()?.takeIf { it > 0f }
        ?: refreshRates.maxOrNull()
        ?: 60f

    val modesByResolution = linkedMapOf<String, MutableList<Float>>()
    for (mode in modes) {
        val key = "${mode.physicalWidth} × ${mode.physicalHeight}"
        val list = modesByResolution.getOrPut(key) { mutableListOf() }
        if (list.none { abs(it - mode.refreshRate) < 0.4f }) list.add(mode.refreshRate)
    }
    val modeRows = modesByResolution.entries.take(12).map { (resolution, rates) ->
        InfoRow(
            label = resolution,
            value = rates.sorted().joinToString(", ") { Formats.number(it.toDouble(), 0) + " Гц" },
        )
    }

    val hdrTypes = runCatching { display?.hdrCapabilities?.supportedHdrTypes }.getOrNull()?.toList().orEmpty()
    val hdrLabel = if (hdrTypes.isEmpty()) {
        "Нет"
    } else {
        hdrTypes.map { hdrTypeLabel(it) }.distinct().joinToString(", ")
    }

    val brightness = runCatching {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrNull()?.takeIf { it >= 0 }
    val brightnessMode = runCatching {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
    }.getOrNull()
    val brightnessLabel = if (brightness == null) {
        "—"
    } else {
        val percent = if (brightness <= 255) {
            (brightness * 100f / 255f).roundToInt().coerceIn(0, 100)
        } else {
            (brightness * 100f / 1023f).roundToInt().coerceIn(0, 100)
        }
        val mode = when (brightnessMode) {
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC -> "авто"
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL -> "вручную"
            else -> null
        }
        if (mode != null) "$percent% ($mode)" else "$percent%"
    }

    val configuration = resources.configuration
    val isDark = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val orientation = when (configuration.orientation) {
        Configuration.ORIENTATION_LANDSCAPE -> "Альбомная"
        Configuration.ORIENTATION_PORTRAIT -> "Портретная"
        else -> "—"
    }
    val windowDp = "${configuration.screenWidthDp} × ${configuration.screenHeightDp} dp"
    val fontScale = configuration.fontScale

    val resolutionText = "$widthPx × $heightPx"
    val refreshText = Formats.hz(refreshRate)

    val mainRows = buildList {
        add(InfoRow("Разрешение", "$resolutionText px"))
        add(InfoRow("Плотность", "${metrics.densityDpi} dpi (${Formats.number(metrics.density.toDouble(), 2)}×)"))
        if (diagonalInches > 0.0) add(InfoRow("Диагональ", "${Formats.number(diagonalInches, 2)}″"))
        add(InfoRow("Частота обновления", refreshText))
        if (refreshRates.isNotEmpty()) {
            val unique = refreshRates.map { Formats.number(it.toDouble(), 0) }.distinct().sorted()
            if (unique.size > 1) add(InfoRow("Доступные частоты", unique.joinToString(", ") { "$it Гц" }))
        }
        add(InfoRow("HDR", hdrLabel))
        add(InfoRow("Яркость", brightnessLabel))
        add(InfoRow("Размер окна", windowDp))
    }
    val interfaceRows = listOf(
        InfoRow("Ориентация", orientation),
        InfoRow("Масштаб шрифта", "${(fontScale * 100f).roundToInt()}%"),
        InfoRow("Тёмная тема системы", if (isDark) "Да" else "Нет"),
        InfoRow("UI Mode", if (isDark) "night" else "notnight"),
    )

    val groups = buildList {
        add(InfoGroup("Экран", mainRows))
        if (modeRows.isNotEmpty()) add(InfoGroup("Режимы экрана", modeRows))
        add(InfoGroup("Интерфейс", interfaceRows))
    }

    return DisplayRead(
        groups = groups,
        summaryText = "$resolutionText · $refreshText",
        resolution = resolutionText,
        refreshRateText = refreshText,
    )
}

private fun hdrTypeLabel(type: Int): String = when (type) {
    Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
    Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
    Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
    Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
    else -> "Тип $type"
}

// ---------------------------------------------------------------------------
// Network
// ---------------------------------------------------------------------------

@Suppress("DEPRECATION")
internal fun readNetwork(ctx: Context): SimpleSection {
    val cm = runCatching { ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
    val network = runCatching { cm?.activeNetwork }.getOrNull()
    val caps = if (network != null) runCatching { cm?.getNetworkCapabilities(network) }.getOrNull() else null
    val lp = if (network != null) runCatching { cm?.getLinkProperties(network) }.getOrNull() else null

    val airplaneOn = runCatching {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    }.getOrDefault(false)

    val transports = buildList {
        if (caps != null) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Мобильная сеть")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) add("Bluetooth")
        }
    }

    if (caps == null || lp == null) {
        val rows = listOf(
            InfoRow("Состояние", "Нет активного подключения"),
            InfoRow("Режим полёта", if (airplaneOn) "Включён" else "Выключен"),
        )
        return SimpleSection(
            groups = listOf(InfoGroup("Подключение", rows)),
            summaryText = "Нет сети",
        )
    }

    val linkAddresses = lp.linkAddresses
    val ipv4 = linkAddresses.filter { it.address is Inet4Address }.map { "${it.address.hostAddress}/${it.prefixLength}" }
    val ipv6 = linkAddresses.filter { it.address is Inet6Address }.map { "${it.address.hostAddress}/${it.prefixLength}" }
    val gateways = lp.routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway?.hostAddress }.distinct()
    val dns = lp.dnsServers.mapNotNull { it.hostAddress }.filter { it.isNotBlank() }
    val firstIpv4 = linkAddresses.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
    val transportsLabel = transports.ifEmpty { listOf("Другое") }.joinToString(" + ")

    val connectionRows = buildList {
        add(InfoRow("Тип подключения", transportsLabel))
        add(InfoRow("Интернет", if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) "Да" else "Нет"))
        add(InfoRow("Проверено системой", if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "Да" else "Нет"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            add(
                InfoRow(
                    "Лимитный трафик",
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) "Нет" else "Да",
                ),
            )
        }
        add(InfoRow("VPN", if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) "Да" else "Нет"))
        add(InfoRow("Загрузка (оценка)", Formats.mbpsFromKbps(caps.linkDownstreamBandwidthKbps)))
        add(InfoRow("Отдача (оценка)", Formats.mbpsFromKbps(caps.linkUpstreamBandwidthKbps)))
        add(InfoRow("Режим полёта", if (airplaneOn) "Включён" else "Выключен"))
    }

    val linkRows = buildList {
        lp.interfaceName?.takeIf { it.isNotBlank() }?.let { add(InfoRow("Интерфейс", it)) }
        if (ipv4.isNotEmpty()) add(InfoRow("IPv4", ipv4.joinToString(", ")))
        if (ipv6.isNotEmpty()) add(InfoRow("IPv6", ipv6.take(3).joinToString(", ")))
        if (gateways.isNotEmpty()) add(InfoRow("Шлюз", gateways.joinToString(", ")))
        if (dns.isNotEmpty()) add(InfoRow("DNS", dns.joinToString(", ")))
        if (lp.mtu > 0) add(InfoRow("MTU", "${lp.mtu} Б"))
        lp.domains?.takeIf { it.isNotBlank() }?.let { add(InfoRow("Домены", it)) }
    }

    val wifiRows = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
        val wifi = runCatching { ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }.getOrNull()
        val info = runCatching { wifi?.connectionInfo }.getOrNull()
        if (info != null) {
            buildList {
                val rawSsid = info.ssid?.trim('"').orEmpty()
                val ssid = if (rawSsid.isBlank() || rawSsid.contains("unknown", ignoreCase = true) || rawSsid.startsWith("<")) {
                    "Скрыта (нужен доступ к геолокации)"
                } else {
                    rawSsid
                }
                add(InfoRow("Сеть (SSID)", ssid))
                if (info.rssi in -120..-1) add(InfoRow("Уровень сигнала", "${info.rssi} дБм"))
                if (info.linkSpeed > 0) add(InfoRow("Скорость подключения", "${info.linkSpeed} Мбит/с"))
                if (info.frequency > 0) add(InfoRow("Частота и канал", wifiBandChannel(info.frequency)))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val standard = runCatching { info.wifiStandard }.getOrNull()
                    add(InfoRow("Стандарт Wi-Fi", wifiStandardLabel(standard)))
                }
            }
        } else {
            emptyList()
        }
    } else {
        emptyList()
    }

    val mobileRows = run {
        val tm = runCatching { ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager }.getOrNull() ?: return@run emptyList()
        val simState = runCatching { tm.simState }.getOrNull() ?: TelephonyManager.SIM_STATE_UNKNOWN
        val operator = runCatching { tm.networkOperatorName }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: runCatching { tm.simOperatorName }.getOrNull()?.takeIf { it.isNotBlank() }
        val cellularActive = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        if (!cellularActive && operator == null && simState != TelephonyManager.SIM_STATE_READY) return@run emptyList()
        buildList {
            if (operator != null) add(InfoRow("Оператор", operator))
            add(InfoRow("SIM-карта", simStateLabel(simState)))
            val networkType = runCatching { tm.dataNetworkType }.getOrNull()
            if (cellularActive) {
                add(InfoRow("Сеть передачи данных", networkTypeName(networkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN)))
            }
        }
    }

    val groups = buildList {
        add(InfoGroup("Подключение", connectionRows))
        if (linkRows.isNotEmpty()) add(InfoGroup("Параметры сети", linkRows))
        if (wifiRows.isNotEmpty()) add(InfoGroup("Wi-Fi", wifiRows))
        if (mobileRows.isNotEmpty()) add(InfoGroup("Мобильная сеть", mobileRows))
    }

    val summaryText = when {
        firstIpv4 != null -> "${transports.firstOrNull() ?: "Сеть"} · $firstIpv4"
        else -> transports.firstOrNull() ?: "Подключение активно"
    }
    return SimpleSection(groups, summaryText)
}

private fun wifiBandChannel(freqMhz: Int): String {
    val (band, channel) = when {
        freqMhz in 2412..2472 -> "2,4 ГГц" to (freqMhz - 2407) / 5
        freqMhz in 5160..5885 -> "5 ГГц" to (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> "6 ГГц" to (freqMhz - 5950) / 5
        else -> return "$freqMhz МГц"
    }
    return "$freqMhz МГц · $band · канал $channel"
}

private fun wifiStandardLabel(standard: Int?): String = when (standard) {
    1 -> "802.11a/b/g (legacy)"
    4 -> "Wi-Fi 4 (802.11n)"
    5 -> "Wi-Fi 5 (802.11ac)"
    6 -> "Wi-Fi 6 (802.11ax)"
    7 -> "802.11ad (WiGig)"
    8 -> "Wi-Fi 7 (802.11be)"
    else -> "—"
}

private fun simStateLabel(state: Int): String = when (state) {
    TelephonyManager.SIM_STATE_READY -> "Готова"
    TelephonyManager.SIM_STATE_ABSENT -> "Нет SIM-карты"
    TelephonyManager.SIM_STATE_PIN_REQUIRED -> "Требуется PIN"
    TelephonyManager.SIM_STATE_PUK_REQUIRED -> "Требуется PUK"
    TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Заблокирована сетью"
    TelephonyManager.SIM_STATE_NOT_READY -> "Не готова"
    TelephonyManager.SIM_STATE_PERM_DISABLED -> "Заблокирована"
    TelephonyManager.SIM_STATE_CARD_IO_ERROR -> "Ошибка SIM"
    TelephonyManager.SIM_STATE_CARD_RESTRICTED -> "Ограничена"
    else -> "Неизвестно"
}

private fun networkTypeName(type: Int): String = when (type) {
    TelephonyManager.NETWORK_TYPE_NR -> "5G (NR)"
    TelephonyManager.NETWORK_TYPE_LTE -> "4G (LTE)"
    TelephonyManager.NETWORK_TYPE_HSPAP -> "3G+ (HSPA+)"
    TelephonyManager.NETWORK_TYPE_HSPA -> "3G (HSPA)"
    TelephonyManager.NETWORK_TYPE_HSDPA -> "3G (HSDPA)"
    TelephonyManager.NETWORK_TYPE_HSUPA -> "3G (HSUPA)"
    TelephonyManager.NETWORK_TYPE_UMTS -> "3G (UMTS)"
    TelephonyManager.NETWORK_TYPE_EVDO_0,
    TelephonyManager.NETWORK_TYPE_EVDO_A,
    TelephonyManager.NETWORK_TYPE_EVDO_B,
    TelephonyManager.NETWORK_TYPE_EHRPD -> "3G (EVDO/eHRPD)"
    TelephonyManager.NETWORK_TYPE_GPRS -> "2G (GPRS)"
    TelephonyManager.NETWORK_TYPE_EDGE -> "2G (EDGE)"
    TelephonyManager.NETWORK_TYPE_GSM -> "2G (GSM)"
    TelephonyManager.NETWORK_TYPE_CDMA,
    TelephonyManager.NETWORK_TYPE_1xRTT -> "2G (CDMA)"
    TelephonyManager.NETWORK_TYPE_IDEN -> "2G (iDEN)"
    TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G (TD-SCDMA)"
    TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN"
    TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Неизвестно"
    else -> "Тип $type"
}

// ---------------------------------------------------------------------------
// Cameras
// ---------------------------------------------------------------------------

internal fun readCameras(ctx: Context): CameraRead {
    val cm = runCatching { ctx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }.getOrNull()
    val ids = runCatching { cm?.cameraIdList }.getOrNull().orEmpty()
    val cameras = mutableListOf<CameraInfo>()
    val groups = mutableListOf<InfoGroup>()

    for ((position, id) in ids.withIndex()) {
        val characteristics = runCatching { cm?.getCameraCharacteristics(id) }.getOrNull() ?: continue

        val facing = when (characteristics.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_FRONT -> "Фронтальная"
            CameraCharacteristics.LENS_FACING_BACK -> "Основная"
            CameraCharacteristics.LENS_FACING_EXTERNAL -> "Внешняя"
            else -> "Неизвестно"
        }
        val pixelSize = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val width = pixelSize?.width ?: 0
        val height = pixelSize?.height ?: 0
        val megapixels = if (width > 0 && height > 0) width.toDouble() * height / 1_000_000.0 else 0.0
        val megapixelsLabel = if (megapixels > 0.0) "${Formats.number(megapixels, 1)} Мп" else "—"
        val resolutionLabel = if (width > 0 && height > 0) "$width × $height" else "—"
        val flash = when (characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)) {
            true -> "Есть"
            false -> "Нет"
            null -> "—"
        }
        val aperture = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
            ?.filter { it > 0f }
            ?.sorted()
            ?.joinToString(", ") { "f/" + Formats.number(it.toDouble(), 1) }
            ?.takeIf { it.isNotBlank() }
            ?: "—"
        val focal = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it > 0f }
            ?.sorted()
            ?.joinToString(", ") { Formats.number(it.toDouble(), 1) + " мм" }
            ?.takeIf { it.isNotBlank() }
            ?: "—"
        val physical = characteristics.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val sensorSize = if (physical != null && physical.width > 0f && physical.height > 0f) {
            "${Formats.number(physical.width.toDouble(), 1)} × ${Formats.number(physical.height.toDouble(), 1)} мм"
        } else {
            "—"
        }
        val hardwareLevel = cameraHardwareLevelLabel(characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL))
        val title = if (ids.size > 1) "Камера ${position + 1}" else "Камера"

        cameras += CameraInfo(
            id = id,
            title = title,
            facing = facing,
            megapixels = megapixelsLabel,
            pixelResolution = resolutionLabel,
            flash = flash,
            aperture = aperture,
            focalLength = focal,
            sensorSize = sensorSize,
            hardwareLevel = hardwareLevel,
        )
        groups += InfoGroup(
            title = title,
            rows = listOf(
                InfoRow("Расположение", facing),
                InfoRow("Разрешение сенсора", "$resolutionLabel ($megapixelsLabel)"),
                InfoRow("Вспышка", flash),
                InfoRow("Диафрагма", aperture),
                InfoRow("Фокусное расстояние", focal),
                InfoRow("Размер сенсора", sensorSize),
                InfoRow("Аппаратный уровень", hardwareLevel),
                InfoRow("ID камеры", id),
            ),
        )
    }

    val summary = if (cameras.isEmpty()) "Камеры не найдены" else Formats.count(cameras.size, "камера", "камеры", "камер")
    return CameraRead(cameras, groups, summary)
}

private fun cameraHardwareLevelLabel(level: Int?): String = when (level) {
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY (устаревший)"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED (ограниченный)"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL (полный)"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3 (расширенный)"
    CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL (внешняя)"
    else -> "—"
}

// ---------------------------------------------------------------------------
// Sensors
// ---------------------------------------------------------------------------

internal fun readSensors(ctx: Context): SensorRead {
    val sm = runCatching { ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }.getOrNull()
    val list = runCatching { sm?.getSensorList(Sensor.TYPE_ALL) }.getOrNull().orEmpty()
    val sensors = list.map { sensor ->
        SensorInfo(
            name = sensor.name?.takeIf { it.isNotBlank() } ?: "Датчик",
            type = sensorTypeName(sensor),
            vendor = sensor.vendor?.takeIf { it.isNotBlank() } ?: "—",
            version = sensor.version,
            powerMa = sensor.power,
            maxRange = sensor.maximumRange,
            resolution = sensor.resolution,
            wakeUp = sensor.isWakeUpSensor,
            dynamic = sensor.isDynamicSensor,
        )
    }
    val summary = if (sensors.isEmpty()) "Датчики не найдены" else Formats.count(sensors.size, "датчик", "датчика", "датчиков")
    return SensorRead(sensors, summary)
}

private fun sensorTypeName(sensor: Sensor): String {
    val known = when (sensor.type) {
        Sensor.TYPE_ACCELEROMETER -> "Акселерометр"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Температура окружающей среды"
        Sensor.TYPE_GAME_ROTATION_VECTOR -> "Игровой вектор вращения"
        Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> "Геомагнитный вектор вращения"
        Sensor.TYPE_GRAVITY -> "Гравитация"
        Sensor.TYPE_GYROSCOPE -> "Гироскоп"
        Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> "Гироскоп (некалиброванный)"
        Sensor.TYPE_HEART_BEAT -> "Сердцебиение"
        Sensor.TYPE_HEART_RATE -> "Пульс"
        Sensor.TYPE_LIGHT -> "Датчик освещённости"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Линейное ускорение"
        Sensor.TYPE_MAGNETIC_FIELD -> "Магнитное поле"
        Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED -> "Магнитное поле (некалиброванное)"
        Sensor.TYPE_MOTION_DETECT -> "Обнаружение движения"
        Sensor.TYPE_ORIENTATION -> "Ориентация"
        Sensor.TYPE_POSE_6DOF -> "Поза 6DoF"
        Sensor.TYPE_PRESSURE -> "Барометр"
        Sensor.TYPE_PROXIMITY -> "Приближение"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Относительная влажность"
        Sensor.TYPE_ROTATION_VECTOR -> "Вектор вращения"
        Sensor.TYPE_SIGNIFICANT_MOTION -> "Значимое движение"
        Sensor.TYPE_STATIONARY_DETECT -> "Обнаружение покоя"
        Sensor.TYPE_STEP_COUNTER -> "Шагомер"
        Sensor.TYPE_STEP_DETECTOR -> "Детектор шагов"
        Sensor.TYPE_ACCELEROMETER_UNCALIBRATED -> "Акселерометр (некалиброванный)"
        Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT -> "Обнаружение снятия с руки"
        Sensor.TYPE_HINGE_ANGLE -> "Угол шарнира"
        else -> null
    }
    if (known != null) return known
    val raw = runCatching { sensor.stringType }.getOrNull()?.substringAfterLast('.')?.takeIf { it.isNotBlank() }
    return raw?.let { "Датчик ($it)" } ?: "Тип ${sensor.type}"
}

// ---------------------------------------------------------------------------
// GPU (EGL probe + Android configuration info)
// ---------------------------------------------------------------------------

private data class EglGpuInfo(
    val renderer: String?,
    val vendor: String?,
    val version: String?,
)

private fun readEglGpuInfo(): EglGpuInfo? {
    var displayRef: EGLDisplay? = null
    var contextRef: EGLContext? = null
    var surfaceRef: EGLSurface? = null
    return try {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == null || display == EGL14.EGL_NO_DISPLAY) return null
        displayRef = display
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null

        val configAttributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val configCount = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, configCount, 0) || configCount[0] <= 0) {
            return null
        }
        val config = configs[0] ?: return null

        val contextAttributes = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttributes, 0)
        if (context == null || context == EGL14.EGL_NO_CONTEXT) return null
        contextRef = context

        val surfaceAttributes = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttributes, 0)
        if (surface == null || surface == EGL14.EGL_NO_SURFACE) return null
        surfaceRef = surface

        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
        EglGpuInfo(
            renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.takeIf { it.isNotBlank() },
            vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.takeIf { it.isNotBlank() },
            version = GLES20.glGetString(GLES20.GL_VERSION)?.takeIf { it.isNotBlank() },
        )
    } catch (_: Throwable) {
        null
    } finally {
        displayRef?.let { display ->
            runCatching {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
            surfaceRef?.let { surface -> runCatching { EGL14.eglDestroySurface(display, surface) } }
            contextRef?.let { context -> runCatching { EGL14.eglDestroyContext(display, context) } }
            runCatching { EGL14.eglTerminate(display) }
        }
    }
}

internal fun readGpu(am: ActivityManager, pm: PackageManager): SimpleSection {
    val configuration = runCatching { am.deviceConfigurationInfo }.getOrNull()
    val glEsVersion = configuration?.glEsVersion?.takeIf { it.isNotBlank() && it != "0.0" }
        ?: Formats.decodeGlEsVersion(configuration?.reqGlEsVersion ?: 0)
    val egl = readEglGpuInfo()

    val rows = mutableListOf<InfoRow>()
    egl?.renderer?.let { rows += InfoRow("GPU (OpenGL)", it) }
    egl?.vendor?.let { rows += InfoRow("Производитель GPU", it) }
    rows += InfoRow("OpenGL ES", glEsVersion)
    egl?.version?.let { rows += InfoRow("Версия OpenGL", it) }

    val availableFeatures = runCatching { pm.systemAvailableFeatures }.getOrNull().orEmpty()
    val versionFeature = availableFeatures.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
    val levelFeature = availableFeatures.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }
    val vkVersion = Formats.decodeVulkanVersion(versionFeature?.version ?: 0)
    val vkValue = when {
        vkVersion != null && levelFeature != null -> "$vkVersion (уровень ${levelFeature.version})"
        vkVersion != null -> vkVersion
        levelFeature != null -> "Уровень ${levelFeature.version}"
        else -> "Не заявлен"
    }
    rows += InfoRow("Vulkan", vkValue)
    if (levelFeature != null && runCatching { pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_COMPUTE) }.getOrDefault(false)) {
        rows += InfoRow("Vulkan Compute", "Есть")
    }

    val summarySource = egl?.renderer?.takeIf { it.isNotBlank() } ?: "OpenGL ES $glEsVersion"
    val summary = if (summarySource.length > 40) summarySource.take(39) + "…" else summarySource
    return SimpleSection(listOf(InfoGroup("Графика", rows)), summary)
}

// ---------------------------------------------------------------------------
// Hardware features
// ---------------------------------------------------------------------------

internal fun readFeatures(pm: PackageManager): SimpleSection {
    val groups = mutableListOf<InfoGroup>()
    var present = 0
    var total = 0

    fun addGroup(title: String, vararg entries: Pair<String, String>) {
        val rows = entries.map { (label, feature) ->
            val has = runCatching { pm.hasSystemFeature(feature) }.getOrDefault(false)
            total++
            if (has) present++
            InfoRow(label, if (has) "Есть" else "Нет")
        }
        groups += InfoGroup(title, rows)
    }

    addGroup(
        "Связь",
        "Wi-Fi" to PackageManager.FEATURE_WIFI,
        "Wi-Fi Direct" to PackageManager.FEATURE_WIFI_DIRECT,
        "Wi-Fi Aware" to PackageManager.FEATURE_WIFI_AWARE,
        "Bluetooth" to PackageManager.FEATURE_BLUETOOTH,
        "Bluetooth LE" to PackageManager.FEATURE_BLUETOOTH_LE,
        "NFC" to PackageManager.FEATURE_NFC,
        "NFC (эмуляция карт)" to PackageManager.FEATURE_NFC_HOST_CARD_EMULATION,
        "Телефония" to PackageManager.FEATURE_TELEPHONY,
        "GPS" to PackageManager.FEATURE_LOCATION_GPS,
        "USB Host" to PackageManager.FEATURE_USB_HOST,
        "USB-аксессуар" to PackageManager.FEATURE_USB_ACCESSORY,
        "ИК-порт" to PackageManager.FEATURE_CONSUMER_IR,
    )
    addGroup(
        "Мультимедиа",
        "Камера" to PackageManager.FEATURE_CAMERA_ANY,
        "Автофокус" to PackageManager.FEATURE_CAMERA_AUTOFOCUS,
        "Вспышка" to PackageManager.FEATURE_CAMERA_FLASH,
        "Микрофон" to PackageManager.FEATURE_MICROPHONE,
        "Аудио низкой задержки" to PackageManager.FEATURE_AUDIO_LOW_LATENCY,
        "Аудио Pro" to PackageManager.FEATURE_AUDIO_PRO,
        "MIDI" to PackageManager.FEATURE_MIDI,
        "Picture-in-Picture" to PackageManager.FEATURE_PICTURE_IN_PICTURE,
    )
    addGroup(
        "Биометрия и безопасность",
        "Отпечаток пальца" to PackageManager.FEATURE_FINGERPRINT,
        "Распознавание лица" to PackageManager.FEATURE_FACE,
        "Сканер радужки" to PackageManager.FEATURE_IRIS,
        "StrongBox" to PackageManager.FEATURE_STRONGBOX_KEYSTORE,
    )

    return SimpleSection(groups, "$present из $total модулей")
}
