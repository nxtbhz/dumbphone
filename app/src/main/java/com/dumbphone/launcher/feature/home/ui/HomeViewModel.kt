package com.dumbphone.launcher.feature.home.ui

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dumbphone.launcher.data.local.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val themeMode: StateFlow<Int> = settingsRepository.themeMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val unlocksToday: StateFlow<Int> = settingsRepository.unlocksToday.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val goals: StateFlow<String> = settingsRepository.goals.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ""
    )

    private val _screenTimeMinutes = MutableStateFlow<Long?>(null)
    val screenTimeMinutes: StateFlow<Long?> = _screenTimeMinutes

    fun cycleTheme() {
        viewModelScope.launch {
            val nextTheme = (themeMode.value + 1) % 3
            settingsRepository.setThemeMode(nextTheme)
        }
    }

    fun saveGoals(newGoals: String) {
        viewModelScope.launch {
            settingsRepository.updateGoals(newGoals)
        }
    }

    fun refreshScreenTime(context: Context) {
        if (!hasUsageStatsPermission(context)) {
            _screenTimeMinutes.value = null
            return
        }

        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val packageManager = context.packageManager

        // Get all launchable apps
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val launchableActivities = packageManager.queryIntentActivities(mainIntent, 0)

        // Create a set of package names for launchable apps, excluding our launcher
        val launchablePackages = launchableActivities.mapNotNull { it.activityInfo?.packageName }
            .filter { it != context.packageName }
            .toSet()

        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        
        val stats = usageStatsManager.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())
        var totalTime = 0L
        for (stat in stats.values) {
            // Only aggregate if it's a launchable app (filters out system ui, background services, etc)
            // and filter out very short interactions
            if (launchablePackages.contains(stat.packageName) && stat.totalTimeInForeground > 60000) {
                totalTime += stat.totalTimeInForeground
            }
        }
        _screenTimeMinutes.value = totalTime / 60000 // Convert ms to minutes
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun requestUsageStatsPermission(context: Context) {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
