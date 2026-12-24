package com.narezany.miinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.narezany.miinfo.data.InfoRow
import com.narezany.miinfo.data.MainUiState
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    state: MainUiState,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        SmallTopAppBar(
            title = "Настройки",
            subtitle = "Оформление и конфиденциальность",
            actions = { RefreshAction(refreshing = state.refreshing, onRefresh = onRefresh) },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item(key = "theme-title") {
                SmallTitle(text = "Оформление")
            }
            item(key = "theme") {
                ThemeCard(themeMode = themeMode, onThemeModeChange = onThemeModeChange)
            }
            item(key = "privacy-title") {
                SmallTitle(text = "Конфиденциальность")
            }
            item(key = "privacy") {
                InfoRowsCard(
                    rows = listOf(
                        InfoRow("Источник данных", "Android API, /proc и /sys"),
                        InfoRow("Сеть", "Не используется"),
                        InfoRow("Разрешения", "Не требуются"),
                        InfoRow("Передача данных", "Отсутствует"),
                    ),
                )
            }
            item(key = "update-title") {
                SmallTitle(text = "Обновление")
            }
            item(key = "update") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    ArrowPreference(
                        title = "Обновить сведения",
                        summary = state.snapshot?.let {
                            "Последнее обновление: ${formatClock(it.loadedAtMillis)}"
                        } ?: "Данные ещё не загружены",
                        onClick = if (state.refreshing) null else onRefresh,
                        enabled = !state.refreshing,
                    )
                }
            }
            item(key = "about-title") {
                SmallTitle(text = "О приложении")
            }
            item(key = "about") {
                InfoRowsCard(
                    rows = listOf(
                        InfoRow("Версия", "1.0.0"),
                        InfoRow("Интерфейс", "Miuix · Jetpack Compose"),
                        InfoRow("Платформа", "Android 8.0+"),
                        InfoRow("Режим работы", "Только офлайн"),
                    ),
                )
            }
            item(key = "footer") {
                Text(
                    text = "MiInfo не запрашивает разрешения, не собирает статистику и не передаёт данные третьим лицам.",
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun ThemeCard(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp),
    ) {
        Text(
            text = "Тёмная тема",
            style = MiuixTheme.textStyles.title4,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Применяется сразу и запоминается на устройстве",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                val selected = mode == themeMode
                Button(
                    onClick = { onThemeModeChange(mode) },
                    modifier = Modifier.weight(1f),
                    colors = if (selected) {
                        ButtonDefaults.buttonColorsPrimary()
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 11.dp),
                ) {
                    Text(
                        text = mode.label,
                        style = MiuixTheme.textStyles.body2,
                        color = if (selected) {
                            MiuixTheme.colorScheme.onPrimary
                        } else {
                            MiuixTheme.colorScheme.onSecondaryVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun formatClock(millis: Long): String =
    runCatching { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis)) }
        .getOrDefault("—")
