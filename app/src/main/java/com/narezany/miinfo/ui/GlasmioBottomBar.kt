package com.narezany.miinfo.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.glasmioColorScheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * Keeps the Glasmio-only types out of MiInfoApp so the app can still load on Android 8–12,
 * where Glasmio is hidden and Miuix remains the only bottom navigation bar.
 */
@Composable
internal fun GlasmioBackdropLayout(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    GlasmioBackdropHost(
        modifier = modifier,
        sampledContent = { content() },
        overlayContent = { overlay() },
    )
}

/**
 * Glasmio's Liquid Glass bottom bar. The host records the page content and exposes it as
 * [io.github.neoruaa.glasmio.glass.LocalGlassBackdrop] for the glass material.
 */
@Composable
internal fun GlasmioBottomNavigationBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    isDark: Boolean,
    monetAccent: Color?,
    modifier: Modifier = Modifier,
) {
    val compactProgress = remember { mutableFloatStateOf(0f) }
    val items = remember(selectedIndex) {
        listOf(
            GlasmioTabItem(
                key = 0,
                label = "Обзор",
                symbol = if (selectedIndex == 0) SfSymbol.HouseFilled else SfSymbol.House,
                contentDescription = "Обзор",
            ),
            GlasmioTabItem(
                key = 1,
                label = "Разделы",
                symbol = if (selectedIndex == 1) SfSymbol.SquareStackFilled else SfSymbol.SquareStack,
                contentDescription = "Разделы",
            ),
            GlasmioTabItem(
                key = 2,
                label = "Настройки",
                symbol = SfSymbol.Gearshape,
                contentDescription = "Настройки",
            ),
        )
    }

    // Follow the Monet palette when enabled; otherwise keep Glasmio's default blue accent.
    val colorScheme = remember(isDark, monetAccent) {
        if (monetAccent != null) {
            glasmioColorScheme(isDark, monetAccent)
        } else {
            glasmioColorScheme(isDark)
        }
    }
    GlasmioTheme(isDark = isDark, colorScheme = colorScheme) {
        GlasmioIconProvider(resolver = MiInfoGlasmioIconResolver) {
            GlasmioNavigationBar(
                items = items,
                selectedKey = selectedIndex,
                onSelected = onSelect,
                onExpand = {},
                compactProgress = compactProgress,
                compactSize = CompactBottomControlSize,
                modifier = modifier,
            )
        }
    }
}

/**
 * Reuses MiInfo's existing Miuix icons instead of loading SF Symbols assets. Every symbol used
 * by the bar must resolve to a non-null vector so the SFCompose fallback is never reached.
 */
private object MiInfoGlasmioIconResolver : GlasmioIconResolver {
    private val home: ImageVector = MiuixIcons.Symbol.HomeScreen.toImageVector()
    private val sections: ImageVector = MiuixIcons.Symbol.GridView.toImageVector()
    private val settings: ImageVector = MiuixIcons.Symbol.Settings.toImageVector()

    override fun resolve(systemName: String): ImageVector? = when {
        systemName.startsWith("house") -> home
        systemName.startsWith("square.stack") || systemName.startsWith("square.3.layers") -> sections
        systemName.startsWith("gear") -> settings
        else -> null
    }
}
