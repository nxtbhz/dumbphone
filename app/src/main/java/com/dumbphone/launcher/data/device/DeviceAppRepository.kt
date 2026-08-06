package com.dumbphone.launcher.data.device

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserHandle
import android.util.Log
import com.dumbphone.launcher.data.local.SettingsRepository
import com.dumbphone.launcher.domain.AppCatalogState
import com.dumbphone.launcher.domain.AppInfo
import com.dumbphone.launcher.domain.AppLaunchResult
import com.dumbphone.launcher.domain.AppRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.Collator
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Singleton
class DeviceAppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) : AppRepository {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)
    private val _installedApps = MutableStateFlow<AppCatalogState>(AppCatalogState.Loading)

    override val installedApps: StateFlow<AppCatalogState> = _installedApps.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refreshApps()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refreshApps()
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
            .onFailure { Log.e(TAG, "Unable to observe package changes", it) }

        repositoryScope.launch { loadApps(showLoading = true) }
        repositoryScope.launch {
            for (request in refreshRequests) {
                delay(PACKAGE_CHANGE_DEBOUNCE_MILLIS)
                while (refreshRequests.tryReceive().isSuccess) Unit
                loadApps(showLoading = false)
            }
        }
    }

    override fun refreshApps() {
        refreshRequests.trySend(Unit)
    }

    override suspend fun launchApp(app: AppInfo): AppLaunchResult = withContext(Dispatchers.Main.immediate) {
        try {
            launcherApps.startMainActivity(app.componentName, app.user, null, null)
            AppLaunchResult.Success
        } catch (cause: SecurityException) {
            Log.w(TAG, "App launch was rejected for ${app.packageName}", cause)
            AppLaunchResult.Failed(cause)
        } catch (cause: IllegalStateException) {
            Log.w(TAG, "App is no longer available: ${app.packageName}", cause)
            AppLaunchResult.NotAvailable
        } catch (cause: RuntimeException) {
            Log.e(TAG, "Unable to launch ${app.packageName}", cause)
            AppLaunchResult.Failed(cause)
        }
    }

    private suspend fun loadApps(showLoading: Boolean) {
        if (showLoading || _installedApps.value !is AppCatalogState.Content) {
            _installedApps.value = AppCatalogState.Loading
        }

        runCatching { fetchApps() }
            .onSuccess { apps ->
                _installedApps.value = AppCatalogState.Content(apps)
                settingsRepository.removePausedPackagesNotIn(apps.mapTo(mutableSetOf()) { it.packageName })
            }
            .onFailure { cause ->
                Log.e(TAG, "Unable to load launcher activities", cause)
                if (_installedApps.value !is AppCatalogState.Content) {
                    _installedApps.value = AppCatalogState.Error(cause)
                }
            }
    }

    private fun fetchApps(): List<AppInfo> {
        val apps = launcherApps.profiles.flatMap { user ->
            launcherApps.getActivityList(null, user).mapNotNull { activity ->
                val component = activity.componentName
                if (component.packageName == context.packageName) {
                    null
                } else {
                    AppInfo(
                        packageName = component.packageName,
                        label = activity.label.toString(),
                        componentName = component,
                        user = user
                    )
                }
            }
        }

        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }
        return apps.sortedWith { left, right ->
            val labelComparison = collator.compare(left.label, right.label)
            if (labelComparison != 0) labelComparison else left.stableId.compareTo(right.stableId)
        }
    }

    private companion object {
        const val TAG = "DeviceAppRepository"
        const val PACKAGE_CHANGE_DEBOUNCE_MILLIS = 300L
    }
}
