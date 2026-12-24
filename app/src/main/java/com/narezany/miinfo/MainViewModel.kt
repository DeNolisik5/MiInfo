package com.narezany.miinfo

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.narezany.miinfo.data.LiveStats
import com.narezany.miinfo.data.MainUiState
import com.narezany.miinfo.data.SystemInfoRepository
import com.narezany.miinfo.data.SystemSnapshot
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

    init {
        refresh()
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(refreshing = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { repository.readSnapshot() }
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

    /** Starts or stops the two-second live refresh while the UI is visible. */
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
                val live: LiveStats? = withContext(Dispatchers.IO) {
                    runCatching { repository.readLive(snapshot) }.getOrNull()
                }
                if (live != null) {
                    _uiState.update { it.copy(live = live) }
                }
                delay(2000L)
            }
        }
    }
}
