package com.dumbphone.launcher.feature.home.ui

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dumbphone.launcher.data.device.UsageMetricsRepository
import com.dumbphone.launcher.data.device.UsageMetricsResult
import com.dumbphone.launcher.data.local.LauncherSettings
import com.dumbphone.launcher.data.local.SettingsRepository
import com.dumbphone.launcher.data.local.SettingsState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UsageUiState {
    data object Loading : UsageUiState
    data object PermissionRequired : UsageUiState
    data object Unsupported : UsageUiState
    data object Error : UsageUiState
    data class Available(val screenMinutes: Long, val unlocks: Int) : UsageUiState
}

data class HomeUiState(
    val themeMode: Int = 0,
    val goals: List<String> = emptyList(),
    val observedUnlocks: Int = 0,
    val settingsAvailable: Boolean = false,
    val usage: UsageUiState = UsageUiState.Loading
)

enum class HomeMessage {
    SettingsWriteFailed
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val usageMetricsRepository: UsageMetricsRepository
) : ViewModel() {
    private val usageState = MutableStateFlow<UsageUiState>(UsageUiState.Loading)
    private val _events = Channel<HomeMessage>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private var refreshJob: Job? = null
    private var lastSuccessfulRefresh = 0L
    private var lastSuccessfulEpochDay: Long? = null

    val uiState: StateFlow<HomeUiState> = combine(
        settingsRepository.settings,
        usageState
    ) { settingsState, usage ->
        val settings = (settingsState as? SettingsState.Ready)?.value ?: LauncherSettings()
        HomeUiState(
            themeMode = settings.themeMode,
            goals = settings.goals,
            observedUnlocks = settings.observedUnlocksToday,
            settingsAvailable = settingsState is SettingsState.Ready,
            usage = usage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun cycleTheme() {
        if (!uiState.value.settingsAvailable) return
        viewModelScope.launch {
            val nextTheme = (uiState.value.themeMode + 1) % 3
            if (settingsRepository.setThemeMode(nextTheme).isFailure) notifyWriteFailure()
        }
    }

    fun saveGoals(newGoals: List<String>) {
        if (!uiState.value.settingsAvailable) return
        viewModelScope.launch {
            if (settingsRepository.updateGoals(newGoals).isFailure) notifyWriteFailure()
        }
    }

    fun retrySettings() {
        settingsRepository.retryRead()
    }

    fun refreshUsageMetrics(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        if (!force && usageState.value is UsageUiState.Available &&
            now - lastSuccessfulRefresh < MIN_REFRESH_INTERVAL_MILLIS &&
            lastSuccessfulEpochDay == today
        ) {
            return
        }

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            settingsRepository.normalizeObservedUnlockDay()
            usageState.value = UsageUiState.Loading
            usageState.value = when (val result = usageMetricsRepository.loadToday()) {
                is UsageMetricsResult.Available -> {
                    lastSuccessfulRefresh = SystemClock.elapsedRealtime()
                    lastSuccessfulEpochDay = today
                    UsageUiState.Available(
                        screenMinutes = result.metrics.interactiveMillis / 60_000L,
                        unlocks = result.metrics.unlocks
                    )
                }
                UsageMetricsResult.PermissionRequired -> UsageUiState.PermissionRequired
                UsageMetricsResult.Unsupported -> UsageUiState.Unsupported
                is UsageMetricsResult.Error -> UsageUiState.Error
            }
        }
    }

    private suspend fun notifyWriteFailure() {
        _events.send(HomeMessage.SettingsWriteFailed)
    }

    private companion object {
        const val MIN_REFRESH_INTERVAL_MILLIS = 60_000L
    }
}
