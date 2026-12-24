package com.narezany.miinfo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.narezany.miinfo.ui.MiInfoApp
import com.narezany.miinfo.ui.MiInfoTheme
import com.narezany.miinfo.ui.ThemeMode
import com.narezany.miinfo.ui.ThemePrefs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(ThemePrefs.load(applicationContext)) }
            MiInfoTheme(mode = themeMode) {
                MiInfoApp(
                    viewModel = viewModel(),
                    themeMode = themeMode,
                    onThemeModeChange = { mode: ThemeMode ->
                        themeMode = mode
                        ThemePrefs.save(applicationContext, mode)
                    },
                )
            }
        }
    }
}
