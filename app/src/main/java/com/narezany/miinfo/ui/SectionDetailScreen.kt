package com.narezany.miinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.narezany.miinfo.data.DeviceSection
import com.narezany.miinfo.data.MainUiState
import com.narezany.miinfo.data.batteryRows
import com.narezany.miinfo.data.batterySummary
import com.narezany.miinfo.data.withLive
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SectionDetailScreen(
    state: MainUiState,
    section: DeviceSection,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        if (snapshot == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.loading) {
                    InfiniteProgressIndicator(
                        color = MiuixTheme.colorScheme.primary,
                        size = 36.dp,
                        strokeWidth = 3.dp,
                    )
                } else {
                    Text(
                        text = state.error ?: "Данные пока недоступны",
                        modifier = Modifier.padding(horizontal = 32.dp),
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else {
            val live = state.live
            val batteryInfo = snapshot.battery.withLive(live)
            val baseGroups = snapshot.groups[section].orEmpty()
            val groups = if (section == DeviceSection.BATTERY && live != null) {
                baseGroups.map { group ->
                    if (group.title == "Батарея") group.copy(rows = batteryRows(batteryInfo)) else group
                }
            } else {
                baseGroups
            }
            val summary = if (section == DeviceSection.BATTERY && live != null) {
                batterySummary(batteryInfo)
            } else {
                snapshot.sectionSummaries[section].orEmpty()
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = screenContentPadding(),
            ) {
                item(key = "summary") {
                    SectionSummaryCard(section = section, summary = summary)
                }
                if (section == DeviceSection.CPU) {
                    item(key = "cpu-live-title") {
                        SmallTitle(text = "В реальном времени")
                    }
                    item(key = "cpu-live") {
                        CpuLiveCard(snapshot = snapshot, live = state.live)
                    }
                }
                if (groups.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = "Для этого раздела данные не найдены.",
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                } else {
                    itemsIndexed(
                        items = groups,
                        key = { index, _ -> "${section.name}-$index" },
                    ) { _, group ->
                        InfoGroupView(group = group)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionSummaryCard(section: DeviceSection, summary: String) {
    val content = MiuixTheme.colorScheme.onTertiaryContainer
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.tertiaryContainer,
            contentColor = content,
        ),
        insideMargin = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(content.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = sectionIcon(section),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = content,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = section.title,
                    style = MiuixTheme.textStyles.footnote2,
                    color = content.copy(alpha = 0.78f),
                )
                Text(
                    text = summary.ifBlank { "Нет данных" },
                    style = MiuixTheme.textStyles.title4,
                    color = content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
