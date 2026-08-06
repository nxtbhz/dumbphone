package com.dumbphone.launcher.feature.appdrawer.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dumbphone.launcher.data.local.SettingsRepository
import com.dumbphone.launcher.data.local.SettingsState
import com.dumbphone.launcher.domain.AppCatalogState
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
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppDrawerError {
    Catalog,
    Settings
}

enum class AppDrawerMessage {
    LaunchFailed,
    AppUnavailable,
    SaveFailed
}

data class AppDrawerUiState(
    val isLoading: Boolean = true,
    val apps: List<AppInfo> = emptyList(),
    val pausedPackages: Set<String> = emptySet(),
    val searchQuery: String = "",
    val error: AppDrawerError? = null,
    val isLaunching: Boolean = false
) {
    val isReady: Boolean get() = !isLoading && error == null
}

sealed interface AppDrawerEvent {
    data class NavigateToMindfulDelay(val app: AppInfo) : AppDrawerEvent
    data class ShowMessage(val message: AppDrawerMessage, val appName: String? = null) : AppDrawerEvent
}

@HiltViewModel
class AppDrawerViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val searchQuery = savedStateHandle.getStateFlow(SEARCH_QUERY_KEY, "")
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private val effectiveSearchQuery = searchQuery.debounce(120)
    private val filteredCatalog = combine(
        appRepository.installedApps,
        effectiveSearchQuery
    ) { catalog, effectiveQuery ->
        if (catalog is AppCatalogState.Content && effectiveQuery.isNotBlank()) {
            catalog.copy(
                apps = catalog.apps.filter { app ->
                    app.label.contains(effectiveQuery, ignoreCase = true)
                }
            )
        } else {
            catalog
        }
    }
    private val isLaunching = MutableStateFlow(false)
    private val _events = Channel<AppDrawerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<AppDrawerUiState> = combine(
        filteredCatalog,
        settingsRepository.settings,
        searchQuery,
        isLaunching
    ) { catalog, settings, query, launching ->
        when {
            catalog is AppCatalogState.Error -> AppDrawerUiState(
                searchQuery = query,
                error = AppDrawerError.Catalog,
                isLoading = false
            )
            settings is SettingsState.Error -> AppDrawerUiState(
                searchQuery = query,
                error = AppDrawerError.Settings,
                isLoading = false
            )
            catalog is AppCatalogState.Content && settings is SettingsState.Ready -> {
                AppDrawerUiState(
                    isLoading = false,
                    apps = catalog.apps,
                    pausedPackages = settings.value.pausedPackages,
                    searchQuery = query,
                    isLaunching = launching
                )
            }
            else -> AppDrawerUiState(searchQuery = query, isLaunching = launching)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppDrawerUiState()
    )

    fun onSearchQueryChanged(query: String) {
        savedStateHandle[SEARCH_QUERY_KEY] = query
    }

    fun retry() {
        when (uiState.value.error) {
            AppDrawerError.Catalog -> appRepository.refreshApps()
            AppDrawerError.Settings -> settingsRepository.retryRead()
            null -> Unit
        }
    }

    fun togglePause(packageName: String) {
        if (!uiState.value.isReady) return
        viewModelScope.launch {
            if (settingsRepository.togglePackagePaused(packageName).isFailure) {
                _events.send(AppDrawerEvent.ShowMessage(AppDrawerMessage.SaveFailed))
            }
        }
    }

    fun launchApp(app: AppInfo) {
        val state = uiState.value
        if (!state.isReady || isLaunching.value) return

        viewModelScope.launch {
            isLaunching.value = true
            try {
                if (app.packageName in uiState.value.pausedPackages) {
                    _events.send(AppDrawerEvent.NavigateToMindfulDelay(app))
                } else {
                    when (appRepository.launchApp(app)) {
                        AppLaunchResult.Success -> Unit
                        AppLaunchResult.NotAvailable -> _events.send(
                            AppDrawerEvent.ShowMessage(AppDrawerMessage.AppUnavailable, app.label)
                        )
                        is AppLaunchResult.Failed -> _events.send(
                            AppDrawerEvent.ShowMessage(AppDrawerMessage.LaunchFailed, app.label)
                        )
                    }
                }
                delay(LAUNCH_DEBOUNCE_MILLIS)
            } finally {
                isLaunching.value = false
            }
        }
    }

    private companion object {
        const val SEARCH_QUERY_KEY = "app_drawer_search_query"
        const val LAUNCH_DEBOUNCE_MILLIS = 500L
    }
}
