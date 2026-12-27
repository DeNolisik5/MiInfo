package com.narezany.miinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.narezany.miinfo.data.CoreInfo
import com.narezany.miinfo.data.DeviceSection
import com.narezany.miinfo.data.Formats
import com.narezany.miinfo.data.InfoRow
import com.narezany.miinfo.data.LiveStats
import com.narezany.miinfo.data.MainUiState
import com.narezany.miinfo.data.SystemSnapshot
import com.narezany.miinfo.data.batteryRows
import com.narezany.miinfo.data.withLive
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AllSdCardData
import top.yukonga.miuix.kmp.icon.symbol.Battery
import top.yukonga.miuix.kmp.icon.symbol.MyDevice
import top.yukonga.miuix.kmp.icon.symbol.Ram
import top.yukonga.miuix.kmp.icon.symbol.Resolution
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun OverviewScreen(
    state: MainUiState,
    onRefresh: () -> Unit,
    onOpenSection: (DeviceSection) -> Unit,
    onOpenSections: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        when {
            snapshot == null && state.loading -> LoadingContent()
            snapshot == null -> ErrorContent(message = state.error, onRetry = onRefresh)
            else -> OverviewContent(
                state = state,
                snapshot = snapshot,
                live = state.live,
                onRefresh = onRefresh,
                onOpenSection = onOpenSection,
                onOpenSections = onOpenSections,
            )
        }
    }
}

@Composable
private fun LoadingContent() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            InfiniteProgressIndicator(
                color = MiuixTheme.colorScheme.primary,
                size = 40.dp,
                strokeWidth = 3.dp,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Собираем сведения об устройстве…",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun ErrorContent(message: String?, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Не удалось собрать сведения",
                style = MiuixTheme.textStyles.title3,
                color = MiuixTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message ?: "Неизвестная ошибка",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = "Повторить",
                    style = MiuixTheme.textStyles.button,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun OverviewContent(
    state: MainUiState,
    snapshot: SystemSnapshot,
    live: LiveStats?,
    onRefresh: () -> Unit,
    onOpenSection: (DeviceSection) -> Unit,
    onOpenSections: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = screenContentPadding(),
    ) {
        if (state.error != null) {
            item(key = "error-banner") {
                Text(
                    text = "Не удалось обновить: ${state.error}",
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
        }
        item(key = "hero") {
            HeroCard(snapshot = snapshot)
        }
        item(key = "stats-title") {
            SmallTitle(text = "Состояние")
        }
        item(key = "stats") {
            QuickStatsGrid(snapshot = snapshot, live = live, onOpenSection = onOpenSection)
        }
        item(key = "cpu-title") {
            SmallTitle(text = "Процессор в реальном времени")
        }
        item(key = "cpu-live") {
            CpuLiveCard(snapshot = snapshot, live = live)
        }
        item(key = "battery-title") {
            SmallTitle(text = "Батарея в реальном времени")
        }
        item(key = "battery-live") {
            BatteryLiveCard(snapshot = snapshot, live = live)
        }
        item(key = "about-title") {
            SmallTitle(text = "Кратко о системе")
        }
        item(key = "about") {
            InfoRowsCard(rows = aboutRows(snapshot))
        }
        item(key = "all-sections") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                ArrowPreference(
                    title = "Все разделы",
                    summary = "Подробные сведения о каждом компоненте",
                    onClick = onOpenSections,
                )
            }
        }
    }
}

@Composable
private fun HeroCard(snapshot: SystemSnapshot) {
    val device = snapshot.device
    val contentColor = MiuixTheme.colorScheme.onPrimary
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primary,
            contentColor = contentColor,
        ),
        insideMargin = PaddingValues(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "СВОДКА УСТРОЙСТВА",
                    style = MiuixTheme.textStyles.footnote2,
                    color = contentColor.copy(alpha = 0.8f),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = device.friendlyName,
                    style = MiuixTheme.textStyles.title1,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${device.manufacturer} ${device.model} · ${device.modelCode}",
                    style = MiuixTheme.textStyles.body2,
                    color = contentColor.copy(alpha = 0.84f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.MyDevice.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = contentColor,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroChip(text = "Android ${device.androidVersion}", contentColor = contentColor)
            HeroChip(text = "API ${device.apiLevel}", contentColor = contentColor)
            HeroChip(
                text = "${device.cores} ${Formats.plural(device.cores, "ядро", "ядра", "ядер")}",
                contentColor = contentColor,
            )
        }
    }
}

@Composable
private fun HeroChip(text: String, contentColor: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickStatsGrid(
    snapshot: SystemSnapshot,
    live: LiveStats?,
    onOpenSection: (DeviceSection) -> Unit,
) {
    val device = snapshot.device

    val ramTotal = if (live != null && live.ramTotalBytes > 0L) live.ramTotalBytes else snapshot.memory.totalBytes
    val ramUsed = (live?.ramUsedBytes ?: snapshot.memory.usedBytes).coerceIn(0L, ramTotal.coerceAtLeast(0L))
    val ramFraction = Formats.percent(ramUsed, ramTotal)
    val ramPercent = (ramFraction * 100f).toInt()

    val storageTotal = device.storageTotalBytes
    val storageFree = device.storageFreeBytes
    val storageUsed = (storageTotal - storageFree).coerceAtLeast(0L)
    val storageFraction = Formats.percent(storageUsed, storageTotal)
    val storagePercent = (storageFraction * 100f).toInt()

    val batteryPercent = (live?.batteryPercent ?: snapshot.battery.percent).coerceIn(0, 100)
    val batteryCharging = live?.batteryCharging ?: snapshot.battery.charging
    val batteryTemp = live?.batteryTemperatureC ?: snapshot.battery.temperatureC
    val batterySubtitle = when {
        batteryCharging -> "заряжается"
        batteryTemp != null -> Formats.temperature(batteryTemp)
        else -> snapshot.battery.status.lowercase()
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickStatCard(
                modifier = Modifier.weight(1f),
                title = "Память",
                value = "$ramPercent%",
                subtitle = "${Formats.bytes(ramUsed)} из ${Formats.bytes(ramTotal)}",
                progress = ramFraction,
                icon = MiuixIcons.Symbol.Ram.toImageVector(),
                onClick = { onOpenSection(DeviceSection.MEMORY) },
            )
            QuickStatCard(
                modifier = Modifier.weight(1f),
                title = "Батарея",
                value = "$batteryPercent%",
                subtitle = batterySubtitle,
                progress = batteryPercent / 100f,
                icon = MiuixIcons.Symbol.Battery.toImageVector(),
                onClick = { onOpenSection(DeviceSection.BATTERY) },
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickStatCard(
                modifier = Modifier.weight(1f),
                title = "Накопитель",
                value = "$storagePercent%",
                subtitle = "свободно ${Formats.bytes(storageFree)}",
                progress = storageFraction,
                icon = MiuixIcons.Symbol.AllSdCardData.toImageVector(),
                onClick = { onOpenSection(DeviceSection.STORAGE) },
            )
            QuickStatCard(
                modifier = Modifier.weight(1f),
                title = "Экран",
                value = device.refreshRate,
                subtitle = device.displayResolution,
                progress = null,
                icon = MiuixIcons.Symbol.Resolution.toImageVector(),
                onClick = { onOpenSection(DeviceSection.DISPLAY) },
            )
        }
    }
}

@Composable
private fun QuickStatCard(
    title: String,
    value: String,
    subtitle: String,
    progress: Float?,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        onClick = onClick,
        pressFeedbackType = PressFeedbackType.Sink,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MiuixTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = MiuixTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MiuixTheme.textStyles.title3,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (progress != null) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                height = 6.dp,
            )
        } else {
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
internal fun CpuLiveCard(snapshot: SystemSnapshot, live: LiveStats?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp),
    ) {
        if (live == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfiniteProgressIndicator(
                    color = MiuixTheme.colorScheme.primary,
                    size = 22.dp,
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Измеряем частоты ядер…",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Текущие частоты",
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.title4,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                val load = live.loadAverage
                if (!load.isNullOrBlank()) {
                    val shortLoad = load.split(" ").take(1).joinToString(" ")
                    Text(
                        text = "нагрузка $shortLoad",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
            }
            val entries = snapshot.cores.mapIndexed { index, core ->
                CoreLive(core = core, currentKHz = live.coreCurrentKHz.getOrNull(index))
            }
            if (entries.isEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Частоты ядер недоступны на этом устройстве",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                entries.chunked(4).forEachIndexed { rowIndex, rowCores ->
                    Spacer(modifier = Modifier.height(if (rowIndex == 0) 12.dp else 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowCores.forEach { coreLive ->
                            CoreFreqTile(modifier = Modifier.weight(1f), coreLive = coreLive)
                        }
                        repeat(4 - rowCores.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            val socTemp = live.socTemperatureC
            val gpuFreq = live.gpuFrequencyKHz
            if (socTemp != null || gpuFreq != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (socTemp != null) {
                        Text(
                            text = "SoC: ${Formats.temperature(socTemp)}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    if (gpuFreq != null) {
                        Text(
                            text = "GPU: ${Formats.freq(gpuFreq)}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

private val BATTERY_LIVE_LABELS = setOf(
    "Уровень заряда",
    "Статус",
    "Питание",
    "Температура",
    "Напряжение",
    "Ток батареи",
    "Оценка ёмкости",
    "Остаток энергии",
)

@Composable
internal fun BatteryLiveCard(snapshot: SystemSnapshot, live: LiveStats?) {
    val battery = snapshot.battery.withLive(live)
    val rows = remember(battery) {
        batteryRows(battery).filter { it.label in BATTERY_LIVE_LABELS }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
            }
            InfoRowView(row = row)
        }
    }
}

private data class CoreLive(val core: CoreInfo, val currentKHz: Long?)

@Composable
private fun CoreFreqTile(coreLive: CoreLive, modifier: Modifier = Modifier) {
    val current = coreLive.currentKHz
    val max = coreLive.core.maxKHz
    val fraction = if (current != null && max != null && max > 0L) {
        (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Text(
            text = "Ядро ${coreLive.core.index}",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (current != null) Formats.freq(current) else "—",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { fraction },
            height = 4.dp,
        )
    }
}

private fun aboutRows(snapshot: SystemSnapshot): List<InfoRow> {
    val device = snapshot.device
    return listOf(
        InfoRow("Android", "${device.androidVersion} (API ${device.apiLevel})"),
        InfoRow("SoC", device.socModel),
        InfoRow("Оперативная память", Formats.bytes(device.ramTotalBytes)),
        InfoRow("Накопитель", Formats.bytes(device.storageTotalBytes)),
        InfoRow("Патч безопасности", device.securityPatch),
    )
}
