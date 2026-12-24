package com.narezany.miinfo

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.narezany.miinfo.data.LiveStats
import com.narezany.miinfo.data.MainUiState
import com.narezany.miinfo.data.SystemInfoRepository
import com.narezany.miinfo.data.SystemSnapshot
import com.narezany.miinfo.ui.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SystemInfoRepository(application)
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var liveJob: Job? = null
    private var foreground = false
    private var liveIntervalMs: Long = 2000L
    private var rootEnabled: Boolean = false

    init {
        refresh()
    }

    /** Applies live-interval and root-mode changes from settings. */
    fun applySettings(settings: AppSettings) {
        val rootChanged = settings.rootMode != rootEnabled
        val intervalChanged = settings.liveIntervalMs != liveIntervalMs
        rootEnabled = settings.rootMode
        liveIntervalMs = settings.liveIntervalMs.coerceIn(250L, 60_000L)
        when {
            rootChanged -> refreshInternal(force = true)
            intervalChanged -> {
                liveJob?.cancel()
                liveJob = null
                startLiveIfNeeded()
            }
        }
    }

    fun refresh() = refreshInternal(force = false)

    private fun refreshInternal(force: Boolean) {
        if (force) {
            refreshJob?.cancel()
            refreshJob = null
        }
        if (refreshJob?.isActive == true) return
        val useRoot = rootEnabled
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(refreshing = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { repository.readSnapshot(useRoot = useRoot) }
            }
            result.onSuccess { snapshot ->
                _uiState.update { state ->
                    state.copy(
                        loading = false,
                        refreshing = false,
                        snapshot = snapshot,
                        error = null,
                    )
                }
                liveJob?.cancel()
                liveJob = null
                startLiveIfNeeded()
            }.onFailure { throwable ->
                if (throwable is CancellationException) return@launch
                val message = throwable.message?.takeIf { it.isNotBlank() }
                    ?: throwable.javaClass.simpleName
                _uiState.update { state ->
                    state.copy(
                        loading = false,
                        refreshing = false,
                        error = message,
                    )
                }
            }
        }
    }

    /** Starts or stops the live refresh while the UI is visible. */
    fun setForeground(active: Boolean) {
        foreground = active
        if (!active) {
            liveJob?.cancel()
            liveJob = null
        } else {
            startLiveIfNeeded()
        }
    }

    private fun startLiveIfNeeded() {
        if (!foreground) return
        if (liveJob?.isActive == true) return
        val snapshot: SystemSnapshot = _uiState.value.snapshot ?: return
        liveJob = viewModelScope.launch {
            while (isActive) {
                val tickStart = SystemClock.elapsedRealtime()
                val live: LiveStats? = withContext(Dispatchers.IO) {
                    runCatching { repository.readLive(snapshot, useRoot = rootEnabled) }.getOrNull()
                }
                if (live != null) {
                    _uiState.update { it.copy(live = live) }
                }
                val elapsed = SystemClock.elapsedRealtime() - tickStart
                delay((liveIntervalMs - elapsed).coerceAtLeast(16L))
            }
        }
    }
}
