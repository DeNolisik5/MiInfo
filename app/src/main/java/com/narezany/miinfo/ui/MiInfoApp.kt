package com.narezany.miinfo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.narezany.miinfo.MainViewModel
import com.narezany.miinfo.data.DeviceSection
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiInfoApp(
    viewModel: MainViewModel,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedSectionName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedSection = DeviceSection.entries.firstOrNull { it.name == selectedSectionName }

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

    BackHandler(enabled = selectedSection != null) {
        selectedSectionName = null
    }

    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val blurSupported = remember { isRuntimeShaderSupported() }
    val topBlurActive = settings.topBlur && blurSupported
    val bottomBlurActive = settings.bottomBlur && blurSupported
    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)

    val topTitle = when {
        selectedSection != null -> selectedSection.title
        selectedTab == 0 -> "MiInfo"
        selectedTab == 1 -> "Разделы"
        else -> "Настройки"
    }
    val topSubtitle = when {
        selectedSection != null -> state.snapshot?.sectionSummaries?.get(selectedSection).orEmpty()
        selectedTab == 0 -> state.snapshot?.let { "${it.device.manufacturer} ${it.device.model}" }
            ?: "Сведения об устройстве"
        selectedTab == 1 -> "Система и аппаратные компоненты"
        else -> "Оформление, размытие, root и live-данные"
    }

    val blurTint = MiuixTheme.colorScheme.surface.copy(alpha = if (dark) 0.52f else 0.48f)
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(blurTint, BlurBlendMode.SrcOver)),
        saturation = if (settings.os4Style) 1.25f else 1.08f,
    )

    val contentKey = selectedSection?.let { "section:${it.name}" } ?: "tab:$selectedTab"
    val glassBackdrop = if (blurSupported) backdrop else null
    val glassStyle = GlassDefaults.style(dark)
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        ) {
            AnimatedContent(
                targetState = contentKey,
                transitionSpec = {
                    val forward = when {
                        targetState.startsWith("section:") && !initialState.startsWith("section:") -> true
                        initialState.startsWith("section:") && !targetState.startsWith("section:") -> false
                        targetState.startsWith("tab:") && initialState.startsWith("tab:") -> {
                            val from = initialState.removePrefix("tab:").toIntOrNull() ?: 0
                            val to = targetState.removePrefix("tab:").toIntOrNull() ?: 0
                            to >= from
                        }
                        else -> true
                    }
                    appTransition(settings, forward)
                },
                label = "miinfoScreenTransition",
                modifier = Modifier.fillMaxSize(),
            ) { key ->
                when {
                    key.startsWith("section:") -> {
                        val section = DeviceSection.entries.firstOrNull {
                            it.name == key.removePrefix("section:")
                        }
                        if (section != null) {
                            SectionDetailScreen(
                                state = state,
                                section = section,
                                onBack = { selectedSectionName = null },
                                onRefresh = viewModel::refresh,
                            )
                        }
                    }
                    key == "tab:0" -> OverviewScreen(
                        state = state,
                        onRefresh = viewModel::refresh,
                        onOpenSection = { selectedSectionName = it.name },
                        onOpenSections = { selectedTab = 1 },
                    )
                    key == "tab:1" -> SectionsScreen(
                        state = state,
                        onRefresh = viewModel::refresh,
                        onOpenSection = { selectedSectionName = it.name },
                    )
                    else -> SettingsScreen(
                        state = state,
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        onRefresh = viewModel::refresh,
                    )
                }
            }
        }

        if (topBlurActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height((settings.blurBandHeight + 24f).dp)
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = settings.topBlurRadius,
                        gradient = ProgressiveBlur.Top,
                        colors = blurColors,
                        enabled = true,
                    )
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = if (dark) 0.22f else 0.18f)),
            )
        }
        if (bottomBlurActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((settings.blurBandHeight + 16f).dp)
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = settings.bottomBlurRadius,
                        gradient = ProgressiveBlur.Bottom,
                        colors = blurColors,
                        enabled = true,
                    )
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = if (dark) 0.22f else 0.18f)),
            )
        }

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
                largeTitle = topTitle,
                subtitle = topSubtitle,
                style = glassStyle,
                navigationIcon = {
                    if (selectedSection != null) {
                        GlassIconButton(
                            onClick = { selectedSectionName = null },
                            backdrop = glassBackdrop,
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
                    if (selectedSection != null) {
                        BackAction(onBack = { selectedSectionName = null })
                    }
                },
                actions = {
                    RefreshAction(refreshing = state.refreshing, onRefresh = viewModel::refresh)
                },
            )
        }

        if (selectedSection == null) {
            if (settings.os4Style) {
                GlassNavigationBar(
                    items = glassNavItems,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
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
                        onClick = { selectedTab = 0 },
                        icon = MiuixIcons.Symbol.HomeScreen.toImageVector(),
                        label = "Обзор",
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = MiuixIcons.Symbol.GridView.toImageVector(),
                        label = "Разделы",
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = MiuixIcons.Symbol.Settings.toImageVector(),
                        label = "Настройки",
                    )
                }
            }
        }
    }
}

private fun appTransition(settings: AppSettings, forward: Boolean): ContentTransform {
    val duration = settings.transitionDurationMs.coerceIn(50, 1000)
    if (!settings.animations) {
        return fadeIn(tween(0)) togetherWith fadeOut(tween(0))
    }
    val full = tween<Float>(duration)
    val half = tween<Float>(duration / 2)
    val slide = tween<IntOffset>(duration)
    return when (settings.transitionStyle) {
        AppTransitionStyle.SLIDE ->
            (slideInHorizontally(animationSpec = slide) { width -> if (forward) width else -width } +
                fadeIn(animationSpec = half)) togetherWith
                (slideOutHorizontally(animationSpec = slide) { width -> if (forward) -width / 3 else width / 3 } +
                    fadeOut(animationSpec = half))

        AppTransitionStyle.MODAL ->
            (slideInVertically(animationSpec = slide) { height -> height } + fadeIn(animationSpec = half)) togetherWith
                fadeOut(animationSpec = half)

        AppTransitionStyle.FADE ->
            fadeIn(animationSpec = full) togetherWith fadeOut(animationSpec = full)

        AppTransitionStyle.ZOOM ->
            (scaleIn(animationSpec = full, initialScale = 0.92f) + fadeIn(animationSpec = half)) togetherWith
                (scaleOut(animationSpec = full, targetScale = 1.04f) + fadeOut(animationSpec = half))
    }
}
