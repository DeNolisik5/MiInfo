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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.narezany.miinfo.data.InfoRow
import com.narezany.miinfo.data.MainUiState
import com.narezany.miinfo.data.RootStatus
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: MainUiState,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val blurSupported = isBlurRuntimeSupported()
    val glasmioSupported = isGlasmioBottomBarSupported()
    val glasmioActive = glasmioSupported && settings.bottomBarStyle == BottomBarStyle.GLASMIO
    val rootStatus = state.snapshot?.rootStatus
    val rootStatusLabel = when {
        !settings.rootMode -> RootStatus.DISABLED.label
        state.loading && rootStatus == null -> "Проверка…"
        rootStatus == null -> "Нет данных"
        else -> rootStatus.label
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenContentPadding(),
        ) {
            item(key = "appearance-title") {
                SmallTitle(text = "Оформление")
            }
            item(key = "theme") {
                ThemeCard(
                    themeMode = settings.themeMode,
                    onThemeModeChange = { onSettingsChange(settings.copy(themeMode = it)) },
                )
            }
            item(key = "appearance-switches") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    SwitchPreference(
                        checked = settings.monet,
                        onCheckedChange = { onSettingsChange(settings.copy(monet = it)) },
                        title = "Цвета Monet",
                        summary = "Динамическая палитра Material на основе обоев (Android 12+), иначе системная",
                    )
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    SwitchPreference(
                        checked = settings.os4Style,
                        onCheckedChange = { onSettingsChange(settings.copy(os4Style = it)) },
                        title = "Стиль MiuiX OS 4",
                        summary = "Стеклянная верхняя панель и плавающая навигация Miuix Glass",
                    )
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    SwitchPreference(
                        checked = settings.animations,
                        onCheckedChange = { onSettingsChange(settings.copy(animations = it)) },
                        title = "Анимация переходов",
                        summary = "Плавные переходы MiuiX между вкладками и разделами",
                    )
                }
            }
            item(key = "bottom-bar") {
                ChoiceCard(
                    title = "Нижняя панель",
                    summary = if (glasmioSupported) {
                        "Miuix или Glasmio — стеклянная панель с жидким стеклом поверх содержимого"
                    } else {
                        "Glasmio доступен только на Android 13 и новее"
                    },
                    options = BottomBarStyle.entries.map { style ->
                        ChoiceOption(
                            label = style.label,
                            selected = settings.bottomBarStyle == style,
                            enabled = style != BottomBarStyle.GLASMIO || glasmioSupported,
                            onClick = { onSettingsChange(settings.copy(bottomBarStyle = style)) },
                        )
                    },
                    columns = 2,
                )
            }
            item(key = "transition") {
                ChoiceCard(
                    title = "Переход MiuiX",
                    summary = if (settings.animations) "Навигация MiuiX: выберите тип анимации" else "Включите анимацию переходов",
                    options = AppTransitionStyle.entries.map { style ->
                        ChoiceOption(
                            label = style.label,
                            selected = settings.transitionStyle == style,
                            enabled = settings.animations,
                            onClick = { onSettingsChange(settings.copy(transitionStyle = style)) },
                        )
                    },
                    columns = 2,
                )
            }
            item(key = "transition-duration") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    SliderPreference(
                        value = settings.transitionDurationMs.toFloat(),
                        onValueChange = {
                            onSettingsChange(settings.copy(transitionDurationMs = it.roundToInt().coerceIn(150, 600)))
                        },
                        title = "Длительность перехода MiuiX",
                        summary = "Скорость анимации между страницами",
                        valueText = "${settings.transitionDurationMs} мс",
                        valueRange = 150f..600f,
                        enabled = settings.animations,
                    )
                }
            }

            item(key = "blur-title") {
                SmallTitle(text = if (blurSupported) "Размытие и стекло" else "Стекло")
            }
            item(key = "blur-switches") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    if (blurSupported) {
                        SwitchPreference(
                            checked = settings.topBlur,
                            onCheckedChange = { onSettingsChange(settings.copy(topBlur = it)) },
                            title = "Размытие сверху",
                            summary = "Прогрессивное размытие под верхней панелью",
                        )
                        HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                        SwitchPreference(
                            checked = settings.bottomBlur,
                            onCheckedChange = { onSettingsChange(settings.copy(bottomBlur = it)) },
                            title = "Размытие снизу",
                            summary = if (glasmioActive) {
                                "Не используется с нижней панелью Glasmio"
                            } else {
                                "Прогрессивное размытие под нижней навигацией Miuix"
                            },
                            enabled = !glasmioActive,
                        )
                        HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    }
                    SwitchPreference(
                        checked = settings.os4TopGradient,
                        onCheckedChange = { onSettingsChange(settings.copy(os4TopGradient = it)) },
                        title = "Верхний градиент OS 4",
                        summary = "Затемняющая полоса без размытия под верхней панелью OS 4",
                        enabled = settings.os4Style,
                    )
                }
            }
            if (blurSupported) {
                item(key = "blur-sliders") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        SliderPreference(
                            value = settings.topBlurRadius,
                            onValueChange = {
                                onSettingsChange(settings.copy(topBlurRadius = it.coerceIn(4f, 64f)))
                            },
                            title = "Сила размытия сверху",
                            summary = "Радиус размытия верхней кромки",
                            valueText = "${settings.topBlurRadius.roundToInt()} dp",
                            valueRange = 4f..64f,
                            enabled = settings.topBlur,
                        )
                        HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                        SliderPreference(
                            value = settings.bottomBlurRadius,
                            onValueChange = {
                                onSettingsChange(settings.copy(bottomBlurRadius = it.coerceIn(4f, 64f)))
                            },
                            title = "Сила размытия снизу",
                            summary = "Радиус размытия нижней кромки",
                            valueText = "${settings.bottomBlurRadius.roundToInt()} dp",
                            valueRange = 4f..64f,
                            enabled = settings.bottomBlur && !glasmioActive,
                        )
                        HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                        SliderPreference(
                            value = settings.topBlurBandHeight,
                            onValueChange = {
                                onSettingsChange(settings.copy(topBlurBandHeight = it.coerceIn(48f, 240f)))
                            },
                            title = "Высота области размытия сверху",
                            summary = "Начало и размер верхней полосы прогрессивного размытия",
                            valueText = "${settings.topBlurBandHeight.roundToInt()} dp",
                            valueRange = 48f..240f,
                            enabled = settings.topBlur,
                        )
                        HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                        SliderPreference(
                            value = settings.bottomBlurBandHeight,
                            onValueChange = {
                                onSettingsChange(settings.copy(bottomBlurBandHeight = it.coerceIn(48f, 240f)))
                            },
                            title = "Высота области размытия снизу",
                            summary = "Начало и размер нижней полосы прогрессивного размытия",
                            valueText = "${settings.bottomBlurBandHeight.roundToInt()} dp",
                            valueRange = 48f..240f,
                            enabled = settings.bottomBlur && !glasmioActive,
                        )
                    }
                }
            }

            item(key = "live-title") {
                SmallTitle(text = "Live-данные")
            }
            item(key = "live-speed") {
                ChoiceCard(
                    title = "Скорость обновления",
                    summary = "Real-Time — 0,25 с, лучше всего с root (один быстрый su-запрос за тик)",
                    options = LIVE_INTERVAL_OPTIONS_MS.map { interval ->
                        ChoiceOption(
                            label = liveIntervalLabel(interval),
                            selected = settings.liveIntervalMs == interval,
                            onClick = { onSettingsChange(settings.copy(liveIntervalMs = interval)) },
                        )
                    },
                    columns = 3,
                )
            }

            item(key = "root-title") {
                SmallTitle(text = "Доступ root")
            }
            item(key = "root-switch") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    SwitchPreference(
                        checked = settings.rootMode,
                        onCheckedChange = { onSettingsChange(settings.copy(rootMode = it)) },
                        title = "Режим root",
                        summary = "Точные частоты и температуры, GPU sysfs, ток и ёмкость батареи, данные ядра. " +
                            "При первом включении su запросит доступ.",
                    )
                }
            }
            item(key = "root-info") {
                InfoRowsCard(
                    rows = listOf(
                        InfoRow("Статус root", rootStatusLabel),
                        InfoRow(
                            "Без root",
                            "Публичные API Android, /proc и /sys; часть значений скрыта системой",
                        ),
                        InfoRow(
                            "С root",
                            "Дополнительные термозоны, точные sysfs-частоты CPU/GPU, ёмкость и ток батареи, SELinux и монтирования",
                        ),
                    ),
                )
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
                        InfoRow("Версия", "1.7.2.1"),
                        InfoRow("Интерфейс", "Miuix · Jetpack Compose"),
                        InfoRow("Платформа", "Android 8.0+"),
                        InfoRow("Режим работы", "Только офлайн"),
                    ),
                )
            }
            item(key = "footer") {
                Text(
                    text = "MiInfo не запрашивает разрешения, не собирает статистику и не передаёт данные третьим лицам. " +
                        "Root-режим включается только вручную и не используется, пока выключен.",
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private data class ChoiceOption(
    val label: String,
    val selected: Boolean,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
private fun ChoiceCard(
    title: String,
    summary: String?,
    options: List<ChoiceOption>,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        insideMargin = PaddingValues(16.dp),
    ) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.title4,
            color = MiuixTheme.colorScheme.onSurface,
        )
        if (!summary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = summary,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(columns.coerceAtLeast(1)).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowOptions.forEach { option ->
                        val selected = option.selected && option.enabled
                        Button(
                            onClick = option.onClick,
                            modifier = Modifier.weight(1f),
                            enabled = option.enabled,
                            colors = if (selected) {
                                ButtonDefaults.buttonColorsPrimary()
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            insideMargin = PaddingValues(horizontal = 6.dp, vertical = 11.dp),
                        ) {
                            Text(
                                text = option.label,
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
                    repeat(columns - rowOptions.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    ChoiceCard(
        title = "Тёмная тема",
        summary = "Применяется сразу и запоминается на устройстве",
        options = ThemeMode.entries.map { mode ->
            ChoiceOption(
                label = mode.label,
                selected = themeMode == mode,
                onClick = { onThemeModeChange(mode) },
            )
        },
        columns = 3,
    )
}

private fun liveIntervalLabel(ms: Long): String = when (ms) {
    250L -> "Real-Time"
    500L -> "0,5 с"
    1000L -> "1 с"
    2000L -> "2 с"
    5000L -> "5 с"
    10000L -> "10 с"
    else -> "${ms / 1000.0} с"
}

private fun formatClock(millis: Long): String =
    runCatching { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis)) }
        .getOrDefault("—")
