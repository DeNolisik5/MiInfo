package com.narezany.miinfo.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** User-selectable appearance. */
enum class ThemeMode(val label: String) {
    SYSTEM("Система"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
}

/** Page transition animation style. */
enum class AppTransitionStyle(val label: String) {
    SLIDE("MiuiX"),
    MODAL("Снизу"),
    FADE("Затухание"),
    ZOOM("Масштаб"),
}

/** Bottom navigation bar appearance. */
enum class BottomBarStyle(val label: String) {
    MIUIX("Miuix"),
    GLASMIO("Glasmio"),
}

/** Possible live refresh intervals in milliseconds. */
val LIVE_INTERVAL_OPTIONS_MS = listOf(250L, 500L, 1000L, 2000L, 5000L, 10000L)

/** Blur requires Android 13's RuntimeShader; Miuix uses the same API 33 cutoff. */
fun isBlurRuntimeSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Glasmio Liquid Glass also requires Android 13's RuntimeShader. */
fun isGlasmioBottomBarSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

const val DEFAULT_TOP_BLUR_BAND_HEIGHT_DP = 110f
const val DEFAULT_BOTTOM_BLUR_BAND_HEIGHT_DP = 76f

/** All visual, live-update and root preferences of MiInfo. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val monet: Boolean = false,
    val os4Style: Boolean = false,
    val os4TopGradient: Boolean = !isBlurRuntimeSupported(),
    val topBlur: Boolean = isBlurRuntimeSupported(),
    val bottomBlur: Boolean = isBlurRuntimeSupported(),
    val topBlurRadius: Float = 24f,
    val bottomBlurRadius: Float = 24f,
    val topBlurBandHeight: Float = DEFAULT_TOP_BLUR_BAND_HEIGHT_DP,
    val bottomBlurBandHeight: Float = DEFAULT_BOTTOM_BLUR_BAND_HEIGHT_DP,
    val animations: Boolean = true,
    val bottomBarStyle: BottomBarStyle = BottomBarStyle.MIUIX,
    val transitionStyle: AppTransitionStyle = AppTransitionStyle.SLIDE,
    val transitionDurationMs: Int = 500,
    val liveIntervalMs: Long = 2000L,
    val rootMode: Boolean = false,
)

/** Stores user preferences in the app's private storage. */
object SettingsPrefs {
    private const val FILE_NAME = "miinfo_settings"
    private const val CURRENT_SETTINGS_VERSION = 4
    private const val DEFAULT_TOP_HEIGHT_170_DP = 120f
    private const val DEFAULT_BOTTOM_HEIGHT_170_DP = 112f
    private const val DEFAULT_TOP_HEIGHT_171_DP = 76f
    private const val DEFAULT_BOTTOM_HEIGHT_171_DP = 76f
    private const val LEGACY_DEFAULT_BAND_HEIGHT_DP = 96f
    private const val KEY_SETTINGS_VERSION = "settings_version"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_MONET = "monet"
    private const val KEY_OS4 = "os4_style"
    private const val KEY_OS4_TOP_GRADIENT = "os4_top_gradient"
    private const val KEY_TOP_BLUR = "top_blur"
    private const val KEY_BOTTOM_BLUR = "bottom_blur"
    private const val KEY_TOP_BLUR_RADIUS = "top_blur_radius"
    private const val KEY_BOTTOM_BLUR_RADIUS = "bottom_blur_radius"
    private const val KEY_BLUR_BAND_HEIGHT = "blur_band_height"
    private const val KEY_TOP_BLUR_HEIGHT = "top_blur_height"
    private const val KEY_BOTTOM_BLUR_HEIGHT = "bottom_blur_height"
    private const val KEY_ANIMATIONS = "animations"
    private const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
    private const val KEY_TRANSITION_STYLE = "transition_style"
    private const val KEY_TRANSITION_DURATION = "transition_duration"
    private const val KEY_LIVE_INTERVAL = "live_interval_ms"
    private const val KEY_ROOT_MODE = "root_mode"

    fun load(context: Context): AppSettings {
        val blurSupported = isBlurRuntimeSupported()
        val defaultTopBlur = blurSupported
        val defaultBottomBlur = blurSupported
        val defaultOs4TopGradient = !blurSupported
        val prefs = runCatching {
            context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return AppSettings()
        val theme = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
            ?.let { raw -> ThemeMode.entries.firstOrNull { it.name == raw } }
            ?: ThemeMode.SYSTEM
        val transition = prefs.getString(KEY_TRANSITION_STYLE, AppTransitionStyle.SLIDE.name)
            ?.let { raw -> AppTransitionStyle.entries.firstOrNull { it.name == raw } }
            ?: AppTransitionStyle.SLIDE
        val storedBottomBar = prefs.getString(KEY_BOTTOM_BAR_STYLE, BottomBarStyle.MIUIX.name)
            ?.let { raw -> BottomBarStyle.entries.firstOrNull { it.name == raw } }
            ?: BottomBarStyle.MIUIX
        val bottomBarStyle = if (isGlasmioBottomBarSupported()) {
            storedBottomBar
        } else {
            BottomBarStyle.MIUIX
        }
        val live = prefs.getLong(KEY_LIVE_INTERVAL, 2000L)
            .takeIf { it in LIVE_INTERVAL_OPTIONS_MS }
            ?: 2000L
        val storedVersion = prefs.getInt(KEY_SETTINGS_VERSION, 0)
        val migrating = storedVersion < CURRENT_SETTINGS_VERSION

        // 1.7.0 saved every default on any settings change and used true/true/true for
        // blur/blur/gradient with 120/112 dp bands. Migrate only untouched legacy defaults.
        fun migratedToggle(key: String, oldDefault: Boolean, newDefault: Boolean): Boolean {
            if (!prefs.contains(key)) return newDefault
            val stored = prefs.getBoolean(key, oldDefault)
            return if (storedVersion < 2 && stored == oldDefault) newDefault else stored
        }

        val legacyBand = if (prefs.contains(KEY_BLUR_BAND_HEIGHT)) {
            prefs.getFloat(KEY_BLUR_BAND_HEIGHT, LEGACY_DEFAULT_BAND_HEIGHT_DP).coerceIn(48f, 160f)
        } else {
            null
        }
        val topBlurBandHeight = when {
            prefs.contains(KEY_TOP_BLUR_HEIGHT) -> {
                val stored = prefs.getFloat(KEY_TOP_BLUR_HEIGHT, DEFAULT_TOP_HEIGHT_170_DP)
                    .coerceIn(48f, 240f)
                when {
                    storedVersion < 2 && stored == DEFAULT_TOP_HEIGHT_170_DP ->
                        DEFAULT_TOP_BLUR_BAND_HEIGHT_DP
                    storedVersion == 2 && stored == DEFAULT_TOP_HEIGHT_171_DP ->
                        DEFAULT_TOP_BLUR_BAND_HEIGHT_DP
                    else -> stored
                }
            }
            legacyBand != null -> {
                if (legacyBand == LEGACY_DEFAULT_BAND_HEIGHT_DP) {
                    DEFAULT_TOP_BLUR_BAND_HEIGHT_DP
                } else {
                    (legacyBand + 24f).coerceIn(48f, 240f)
                }
            }
            else -> DEFAULT_TOP_BLUR_BAND_HEIGHT_DP
        }
        val bottomBlurBandHeight = when {
            prefs.contains(KEY_BOTTOM_BLUR_HEIGHT) -> {
                val stored = prefs.getFloat(KEY_BOTTOM_BLUR_HEIGHT, DEFAULT_BOTTOM_HEIGHT_170_DP)
                    .coerceIn(48f, 240f)
                if (storedVersion < 2 && stored == DEFAULT_BOTTOM_HEIGHT_170_DP) {
                    DEFAULT_BOTTOM_BLUR_BAND_HEIGHT_DP
                } else {
                    stored
                }
            }
            legacyBand != null -> {
                if (legacyBand == LEGACY_DEFAULT_BAND_HEIGHT_DP) {
                    DEFAULT_BOTTOM_BLUR_BAND_HEIGHT_DP
                } else {
                    (legacyBand + 16f).coerceIn(48f, 240f)
                }
            }
            else -> DEFAULT_BOTTOM_BLUR_BAND_HEIGHT_DP
        }

        val settings = AppSettings(
            themeMode = theme,
            monet = prefs.getBoolean(KEY_MONET, false),
            os4Style = prefs.getBoolean(KEY_OS4, false),
            os4TopGradient = migratedToggle(KEY_OS4_TOP_GRADIENT, true, defaultOs4TopGradient),
            topBlur = migratedToggle(KEY_TOP_BLUR, true, defaultTopBlur),
            bottomBlur = migratedToggle(KEY_BOTTOM_BLUR, true, defaultBottomBlur),
            topBlurRadius = prefs.getFloat(KEY_TOP_BLUR_RADIUS, 24f).coerceIn(4f, 64f),
            bottomBlurRadius = prefs.getFloat(KEY_BOTTOM_BLUR_RADIUS, 24f).coerceIn(4f, 64f),
            topBlurBandHeight = topBlurBandHeight,
            bottomBlurBandHeight = bottomBlurBandHeight,
            animations = prefs.getBoolean(KEY_ANIMATIONS, true),
            bottomBarStyle = bottomBarStyle,
            transitionStyle = transition,
            transitionDurationMs = prefs.getInt(KEY_TRANSITION_DURATION, 500).coerceIn(150, 600),
            liveIntervalMs = live,
            rootMode = prefs.getBoolean(KEY_ROOT_MODE, false),
        )
        if (migrating) save(context, settings)
        return settings
    }

    fun save(context: Context, settings: AppSettings) {
        runCatching {
            context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_SETTINGS_VERSION, CURRENT_SETTINGS_VERSION)
                .putString(KEY_THEME, settings.themeMode.name)
                .putBoolean(KEY_MONET, settings.monet)
                .putBoolean(KEY_OS4, settings.os4Style)
                .putBoolean(KEY_OS4_TOP_GRADIENT, settings.os4TopGradient)
                .putBoolean(KEY_TOP_BLUR, settings.topBlur)
                .putBoolean(KEY_BOTTOM_BLUR, settings.bottomBlur)
                .putFloat(KEY_TOP_BLUR_RADIUS, settings.topBlurRadius)
                .putFloat(KEY_BOTTOM_BLUR_RADIUS, settings.bottomBlurRadius)
                .putFloat(KEY_TOP_BLUR_HEIGHT, settings.topBlurBandHeight)
                .putFloat(KEY_BOTTOM_BLUR_HEIGHT, settings.bottomBlurBandHeight)
                .remove(KEY_BLUR_BAND_HEIGHT)
                .putBoolean(KEY_ANIMATIONS, settings.animations)
                .putString(KEY_BOTTOM_BAR_STYLE, settings.bottomBarStyle.name)
                .putString(KEY_TRANSITION_STYLE, settings.transitionStyle.name)
                .putInt(KEY_TRANSITION_DURATION, settings.transitionDurationMs)
                .putLong(KEY_LIVE_INTERVAL, settings.liveIntervalMs)
                .putBoolean(KEY_ROOT_MODE, settings.rootMode)
                .apply()
        }
    }
}

/** HyperOS-like blue palette based on Miuix defaults. */
private val MiInfoLightColors = lightColorScheme(
    primary = Color(0xFF3482FF),
    primaryVariant = Color(0xFF3482FF),
    primaryContainer = Color(0xFF5D9BFF),
    tertiaryContainer = Color(0xFFEAF2FF),
    onTertiaryContainer = Color(0xFF2F6FE4),
)

private val MiInfoDarkColors = darkColorScheme(
    primary = Color(0xFF3482FF),
    primaryVariant = Color(0xFF1F6FEB),
    primaryContainer = Color(0xFF2F7BE5),
    tertiaryContainer = Color(0xFF2B3B54),
    onTertiaryContainer = Color(0xFF6EA8FF),
)

@Composable
fun MiInfoTheme(
    mode: ThemeMode,
    monet: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val controller = remember(mode, dark, monet) {
        ThemeController(
            colorSchemeMode = when {
                monet -> when (mode) {
                    ThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
                    ThemeMode.LIGHT -> ColorSchemeMode.MonetLight
                    ThemeMode.DARK -> ColorSchemeMode.MonetDark
                }
                else -> when (mode) {
                    ThemeMode.SYSTEM -> ColorSchemeMode.System
                    ThemeMode.LIGHT -> ColorSchemeMode.Light
                    ThemeMode.DARK -> ColorSchemeMode.Dark
                }
            },
            lightColors = MiInfoLightColors,
            darkColors = MiInfoDarkColors,
            isDark = dark,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !dark
            insetsController.isAppearanceLightNavigationBars = !dark
        }
    }

    MiuixTheme(controller = controller, content = content)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
