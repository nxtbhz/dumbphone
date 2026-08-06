package com.dumbphone.launcher.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn

private const val SETTINGS_DATASTORE_NAME = "settings"
private const val MAX_GOALS = 3
private const val MAX_GOAL_LENGTH = 120

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = SETTINGS_DATASTORE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class LauncherSettings(
    val pausedPackages: Set<String> = emptySet(),
    val themeMode: Int = 0,
    val observedUnlocksToday: Int = 0,
    val goals: List<String> = emptyList()
)

sealed interface SettingsState {
    data object Loading : SettingsState
    data class Ready(val value: LauncherSettings) : SettingsState
    data class Error(val cause: Throwable) : SettingsState
}

object GoalPolicy {
    fun sanitize(goals: List<String>): List<String> = goals
        .map { it.trim().take(MAX_GOAL_LENGTH) }
        .filter { it.isNotEmpty() }
        .take(MAX_GOALS)
}

object UnlockCounter {
    fun next(storedDay: Long?, storedCount: Int, today: Long): Int {
        if (storedDay != today) return 1
        val safeCount = storedCount.coerceAtLeast(0)
        return if (safeCount == Int.MAX_VALUE) Int.MAX_VALUE else safeCount + 1
    }

    fun countForDay(storedDay: Long?, storedCount: Int, today: Long): Int =
        if (storedDay == today) storedCount.coerceAtLeast(0) else 0
}

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val readGeneration = MutableStateFlow(0)
    private val pausedAppsKey = stringSetPreferencesKey("blocked_apps")
    private val themeModeKey = intPreferencesKey("theme_mode")
    private val unlocksTodayKey = intPreferencesKey("unlocks_today")
    private val unlockDayKey = longPreferencesKey("unlock_day")
    private val legacyLastUnlockDateKey = longPreferencesKey("last_unlock_date")
    private val legacyGoalsKey = stringPreferencesKey("goals")
    private val goalKeys = List(MAX_GOALS) { index -> stringPreferencesKey("goal_${index + 1}") }

    @OptIn(ExperimentalCoroutinesApi::class)
    val settings: StateFlow<SettingsState> = readGeneration
        .flatMapLatest {
            context.dataStore.data
                .map<Preferences, SettingsState> { preferences ->
                    SettingsState.Ready(preferences.toLauncherSettings())
                }
                .retryWhen { cause, attempt ->
                    if (cause is IOException && attempt < MAX_AUTOMATIC_READ_RETRIES) {
                        Log.w(TAG, "Unable to read settings; retrying", cause)
                        emit(SettingsState.Error(cause))
                        delay((attempt + 1) * READ_RETRY_BASE_DELAY_MILLIS)
                        true
                    } else {
                        false
                    }
                }
                .catch { cause ->
                    Log.e(TAG, "Settings stream failed", cause)
                    emit(SettingsState.Error(cause))
                }
                .onStart { emit(SettingsState.Loading) }
            }
        .distinctUntilChanged()
        .stateIn(
            scope = repositoryScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsState.Loading
        )

    fun retryRead() {
        readGeneration.value += 1
    }

    suspend fun togglePackagePaused(packageName: String): Result<Unit> = editSettings {
        val current = it[pausedAppsKey].orEmpty()
        it[pausedAppsKey] = if (packageName in current) current - packageName else current + packageName
    }

    suspend fun removePausedPackagesNotIn(installedPackages: Set<String>): Result<Unit> = editSettings {
        val current = it[pausedAppsKey].orEmpty()
        val reconciled = current.intersect(installedPackages)
        if (reconciled != current) it[pausedAppsKey] = reconciled
    }

    suspend fun setThemeMode(mode: Int): Result<Unit> = editSettings {
        it[themeModeKey] = mode.coerceIn(0, 2)
    }

    suspend fun incrementObservedUnlocks(): Result<Unit> = editSettings { preferences ->
        val today = currentEpochDay()
        val count = UnlockCounter.next(
            storedDay = preferences.currentStoredEpochDay(),
            storedCount = preferences[unlocksTodayKey] ?: 0,
            today = today
        )
        preferences[unlocksTodayKey] = count
        preferences[unlockDayKey] = today
        preferences.remove(legacyLastUnlockDateKey)
    }

    suspend fun normalizeObservedUnlockDay(): Result<Unit> = editSettings { preferences ->
        val today = currentEpochDay()
        if (preferences.currentStoredEpochDay() != today) {
            preferences[unlocksTodayKey] = 0
            preferences[unlockDayKey] = today
            preferences.remove(legacyLastUnlockDateKey)
        }
    }

    suspend fun updateGoals(newGoals: List<String>): Result<Unit> = editSettings { preferences ->
        val goals = GoalPolicy.sanitize(newGoals)
        goalKeys.forEachIndexed { index, key ->
            val goal = goals.getOrNull(index)
            if (goal == null) preferences.remove(key) else preferences[key] = goal
        }
        preferences.remove(legacyGoalsKey)
    }

    private suspend fun editSettings(block: suspend (MutablePreferences) -> Unit): Result<Unit> =
        runCatching {
            context.dataStore.edit(block)
            Unit
        }.onFailure { cause -> Log.e(TAG, "Unable to update settings", cause) }

    private fun Preferences.toLauncherSettings(): LauncherSettings {
        val today = currentEpochDay()
        val structuredGoals = goalKeys.mapNotNull { key -> this[key]?.takeIf(String::isNotBlank) }
        val migratedGoals = if (structuredGoals.isEmpty()) {
            GoalPolicy.sanitize(this[legacyGoalsKey].orEmpty().lineSequence().toList())
        } else {
            structuredGoals
        }

        return LauncherSettings(
            pausedPackages = this[pausedAppsKey].orEmpty(),
            themeMode = (this[themeModeKey] ?: 0).coerceIn(0, 2),
            observedUnlocksToday = UnlockCounter.countForDay(
                storedDay = currentStoredEpochDay(),
                storedCount = this[unlocksTodayKey] ?: 0,
                today = today
            ),
            goals = migratedGoals
        )
    }

    private fun Preferences.currentStoredEpochDay(): Long? {
        this[unlockDayKey]?.let { return it }
        val legacyTimestamp = this[legacyLastUnlockDateKey] ?: return null
        return java.time.Instant.ofEpochMilli(legacyTimestamp)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toEpochDay()
    }

    private fun currentEpochDay(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()

    private companion object {
        const val TAG = "SettingsRepository"
        const val MAX_AUTOMATIC_READ_RETRIES = 3L
        const val READ_RETRY_BASE_DELAY_MILLIS = 500L
    }
}
