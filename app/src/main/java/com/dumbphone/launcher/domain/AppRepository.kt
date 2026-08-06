package com.dumbphone.launcher.domain

import kotlinx.coroutines.flow.StateFlow

sealed interface AppCatalogState {
    data object Loading : AppCatalogState
    data class Content(val apps: List<AppInfo>) : AppCatalogState
    data class Error(val cause: Throwable) : AppCatalogState
}

sealed interface AppLaunchResult {
    data object Success : AppLaunchResult
    data object NotAvailable : AppLaunchResult
    data class Failed(val cause: Throwable) : AppLaunchResult
}

interface AppRepository {
    val installedApps: StateFlow<AppCatalogState>
    fun refreshApps()
    suspend fun launchApp(app: AppInfo): AppLaunchResult
}
