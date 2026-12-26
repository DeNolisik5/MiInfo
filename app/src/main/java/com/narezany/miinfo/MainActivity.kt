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
import com.narezany.miinfo.ui.AppSettings
import com.narezany.miinfo.ui.MiInfoApp
import com.narezany.miinfo.ui.MiInfoTheme
import com.narezany.miinfo.ui.SettingsPrefs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var settings by remember { mutableStateOf(SettingsPrefs.load(applicationContext)) }
            MiInfoTheme(mode = settings.themeMode, monet = settings.monet) {
                MiInfoApp(
                    viewModel = viewModel(),
                    settings = settings,
                    onSettingsChange = { updated: AppSettings ->
                        settings = updated
                        SettingsPrefs.save(applicationContext, updated)
                    },
                )
            }
        }
    }
}
