package com.narezany.miinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.narezany.miinfo.data.DeviceSection
import com.narezany.miinfo.data.MainUiState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SectionsScreen(
    state: MainUiState,
    onRefresh: () -> Unit,
    onOpenSection: (DeviceSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        SmallTopAppBar(
            title = "Разделы",
            subtitle = "Система и аппаратные компоненты",
            actions = { RefreshAction(refreshing = state.refreshing, onRefresh = onRefresh) },
        )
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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item(key = "title") {
                    SmallTitle(text = "Компоненты")
                }
                item(key = "list") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        DeviceSection.entries.forEachIndexed { index, section ->
                            if (index > 0) {
                                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                            }
                            ArrowPreference(
                                title = section.title,
                                summary = snapshot.sectionSummaries[section] ?: "Нет данных",
                                startAction = { SectionBadge(section) },
                                onClick = { onOpenSection(section) },
                            )
                        }
                    }
                }
                item(key = "note") {
                    Text(
                        text = "Все сведения считываются локально из Android, /proc и /sys. " +
                            "Часть параметров может быть скрыта производителем без root-доступа.",
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionBadge(section: DeviceSection) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MiuixTheme.colorScheme.tertiaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = sectionIcon(section),
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = MiuixTheme.colorScheme.onTertiaryContainer,
        )
    }
}
