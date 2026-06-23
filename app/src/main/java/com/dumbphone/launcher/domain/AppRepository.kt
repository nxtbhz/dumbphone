package com.dumbphone.launcher.domain

import kotlinx.coroutines.flow.Flow

interface AppRepository {
    fun getInstalledApps(): Flow<List<AppInfo>>
    suspend fun launchApp(packageName: String): Boolean
}
