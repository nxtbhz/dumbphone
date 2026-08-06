package com.dumbphone.launcher.feature.mindfuldelay.ui

import android.content.ComponentName
import android.os.SystemClock
import android.os.UserHandle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dumbphone.launcher.data.local.SettingsRepository
import com.dumbphone.launcher.data.local.SettingsState
import com.dumbphone.launcher.domain.AppInfo
import com.dumbphone.launcher.domain.AppLaunchResult
import com.dumbphone.launcher.domain.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MindfulDelayUiState(
    val appName: String,
    val themeMode: Int = 0,
    val remainingSeconds: Int = DELAY_SECONDS,
    val isPromptVisible: Boolean = false,
    val isLaunching: Boolean = false,
    val launchFailed: Boolean = false
)

sealed interface MindfulDelayEvent {
    data object AppLaunched : MindfulDelayEvent
}

@HiltViewModel
class MindfulDelayViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val appRepository: AppRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {
    private val appName = checkNotNull(savedStateHandle.get<String>(MindfulDelayActivity.EXTRA_APP_NAME))
    private val app = AppInfo(
        packageName = checkNotNull(savedStateHandle.get<String>(MindfulDelayActivity.EXTRA_PACKAGE)),
        label = appName,
        componentName = checkNotNull(
            ComponentName.unflattenFromString(
                checkNotNull(savedStateHandle.get<String>(MindfulDelayActivity.EXTRA_COMPONENT))
            )
        ),
        user = checkNotNull(savedStateHandle.get<UserHandle>(MindfulDelayActivity.EXTRA_USER))
    )
    private val deadline = savedStateHandle.get<Long>(DEADLINE_KEY)
        ?: (SystemClock.elapsedRealtime() + DELAY_MILLIS).also { savedStateHandle[DEADLINE_KEY] = it }
    private val remainingSeconds = MutableStateFlow(secondsUntil(deadline))
    private val isLaunching = MutableStateFlow(false)
    private val launchFailed = MutableStateFlow(false)
    private val themeMode = settingsRepository.settings
        .map { state -> (state as? SettingsState.Ready)?.value?.themeMode ?: 0 }
    private val _events = Channel<MindfulDelayEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<MindfulDelayUiState> = combine(
        themeMode,
        remainingSeconds,
        isLaunching,
        launchFailed
    ) { theme, seconds, launching, failed ->
        MindfulDelayUiState(
            appName = appName,
            themeMode = theme,
            remainingSeconds = seconds,
            isPromptVisible = seconds == 0,
            isLaunching = launching,
            launchFailed = failed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MindfulDelayUiState(appName = appName, remainingSeconds = secondsUntil(deadline))
    )

    init {
        viewModelScope.launch {
            while (remainingSeconds.value > 0) {
                delay(COUNTDOWN_TICK_MILLIS)
                remainingSeconds.value = secondsUntil(deadline)
            }
        }
    }

    fun continueToApp() {
        if (remainingSeconds.value > 0 || isLaunching.value) return
        viewModelScope.launch {
            isLaunching.value = true
            launchFailed.value = false
            when (appRepository.launchApp(app)) {
                AppLaunchResult.Success -> _events.send(MindfulDelayEvent.AppLaunched)
                AppLaunchResult.NotAvailable,
                is AppLaunchResult.Failed -> launchFailed.value = true
            }
            isLaunching.value = false
        }
    }

    private fun secondsUntil(deadlineMillis: Long): Int {
        val remaining = (deadlineMillis - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        return ((remaining + 999L) / 1_000L).toInt()
    }

    private companion object {
        const val DEADLINE_KEY = "mindful_delay_deadline"
        const val DELAY_MILLIS = 5_000L
        const val COUNTDOWN_TICK_MILLIS = 1_000L
    }
}

private const val DELAY_SECONDS = 5
