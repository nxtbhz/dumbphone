package com.dumbphone.launcher.feature.appdrawer.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dumbphone.launcher.data.local.SettingsRepository
import com.dumbphone.launcher.domain.AppInfo
import com.dumbphone.launcher.domain.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AppDrawerEvent {
    data class NavigateToMindfulDelay(val packageName: String) : AppDrawerEvent()
}

@HiltViewModel
class AppDrawerViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _events = MutableSharedFlow<AppDrawerEvent>()
    val events: SharedFlow<AppDrawerEvent> = _events

    val blockedApps: StateFlow<Set<String>> = settingsRepository.blockedApps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    val apps: StateFlow<List<AppInfo>> = combine(
        appRepository.getInstalledApps(),
        _searchQuery
    ) { apps, query ->
        if (query.isBlank()) {
            apps
        } else {
            apps.filter { it.label.contains(query, ignoreCase = true) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun toggleBlock(packageName: String) {
        viewModelScope.launch {
            settingsRepository.toggleAppBlocked(packageName)
        }
    }

    fun launchApp(packageName: String) {
        viewModelScope.launch {
            if (blockedApps.value.contains(packageName)) {
                _events.emit(AppDrawerEvent.NavigateToMindfulDelay(packageName))
            } else {
                appRepository.launchApp(packageName)
            }
        }
    }
}
