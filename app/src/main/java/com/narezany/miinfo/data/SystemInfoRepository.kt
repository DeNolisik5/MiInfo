package com.narezany.miinfo.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.system.Os
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Collects everything MiInfo shows. All data comes from public Android APIs, /proc and /sys.
 * No permission is requested and nothing leaves the device.
 */
class SystemInfoRepository(context: Context) {
    private val appContext: Context = context.applicationContext
    private val activityManager: ActivityManager =
        appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val packageManager: PackageManager = appContext.packageManager
    private val cpuReader = CpuReader()

    fun readSnapshot(useRoot: Boolean = false): SystemSnapshot {
        val cpuInfo = cpuReader.cpuInfoFields()
        val ids = cpuReader.cpuIds()
        val rootShell = if (useRoot) RootShell() else null
        val rootStatus = rootShell?.probe() ?: RootStatus.DISABLED
        val root = rootShell?.takeIf { rootStatus == RootStatus.GRANTED }
        val rootExtras = root?.let { readRootExtras(it, ids) }
        val cores = ids.map { core ->
            val base = cpuReader.readCore(core)
            val governor = rootExtras?.governors?.get(core)?.takeIf { it.isNotBlank() }
                ?: cpuReader.readGovernor(core)
            base.copy(
                minKHz = base.minKHz ?: rootExtras?.coreMin?.get(core),
                maxKHz = base.maxKHz ?: rootExtras?.coreMax?.get(core),
                governor = governor,
            )
        }
        val coreCount = cores.size.coerceAtLeast(1)
        val minKHz = cores.mapNotNull { it.minKHz }.minOrNull()
        val maxKHz = cores.mapNotNull { it.maxKHz }.maxOrNull()
        val governor = cores.firstOrNull()?.governor?.takeIf { it.isNotBlank() }
            ?: cores.firstOrNull()?.let { cpuReader.readGovernor(it.index) }
        val soc = readSocInfo(cpuInfo)

        val uname = runCatching { Os.uname() }.getOrNull()
        val machine = uname?.machine?.takeIf { it.isNotBlank() }
        val architecture = machine
            ?: cpuInfo["Processor"]?.takeIf { it.isNotBlank() }
            ?: Build.SUPPORTED_ABIS.firstOrNull()
            ?: "—"
        val is64Bit = runCatching { android.os.Process.is64Bit() }.getOrDefault(
            Build.SUPPORTED_64_BIT_ABIS.isNotEmpty(),
        )

        val memoryRead = readMemory(activityManager)
        val storageRead = readStorage(appContext)
        val batteryRead = readBattery(appContext)
        val displayRead = readDisplay(appContext)
        val networkRead = readNetwork(appContext)
        val cameraRead = readCameras(appContext)
        val sensorRead = readSensors(appContext)
        val gpuRead = readGpu(activityManager, packageManager)
        val featuresRead = readFeatures(packageManager)

        val cpuSummary = CpuSummary(
            coreCount = coreCount,
            minKHz = minKHz,
            maxKHz = maxKHz,
            socModel = soc.model,
            socManufacturer = soc.manufacturer,
            governor = governor,
        )

        val deviceName = runCatching {
            Settings.Global.getString(appContext.contentResolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: Build.MODEL

        val device = DeviceSummary(
            manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "—",
            brand = Build.BRAND?.takeIf { it.isNotBlank() } ?: "—",
            model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "—",
            modelCode = Build.DEVICE?.takeIf { it.isNotBlank() } ?: "—",
            friendlyName = deviceName,
            androidVersion = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "—",
            apiLevel = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH?.takeIf { it.isNotBlank() } ?: "—",
            socModel = soc.model,
            socManufacturer = soc.manufacturer,
            cores = coreCount,
            ramTotalBytes = memoryRead.summary.totalBytes,
            storageTotalBytes = storageRead.primaryTotalBytes,
            storageFreeBytes = storageRead.primaryFreeBytes,
            batteryPercent = batteryRead.info.percent,
            batteryCharging = batteryRead.info.charging,
            displayResolution = displayRead.resolution,
            refreshRate = displayRead.refreshRateText,
        )

        val deviceGroups = buildDeviceGroups(
            soc = soc,
            architecture = architecture,
            is64Bit = is64Bit,
            coreCount = coreCount,
            unameRelease = uname?.release?.takeIf { it.isNotBlank() },
            unameVersion = uname?.version?.takeIf { it.isNotBlank() },
            rootStatus = rootStatus,
        )
        val cpuGroups = buildCpuGroups(cpuSummary, cores, cpuInfo, architecture, is64Bit)
        val sensorGroups = buildSensorGroups(sensorRead.sensors)
        fun withRoot(section: DeviceSection, base: List<InfoGroup>): List<InfoGroup> =
            base + rootExtras?.groups?.get(section).orEmpty()

        val groups: Map<DeviceSection, List<InfoGroup>> = mapOf(
            DeviceSection.DEVICE to withRoot(DeviceSection.DEVICE, deviceGroups),
            DeviceSection.CPU to withRoot(DeviceSection.CPU, cpuGroups),
            DeviceSection.GPU to withRoot(DeviceSection.GPU, gpuRead.groups),
            DeviceSection.MEMORY to withRoot(DeviceSection.MEMORY, memoryRead.groups),
            DeviceSection.STORAGE to withRoot(DeviceSection.STORAGE, storageRead.groups),
            DeviceSection.BATTERY to withRoot(DeviceSection.BATTERY, batteryRead.groups),
            DeviceSection.DISPLAY to withRoot(DeviceSection.DISPLAY, displayRead.groups),
            DeviceSection.NETWORK to withRoot(DeviceSection.NETWORK, networkRead.groups),
            DeviceSection.CAMERAS to withRoot(DeviceSection.CAMERAS, cameraRead.groups),
            DeviceSection.SENSORS to withRoot(DeviceSection.SENSORS, sensorGroups),
            DeviceSection.FEATURES to withRoot(DeviceSection.FEATURES, featuresRead.groups),
        )

        val cpuSummaryText = buildList {
            if (soc.model != "—") add(soc.model)
            add(Formats.count(coreCount, "ядро", "ядра", "ядер"))
            if (maxKHz != null) add("до ${Formats.freq(maxKHz)}")
        }.joinToString(" · ")

        val summaries: Map<DeviceSection, String> = mapOf(
            DeviceSection.DEVICE to "${device.manufacturer} ${device.model} · Android ${device.androidVersion}",
            DeviceSection.CPU to cpuSummaryText,
            DeviceSection.GPU to gpuRead.summaryText,
            DeviceSection.MEMORY to memoryRead.summaryText,
            DeviceSection.STORAGE to storageRead.summaryText,
            DeviceSection.BATTERY to batteryRead.summaryText,
            DeviceSection.DISPLAY to displayRead.summaryText,
            DeviceSection.NETWORK to networkRead.summaryText,
            DeviceSection.CAMERAS to cameraRead.summaryText,
            DeviceSection.SENSORS to sensorRead.summaryText,
            DeviceSection.FEATURES to featuresRead.summaryText,
        )

        return SystemSnapshot(
            device = device,
            groups = groups,
            cores = cores,
            cpuSummary = cpuSummary,
            storageVolumes = storageRead.volumes,
            memory = memoryRead.summary,
            battery = batteryRead.info,
            sensors = sensorRead.sensors,
            cameras = cameraRead.cameras,
            sectionSummaries = summaries,
            loadedAtMillis = System.currentTimeMillis(),
            rootStatus = rootStatus,
        )
    }

    fun readLive(snapshot: SystemSnapshot, useRoot: Boolean = false): LiveStats {
        val base = readLiveStats(appContext, activityManager, cpuReader, snapshot.cores)
        if (!useRoot || snapshot.rootStatus != RootStatus.GRANTED) return base
        val root = RootShell()
        val rootLive = readRootLive(root, snapshot.cores.map { it.index })
        val mergedFreqs = base.coreCurrentKHz.mapIndexed { index, value ->
            value ?: rootLive.coreFreqKHz.getOrNull(index)
        }
        return base.copy(
            coreCurrentKHz = if (mergedFreqs.any { it != null }) mergedFreqs else base.coreCurrentKHz,
            socTemperatureC = rootLive.socTemperatureC ?: base.socTemperatureC,
            gpuFrequencyKHz = rootLive.gpuFrequencyKHz ?: base.gpuFrequencyKHz,
        )
    }

    private data class SocInfo(val model: String, val manufacturer: String)

    private fun readSocInfo(cpuInfo: Map<String, String>): SocInfo {
        val buildModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL?.takeIf { it.isNotBlank() && it != "unknown" }
        } else {
            null
        }
        val buildMaker = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER?.takeIf { it.isNotBlank() && it != "unknown" }
        } else {
            null
        }
        val cpuModel = cpuInfo["Hardware"]?.takeIf { it.isNotBlank() && it != "unknown" }
            ?: cpuInfo["model name"]?.takeIf { it.isNotBlank() }
            ?: cpuInfo["Processor"]?.takeIf { it.isNotBlank() }
        val model = buildModel ?: cpuModel ?: "—"
        val maker = buildMaker ?: inferSocManufacturer(model)
        return SocInfo(model, maker)
    }

    private fun inferSocManufacturer(model: String): String {
        val value = model.lowercase(Locale.ROOT)
        return when {
            "qualcomm" in value || "snapdragon" in value || "msm" in value ||
                value.startsWith("sm") || "qcom" in value -> "Qualcomm"
            "mediatek" in value || "dimensity" in value || "helio" in value ||
                value.startsWith("mt") -> "MediaTek"
            "exynos" in value -> "Samsung"
            "tensor" in value -> "Google"
            "kirin" in value || "hisilicon" in value -> "HiSilicon"
            "unisoc" in value || "spreadtrum" in value || "tiger" in value -> "Unisoc"
            "intel" in value || "atom" in value -> "Intel"
            "nvidia" in value || "tegra" in value -> "NVIDIA"
            else -> "—"
        }
    }

    private fun buildDeviceGroups(
        soc: SocInfo,
        architecture: String,
        is64Bit: Boolean,
        coreCount: Int,
        unameRelease: String?,
        unameVersion: String?,
        rootStatus: RootStatus,
    ): List<InfoGroup> {
        val resolver = appContext.contentResolver
        val friendlyName = runCatching {
            Settings.Global.getString(resolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: Build.MODEL

        val androidLabel = "${Build.VERSION.RELEASE ?: "—"} (API ${Build.VERSION.SDK_INT})"
        val securityPatch = Build.VERSION.SECURITY_PATCH?.takeIf { it.isNotBlank() } ?: "—"
        val buildTime = runCatching {
            SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(Build.TIME))
        }.getOrNull() ?: "—"
        val radio = runCatching { Build.getRadioVersion() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "—"
        val abis = Build.SUPPORTED_ABIS?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: "—"
        val abis64 = Build.SUPPORTED_64_BIT_ABIS?.joinToString(", ")?.takeIf { it.isNotBlank() }

        val deviceRows = listOf(
            InfoRow("Производитель", Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Бренд", Build.BRAND?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Модель", Build.MODEL?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Имя устройства", friendlyName),
            InfoRow("Кодовое имя", Build.DEVICE?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Продукт", Build.PRODUCT?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Производитель платы", Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "—"),
        )

        val systemRows = buildList {
            add(InfoRow("Android", androidLabel))
            add(InfoRow("Патч безопасности", securityPatch))
            add(InfoRow("Номер сборки", Build.DISPLAY?.takeIf { it.isNotBlank() } ?: "—"))
            add(InfoRow("ID сборки", Build.ID?.takeIf { it.isNotBlank() } ?: "—"))
            add(InfoRow("Тип сборки", Build.TYPE?.takeIf { it.isNotBlank() } ?: "—"))
            add(InfoRow("Теги сборки", Build.TAGS?.takeIf { it.isNotBlank() } ?: "—"))
            Build.VERSION.BASE_OS?.takeIf { it.isNotBlank() }?.let { add(InfoRow("Base OS", it)) }
            add(InfoRow("Загрузчик", Build.BOOTLOADER?.takeIf { it.isNotBlank() } ?: "—"))
            add(InfoRow("Радиомодуль", radio))
            add(InfoRow("Время сборки", buildTime))
            add(InfoRow("С момента загрузки", Formats.duration(SystemClock.elapsedRealtime())))
            add(InfoRow("Без глубокого сна", Formats.duration(SystemClock.uptimeMillis())))
        }

        val hardwareRows = listOf(
            InfoRow("SoC", soc.model),
            InfoRow("Производитель SoC", soc.manufacturer),
            InfoRow("Платформа", Build.HARDWARE?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Плата", Build.BOARD?.takeIf { it.isNotBlank() } ?: "—"),
            InfoRow("Архитектура", architecture),
            InfoRow("Разрядность", if (is64Bit) "64-бит" else "32-бит"),
            InfoRow("Ядра CPU", Formats.count(coreCount, "ядро", "ядра", "ядер")),
            InfoRow("Поддерживаемые ABI", abis),
            if (abis64 != null) InfoRow("64-битные ABI", abis64) else InfoRow("64-битные ABI", "—"),
        )

        val kernelRows = buildList {
            add(InfoRow("Ядро", unameRelease ?: System.getProperty("os.version") ?: "—"))
            val procVersion = readTextFile("/proc/version")?.trim()?.takeIf { it.isNotBlank() }
            add(InfoRow("Сборка ядра", unameVersion ?: procVersion ?: "—"))
            if (procVersion != null && unameVersion != null && procVersion != unameVersion) {
                add(InfoRow("/proc/version", procVersion))
            }
            add(InfoRow("Хост сборки", Build.HOST?.takeIf { it.isNotBlank() } ?: "—"))
            add(InfoRow("Пользователь сборки", Build.USER?.takeIf { it.isNotBlank() } ?: "—"))
        }

        val rootPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/system/sbin/su",
            "/vendor/bin/su",
            "/data/adb/magisk",
            "/data/adb/ksu",
            "/data/adb/ap",
        )
        val rootSigns = rootPaths.filter { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
        val selinux = readTextFile("/sys/fs/selinux/enforce")?.trim()?.let { value ->
            when (value) {
                "1" -> "Enforcing (принудительный)"
                "0" -> "Permissive (разрешённый)"
                else -> null
            }
        } ?: "—"
        val rootLabel = when {
            rootSigns.isEmpty() -> "Явных признаков не найдено"
            else -> "Найдены признаки (${rootSigns.size})"
        }

        val securityRows = listOf(
            InfoRow("SELinux", selinux),
            InfoRow("Root / su", rootLabel),
            InfoRow("Найденные пути", if (rootSigns.isEmpty()) "—" else rootSigns.joinToString(", ")),
            InfoRow("Патч безопасности", securityPatch),
            InfoRow("Тестовые ключи", if (Build.TAGS?.contains("test-keys") == true) "Да" else "Нет"),
            InfoRow("Режим root (MiInfo)", rootStatus.label),
        )

        return listOf(
            InfoGroup("Устройство", deviceRows),
            InfoGroup("Система", systemRows),
            InfoGroup("Аппаратное обеспечение", hardwareRows),
            InfoGroup("Ядро", kernelRows),
            InfoGroup("Безопасность", securityRows),
        )
    }

    private fun buildCpuGroups(
        summary: CpuSummary,
        cores: List<CoreInfo>,
        cpuInfo: Map<String, String>,
        architecture: String,
        is64Bit: Boolean,
    ): List<InfoGroup> {
        val mainRows = listOf(
            InfoRow("SoC", summary.socModel),
            InfoRow("Производитель", summary.socManufacturer),
            InfoRow("Количество ядер", summary.coreCount.toString()),
            InfoRow("Архитектура", architecture),
            InfoRow("Разрядность", if (is64Bit) "64-бит" else "32-бит"),
            InfoRow("Мин. частота", Formats.freq(summary.minKHz)),
            InfoRow("Макс. частота", Formats.freq(summary.maxKHz)),
            InfoRow("Governor", summary.governor ?: "Недоступно"),
        )

        val coreRows = cores.map { core ->
            val range = when {
                core.minKHz != null && core.maxKHz != null ->
                    "${Formats.freq(core.minKHz)} – ${Formats.freq(core.maxKHz)}"
                core.maxKHz != null -> "до ${Formats.freq(core.maxKHz)}"
                else -> "Частоты скрыты системой"
            }
            InfoRow("Ядро ${core.index}", range)
        }

        val procRows = cpuInfo.entries.take(28).map { (key, value) ->
            val display = if (value.length > 220) value.take(217) + "…" else value
            InfoRow(cpuInfoLabel(key), display)
        }

        val loadRows = listOf(
            InfoRow("Средняя нагрузка (1 / 5 / 15 мин)", cpuReader.readLoadAverage() ?: "Недоступно"),
        )

        return buildList {
            add(InfoGroup("Процессор", mainRows))
            if (coreRows.isNotEmpty()) add(InfoGroup("Ядра", coreRows))
            if (procRows.isNotEmpty()) add(InfoGroup("/proc/cpuinfo", procRows))
            add(InfoGroup("Нагрузка", loadRows))
        }
    }

    private fun buildSensorGroups(sensors: List<SensorInfo>): List<InfoGroup> {
        if (sensors.isEmpty()) {
            return listOf(InfoGroup("Датчики", listOf(InfoRow("Датчики", "Не найдены"))))
        }
        return sensors.map { sensor ->
            InfoGroup(
                title = sensor.name,
                rows = listOf(
                    InfoRow("Тип", sensor.type),
                    InfoRow("Производитель", sensor.vendor),
                    InfoRow("Версия", sensor.version.toString()),
                    InfoRow("Потребление", "${Formats.number(sensor.powerMa.toDouble(), 2)} мА"),
                    InfoRow("Диапазон", Formats.number(sensor.maxRange.toDouble(), 2)),
                    InfoRow("Разрешение", Formats.number(sensor.resolution.toDouble(), 4)),
                    InfoRow("Wake-up датчик", if (sensor.wakeUp) "Да" else "Нет"),
                    InfoRow("Динамический", if (sensor.dynamic) "Да" else "Нет"),
                ),
            )
        }
    }

    private fun cpuInfoLabel(key: String): String = when (key) {
        "processor" -> "Номер процессора"
        "Features", "flags" -> "Флаги ($key)"
        "CPU implementer" -> "Реализатор CPU"
        "CPU architecture" -> "Архитектура CPU"
        "CPU variant" -> "Вариант CPU"
        "CPU part" -> "Модель CPU (part)"
        "CPU revision" -> "Ревизия CPU"
        "Hardware" -> "Аппаратная платформа"
        "Revision" -> "Ревизия платы"
        "Serial" -> "Серийный номер"
        "Processor" -> "Процессор"
        "model name" -> "Имя модели"
        "BogoMIPS" -> "BogoMIPS"
        else -> key
    }
}
