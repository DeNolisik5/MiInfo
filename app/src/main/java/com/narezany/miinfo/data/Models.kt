package com.narezany.miinfo.data

/** All detail sections available in the app. */
enum class DeviceSection(val title: String) {
    DEVICE("Устройство"),
    CPU("Процессор"),
    GPU("Графика"),
    MEMORY("Память"),
    STORAGE("Накопители"),
    BATTERY("Батарея"),
    DISPLAY("Экран"),
    NETWORK("Сеть"),
    CAMERAS("Камеры"),
    SENSORS("Датчики"),
    FEATURES("Модули"),
}

data class InfoRow(val label: String, val value: String)

data class InfoGroup(val title: String? = null, val rows: List<InfoRow>)

data class CoreInfo(
    val index: Int,
    val minKHz: Long?,
    val maxKHz: Long?,
    val governor: String? = null,
)

data class CpuSummary(
    val coreCount: Int,
    val minKHz: Long?,
    val maxKHz: Long?,
    val socModel: String,
    val socManufacturer: String,
    val governor: String?,
)

data class DeviceSummary(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val modelCode: String,
    val friendlyName: String,
    val androidVersion: String,
    val apiLevel: Int,
    val securityPatch: String,
    val socModel: String,
    val socManufacturer: String,
    val cores: Int,
    val ramTotalBytes: Long,
    val storageTotalBytes: Long,
    val storageFreeBytes: Long,
    val batteryPercent: Int,
    val batteryCharging: Boolean,
    val displayResolution: String,
    val refreshRate: String,
)

data class MemorySummary(
    val totalBytes: Long,
    val availableBytes: Long,
    val thresholdBytes: Long,
    val lowMemory: Boolean,
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usedFraction: Float get() = Formats.percent(usedBytes, totalBytes)
}

data class StorageVolumeInfo(
    val title: String,
    val subtitle: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val removable: Boolean,
    val mounted: Boolean,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedFraction: Float get() = Formats.percent(usedBytes, totalBytes)
}

data class BatteryInfo(
    val percent: Int,
    val status: String,
    val health: String,
    val plugged: String,
    val temperatureC: Float?,
    val voltageMv: Int?,
    val technology: String?,
    val currentMa: Float?,
    val chargeCounterMah: Float?,
    val estimatedCapacityMah: Float?,
    val energyRemainingMwh: Float?,
    val charging: Boolean,
    val present: Boolean = true,
)

data class SensorInfo(
    val name: String,
    val type: String,
    val vendor: String,
    val version: Int,
    val powerMa: Float,
    val maxRange: Float,
    val resolution: Float,
    val wakeUp: Boolean,
    val dynamic: Boolean,
)

data class CameraInfo(
    val id: String,
    val title: String,
    val facing: String,
    val megapixels: String,
    val pixelResolution: String,
    val flash: String,
    val aperture: String,
    val focalLength: String,
    val sensorSize: String,
    val hardwareLevel: String,
)

data class LiveStats(
    val batteryPercent: Int,
    val batteryCharging: Boolean,
    val batteryTemperatureC: Float?,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val coreCurrentKHz: List<Long?>,
    val loadAverage: String?,
    val socTemperatureC: Float? = null,
    val gpuFrequencyKHz: Long? = null,
    val batteryStatus: String? = null,
    val batteryPlugged: String? = null,
    val batteryHealth: String? = null,
    val batteryVoltageMv: Int? = null,
    val batteryCurrentMa: Float? = null,
    val batteryChargeCounterMah: Float? = null,
    val batteryEstimatedCapacityMah: Float? = null,
    val batteryEnergyRemainingMwh: Float? = null,
)

/** Overlays the latest live battery readings on a periodic snapshot. */
fun BatteryInfo.withLive(live: LiveStats?): BatteryInfo {
    if (live == null) return this
    return copy(
        percent = live.batteryPercent.coerceIn(0, 100),
        charging = live.batteryCharging,
        status = live.batteryStatus ?: status,
        health = live.batteryHealth ?: health,
        plugged = live.batteryPlugged ?: plugged,
        temperatureC = live.batteryTemperatureC ?: temperatureC,
        voltageMv = live.batteryVoltageMv ?: voltageMv,
        currentMa = live.batteryCurrentMa ?: currentMa,
        chargeCounterMah = live.batteryChargeCounterMah ?: chargeCounterMah,
        estimatedCapacityMah = live.batteryEstimatedCapacityMah ?: estimatedCapacityMah,
        energyRemainingMwh = live.batteryEnergyRemainingMwh ?: energyRemainingMwh,
    )
}

data class SystemSnapshot(
    val device: DeviceSummary,
    val groups: Map<DeviceSection, List<InfoGroup>>,
    val cores: List<CoreInfo>,
    val cpuSummary: CpuSummary,
    val storageVolumes: List<StorageVolumeInfo>,
    val memory: MemorySummary,
    val battery: BatteryInfo,
    val sensors: List<SensorInfo>,
    val cameras: List<CameraInfo>,
    val sectionSummaries: Map<DeviceSection, String>,
    val loadedAtMillis: Long,
    val rootStatus: RootStatus = RootStatus.DISABLED,
)

data class MainUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val snapshot: SystemSnapshot? = null,
    val live: LiveStats? = null,
    val error: String? = null,
)
