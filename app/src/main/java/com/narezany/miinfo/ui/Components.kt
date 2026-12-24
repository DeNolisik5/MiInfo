package com.narezany.miinfo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateTopPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.narezany.miinfo.data.DeviceSection
import com.narezany.miinfo.data.InfoGroup
import com.narezany.miinfo.data.InfoRow
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AllSdCardData
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Battery
import top.yukonga.miuix.kmp.icon.symbol.Camera1
import top.yukonga.miuix.kmp.icon.symbol.Compass
import top.yukonga.miuix.kmp.icon.symbol.CoolFeatures
import top.yukonga.miuix.kmp.icon.symbol.GameConsole
import top.yukonga.miuix.kmp.icon.symbol.MyDevice
import top.yukonga.miuix.kmp.icon.symbol.Processor
import top.yukonga.miuix.kmp.icon.symbol.Ram
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Resolution
import top.yukonga.miuix.kmp.icon.symbol.Wlan
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Padding for screen content that sits under floating top and bottom bars. */
@Composable
fun screenContentPadding(): PaddingValues {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return PaddingValues(top = statusTop + 78.dp, bottom = 124.dp)
}

@Composable
fun InfoRowView(row: InfoRow, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = row.label,
            modifier = Modifier.weight(0.9f),
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = row.value,
            modifier = Modifier.weight(1.1f),
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun InfoRowsCard(rows: List<InfoRow>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    Card(
        modifier = modifier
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

@Composable
fun InfoGroupView(
    group: InfoGroup,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
) {
    Column(modifier = modifier.padding(bottom = 8.dp)) {
        if (showTitle && !group.title.isNullOrBlank()) {
            SmallTitle(text = group.title)
        }
        InfoRowsCard(rows = group.rows)
    }
}

@Composable
fun RefreshAction(refreshing: Boolean, onRefresh: () -> Unit) {
    IconButton(onClick = onRefresh, enabled = !refreshing) {
        if (refreshing) {
            InfiniteProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MiuixTheme.colorScheme.primary,
                size = 22.dp,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = MiuixIcons.Symbol.Refresh.toImageVector(),
                contentDescription = "Обновить",
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun BackAction(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(
            imageVector = MiuixIcons.Symbol.Back.toImageVector(),
            contentDescription = "Назад",
            modifier = Modifier.size(24.dp),
        )
    }
}

fun sectionIcon(section: DeviceSection): ImageVector = when (section) {
    DeviceSection.DEVICE -> MiuixIcons.Symbol.MyDevice.toImageVector()
    DeviceSection.CPU -> MiuixIcons.Symbol.Processor.toImageVector()
    DeviceSection.GPU -> MiuixIcons.Symbol.GameConsole.toImageVector()
    DeviceSection.MEMORY -> MiuixIcons.Symbol.Ram.toImageVector()
    DeviceSection.STORAGE -> MiuixIcons.Symbol.AllSdCardData.toImageVector()
    DeviceSection.BATTERY -> MiuixIcons.Symbol.Battery.toImageVector()
    DeviceSection.DISPLAY -> MiuixIcons.Symbol.Resolution.toImageVector()
    DeviceSection.NETWORK -> MiuixIcons.Symbol.Wlan.toImageVector()
    DeviceSection.CAMERAS -> MiuixIcons.Symbol.Camera1.toImageVector()
    DeviceSection.SENSORS -> MiuixIcons.Symbol.Compass.toImageVector()
    DeviceSection.FEATURES -> MiuixIcons.Symbol.CoolFeatures.toImageVector()
}
