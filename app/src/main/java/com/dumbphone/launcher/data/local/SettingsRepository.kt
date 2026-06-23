package com.dumbphone.launcher.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val BLOCKED_APPS_KEY = stringSetPreferencesKey("blocked_apps")
    private val THEME_MODE_KEY = intPreferencesKey("theme_mode")
    private val UNLOCKS_TODAY_KEY = intPreferencesKey("unlocks_today")
    private val LAST_UNLOCK_DATE_KEY = longPreferencesKey("last_unlock_date")
    private val GOALS_KEY = stringPreferencesKey("goals")

    val blockedApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[BLOCKED_APPS_KEY] ?: emptySet()
    }

    val themeMode: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[THEME_MODE_KEY] ?: 0 // 0 = System, 1 = Dark, 2 = Light
    }
    
    val unlocksToday: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[UNLOCKS_TODAY_KEY] ?: 0
    }

    val goals: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[GOALS_KEY] ?: ""
    }

    suspend fun toggleAppBlocked(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[BLOCKED_APPS_KEY] ?: emptySet()
            if (current.contains(packageName)) {
                prefs[BLOCKED_APPS_KEY] = current - packageName
            } else {
                prefs[BLOCKED_APPS_KEY] = current + packageName
            }
        }
    }

    suspend fun setThemeMode(mode: Int) {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = mode
        }
    }

    suspend fun incrementUnlocks() {
        context.dataStore.edit { prefs ->
            val now = Calendar.getInstance()
            val lastUnlockTime = prefs[LAST_UNLOCK_DATE_KEY] ?: 0L
            val lastUnlock = Calendar.getInstance().apply { timeInMillis = lastUnlockTime }

            val isSameDay = now.get(Calendar.YEAR) == lastUnlock.get(Calendar.YEAR) &&
                    now.get(Calendar.DAY_OF_YEAR) == lastUnlock.get(Calendar.DAY_OF_YEAR)

            if (isSameDay) {
                val current = prefs[UNLOCKS_TODAY_KEY] ?: 0
                prefs[UNLOCKS_TODAY_KEY] = current + 1
            } else {
                prefs[UNLOCKS_TODAY_KEY] = 1
            }
            prefs[LAST_UNLOCK_DATE_KEY] = now.timeInMillis
        }
    }

    suspend fun updateGoals(newGoals: String) {
        context.dataStore.edit { prefs ->
            prefs[GOALS_KEY] = newGoals
        }
    }
}
