package com.narezany.miinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.narezany.miinfo.MainViewModel
import com.narezany.miinfo.data.DeviceSection
import com.narezany.miinfo.data.sectionSummary
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavController
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.runtime.NavProgrammaticEasing
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Serializable
internal sealed interface MiRoute : NavKey {
    @Serializable
    data object Overview : MiRoute

    @Serializable
    data object Sections : MiRoute

    @Serializable
    data object Settings : MiRoute

    @Serializable
    data class SectionDetail(val section: String) : MiRoute
}

@Composable
fun MiInfoApp(
    viewModel: MainViewModel,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController<MiRoute>(MiRoute.Overview)
    val backStack = navController.backStack

    val currentRoute = backStack.lastOrNull() as? MiRoute ?: MiRoute.Overview
    val currentTabRoute = backStack.lastOrNull { route ->
        route is MiRoute.Overview || route is MiRoute.Sections || route is MiRoute.Settings
    } as? MiRoute ?: MiRoute.Overview
    val detailSection = (currentRoute as? MiRoute.SectionDetail)?.let { route ->
        DeviceSection.entries.firstOrNull { it.name == route.section }
    }
    val selectedTab = when (currentTabRoute) {
        MiRoute.Sections -> 1
        MiRoute.Settings -> 2
        else -> 0
    }

    fun selectTab(index: Int) {
        val target = when (index) {
            0 -> MiRoute.Overview
            1 -> MiRoute.Sections
            else -> MiRoute.Settings
        }
        if (backStack.lastOrNull() == target) return
        // Keep tab switches as real push/pop changes so MiuiX's depth-driven animation runs.
        val existingIndex = backStack.indexOfLast { it == target }
        if (existingIndex >= 0) {
            while (backStack.size > existingIndex + 1) backStack.removeAt(backStack.lastIndex)
        } else {
            backStack.add(target)
        }
    }

    fun openSection(section: DeviceSection) {
        val route = MiRoute.SectionDetail(section.name)
        if (backStack.lastOrNull() != route) navController.push(route)
    }

    LaunchedEffect(settings.rootMode, settings.liveIntervalMs) {
        viewModel.applySettings(settings)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            viewModel.setForeground(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setForeground(false)
        }
    }

    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val blurSupported = remember { isBlurRuntimeSupported() }
    val glasmioSupported = remember { isGlasmioBottomBarSupported() }
    val glasmioActive = glasmioSupported && settings.bottomBarStyle == BottomBarStyle.GLASMIO
    val topBlurActive = settings.topBlur && blurSupported
    // Detail screens have no bottom navigation bar, so their bottom blur band is unnecessary.
    // Glasmio samples the page itself and therefore replaces Miuix's bottom blur band.
    val bottomBlurActive = settings.bottomBlur && blurSupported && detailSection == null && !glasmioActive
    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)

    val topTitle = when (currentRoute) {
        is MiRoute.SectionDetail -> detailSection?.title ?: "Раздел"
        MiRoute.Overview -> "MiInfo"
        MiRoute.Sections -> "Разделы"
        MiRoute.Settings -> "Настройки"
    }
    val topSubtitle = when (currentRoute) {
        is MiRoute.SectionDetail -> detailSection?.let { section ->
            state.snapshot?.sectionSummary(section, state.live)
        }.orEmpty()
        MiRoute.Overview -> state.snapshot?.let { "${it.device.manufacturer} ${it.device.model}" }
            ?: "Сведения об устройстве"
        MiRoute.Sections -> "Система и аппаратные компоненты"
        MiRoute.Settings -> "Оформление, размытие, root и live-данные"
    }

    // Pure blur: no extra translucent gray fill over the blurred band.
    val blurColors = BlurDefaults.blurColors(
        saturation = if (settings.os4Style) 1.25f else 1.08f,
    )

    val glassBackdrop = if (blurSupported) backdrop else null
    val glassStyle = GlassDefaults.style(dark)
    val glassSurface = MiuixTheme.colorScheme.surface
    val glassBandBrush: Brush = if (settings.os4TopGradient) {
        remember(glassSurface) { GlassTopAppBarDefaults.bandBrush(glassSurface) }
    } else {
        remember { SolidColor(Color.Transparent) }
    }
    val glassNavItems = remember {
        listOf(
            GlassNavigationItem(
                icon = MiuixIcons.Symbol.HomeScreen.toImageVector(),
                label = "Обзор",
                contentDescription = "Обзор",
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Symbol.GridView.toImageVector(),
                label = "Разделы",
                contentDescription = "Разделы",
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Symbol.Settings.toImageVector(),
                label = "Настройки",
                contentDescription = "Настройки",
            ),
        )
    }

    val navTransition = remember(settings.animations, settings.transitionStyle, settings.transitionDurationMs) {
        miuixTransition(settings)
    }
    val cornerRadius = rememberNavSystemCornerRadius()
    val navEffects = NavDisplayEffects(
        enableCornerClip = true,
        cornerClipRadius = cornerRadius,
        cornerClipMode = top.yukonga.miuix.kmp.nav.core.NavCornerClipMode.Leading,
        dimAmount = if (settings.animations) 0.28f else 0f,
        blockInputDuringTransition = true,
        backdropColor = MiuixTheme.colorScheme.surface,
    )

    val pageContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        ) {
            NavDisplay(
                backStack = backStack,
                modifier = Modifier.fillMaxSize(),
                onBack = { navController.pop() },
                transition = navTransition,
                effects = navEffects,
            ) {
                entry<MiRoute.Overview> {
                    OverviewScreen(
                        state = state,
                        onRefresh = viewModel::refresh,
                        onOpenSection = { openSection(it) },
                        onOpenSections = { selectTab(1) },
                    )
                }
                entry<MiRoute.Sections> {
                    SectionsScreen(
                        state = state,
                        onRefresh = viewModel::refresh,
                        onOpenSection = { openSection(it) },
                    )
                }
                entry<MiRoute.Settings> {
                    SettingsScreen(
                        state = state,
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        onRefresh = viewModel::refresh,
                    )
                }
                entry<MiRoute.SectionDetail> { route ->
                    val section = DeviceSection.entries.firstOrNull { it.name == route.section }
                    if (section != null) {
                        SectionDetailScreen(
                            state = state,
                            section = section,
                            onBack = { navController.pop() },
                            onRefresh = viewModel::refresh,
                        )
                    } else {
                        SectionsScreen(
                            state = state,
                            onRefresh = viewModel::refresh,
                            onOpenSection = { openSection(it) },
                        )
                    }
                }
            }
        }
    }

    val topBlur: @Composable BoxScope.() -> Unit = {
        if (topBlurActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(settings.topBlurBandHeight.dp)
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = settings.topBlurRadius,
                        gradient = ProgressiveBlur.Top,
                        colors = blurColors,
                        enabled = true,
                    ),
            )
        }
    }

    val topBar: @Composable BoxScope.() -> Unit = {
        if (settings.os4Style) {
            GlassTopAppBar(
                title = topTitle,
                isContentScrolled = true,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                expandable = false,
                progressiveBlur = false,
                backdrop = glassBackdrop,
                bandBrush = glassBandBrush,
                largeTitle = topTitle,
                subtitle = topSubtitle,
                style = glassStyle,
                navigationIcon = {
                    if (detailSection != null) {
                        GlassIconButton(
                            onClick = { navController.pop() },
                            backdrop = glassBackdrop,
                            inheritTopBarMaterial = false,
                            style = glassStyle,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                                contentDescription = "Назад",
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    }
                },
                actions = {
                    RefreshAction(refreshing = state.refreshing, onRefresh = viewModel::refresh)
                },
            )
        } else {
            SmallTopAppBar(
                title = topTitle,
                subtitle = topSubtitle,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                color = if (topBlurActive) Color.Transparent else MiuixTheme.colorScheme.surface,
                navigationIcon = {
                    if (detailSection != null) {
                        BackAction(onBack = { navController.pop() })
                    }
                },
                actions = {
                    RefreshAction(refreshing = state.refreshing, onRefresh = viewModel::refresh)
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        if (glasmioActive) {
            GlasmioBackdropLayout(
                modifier = Modifier.fillMaxSize(),
                content = { pageContent() },
                overlay = {
                    topBlur()
                    topBar()
                    if (detailSection == null) {
                        GlasmioBottomNavigationBar(
                            selectedIndex = selectedTab,
                            onSelect = { selectTab(it) },
                            isDark = dark,
                            monetAccent = if (settings.monet) MiuixTheme.colorScheme.primary else null,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .navigationBarsPadding()
                                .padding(bottom = 8.dp),
                        )
                    }
                },
            )
        } else {
            pageContent()
            topBlur()
            if (bottomBlurActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(settings.bottomBlurBandHeight.dp)
                        .progressiveTextureBlur(
                            backdrop = backdrop,
                            shape = RectangleShape,
                            blurRadius = settings.bottomBlurRadius,
                            gradient = ProgressiveBlur.Bottom,
                            colors = blurColors,
                            enabled = true,
                        ),
                )
            }
            topBar()

            if (detailSection == null) {
                if (settings.os4Style) {
                    GlassNavigationBar(
                        items = glassNavItems,
                        selectedIndex = selectedTab,
                        onSelect = { selectTab(it) },
                        backdrop = glassBackdrop,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp),
                        style = glassStyle,
                    )
                } else {
                    NavigationBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        color = if (bottomBlurActive) Color.Transparent else MiuixTheme.colorScheme.surface,
                        showDivider = !bottomBlurActive,
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectTab(0) },
                            icon = MiuixIcons.Symbol.HomeScreen.toImageVector(),
                            label = "Обзор",
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectTab(1) },
                            icon = MiuixIcons.Symbol.GridView.toImageVector(),
                            label = "Разделы",
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { selectTab(2) },
                            icon = MiuixIcons.Symbol.Settings.toImageVector(),
                            label = "Настройки",
                        )
                    }
                }
            }
        }
    }
}

/** MiuiX navigation transition runtime with the selected style and duration. */
private fun miuixTransition(settings: AppSettings): NavTransition {
    if (!settings.animations) return NavTransitions.None
    val duration = settings.transitionDurationMs.coerceIn(150, 600)
    val motion = NavMotion(
        programmatic = NavSettleSpec.Tween(
            durationMillis = duration,
            easing = NavProgrammaticEasing,
        ),
    )
    return when (settings.transitionStyle) {
        // MiuiX built-in MiuixDefault geometry: full-width slide + quarter parallax + soft alpha.
        AppTransitionStyle.SLIDE -> navGraphicsTransition(opaqueDepth = 1f, motion = motion) { scope ->
            val width = scope.layoutSize.width.toFloat()
            val d = scope.relativeDepth
            val rtl = scope.layoutDirection == LayoutDirection.Rtl
            if (d <= 0f) {
                translationX = ((if (rtl) -1f else 1f) * (-d).coerceIn(0f, 1f) * width).roundToInt().toFloat()
            } else {
                val covered = d.coerceIn(0f, 1f)
                translationX = (if (rtl) 1f else -1f) * covered * width * 0.25f
                alpha = 1f - 0.1f * covered
            }
        }

        // MiuiX Modal geometry: bottom-up page, lower layer stays visible.
        AppTransitionStyle.MODAL -> navGraphicsTransition(opaqueDepth = 2f, motion = motion) { scope ->
            val d = scope.relativeDepth
            if (d <= 0f) {
                translationY = (-d).coerceIn(0f, 1f) * scope.layoutSize.height.toFloat()
            }
        }

        AppTransitionStyle.FADE -> navGraphicsTransition(opaqueDepth = 1f, motion = motion) { scope ->
            val d = scope.relativeDepth
            alpha = if (d <= 0f) (1f + d).coerceIn(0f, 1f) else (1f - d).coerceIn(0f, 1f)
        }

        AppTransitionStyle.ZOOM -> navGraphicsTransition(opaqueDepth = 1f, motion = motion) { scope ->
            val d = scope.relativeDepth
            if (d <= 0f) {
                val p = (-d).coerceIn(0f, 1f)
                val s = 1f - 0.08f * p
                scaleX = s
                scaleY = s
                alpha = 1f - p
            } else {
                val p = d.coerceIn(0f, 1f)
                val s = 1f + 0.04f * p
                scaleX = s
                scaleY = s
            }
        }
    }
}
