package com.narezany.miinfo.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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

/** Stores the only user preference of MiInfo in the app's private storage. */
object ThemePrefs {
    private const val FILE_NAME = "miinfo_settings"
    private const val KEY_THEME = "theme_mode"

    fun load(context: Context): ThemeMode {
        val raw = runCatching {
            context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME, ThemeMode.SYSTEM.name)
        }.getOrNull()
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun save(context: Context, mode: ThemeMode) {
        runCatching {
            context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, mode.name)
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
fun MiInfoTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val controller = remember(mode, dark) {
        ThemeController(
            colorSchemeMode = when (mode) {
                ThemeMode.SYSTEM -> ColorSchemeMode.System
                ThemeMode.LIGHT -> ColorSchemeMode.Light
                ThemeMode.DARK -> ColorSchemeMode.Dark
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
