package com.dumbphone.launcher.feature.home.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.TextClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dumbphone.launcher.R
import com.dumbphone.launcher.core.designsystem.MinimalistTheme
import com.dumbphone.launcher.core.designsystem.isMinimalistDarkTheme
import com.dumbphone.launcher.feature.appdrawer.ui.AppDrawerScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class HomeActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshUsageMetrics()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkDefaultLauncher()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var isDrawerOpen by rememberSaveable { mutableStateOf(false) }
            var showGoalsDialog by rememberSaveable { mutableStateOf(false) }
            var showUsagePermissionDialog by rememberSaveable { mutableStateOf(false) }
            val snackbarHostState = remember { SnackbarHostState() }
            val useDarkTheme = isMinimalistDarkTheme(uiState.themeMode)
            val writeFailureMessage = stringResource(R.string.setting_update_failed)

            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }

            LaunchedEffect(viewModel) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    viewModel.events.collect {
                        snackbarHostState.showSnackbar(writeFailureMessage)
                    }
                }
            }

            BackHandler(enabled = isDrawerOpen) {
                isDrawerOpen = false
            }

            MinimalistTheme(themeMode = uiState.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = isDrawerOpen,
                            transitionSpec = {
                                slideInHorizontally(
                                    animationSpec = tween(300),
                                    initialOffsetX = { fullWidth -> if (targetState) fullWidth else -fullWidth }
                                ) togetherWith slideOutHorizontally(
                                    animationSpec = tween(300),
                                    targetOffsetX = { fullWidth -> if (targetState) -fullWidth else fullWidth }
                                )
                            },
                            label = "drawer_transition"
                        ) { drawerOpen ->
                            if (drawerOpen) {
                                Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                                    AppDrawerScreen(onClose = { isDrawerOpen = false })
                                }
                            } else {
                                HomeContent(
                                    uiState = uiState,
                                    onCycleTheme = viewModel::cycleTheme,
                                    onEditGoals = { showGoalsDialog = true },
                                    onRequestUsagePermission = { showUsagePermissionDialog = true },
                                    onRetryUsage = { viewModel.refreshUsageMetrics(force = true) },
                                    onRetrySettings = viewModel::retrySettings,
                                    onOpenDrawer = { isDrawerOpen = true }
                                )
                            }
                        }
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }

            if (showGoalsDialog) {
                GoalsDialog(
                    currentGoals = uiState.goals,
                    onDismiss = { showGoalsDialog = false },
                    onSave = { goals ->
                        viewModel.saveGoals(goals)
                        showGoalsDialog = false
                    }
                )
            }

            if (showUsagePermissionDialog) {
                UsagePermissionDialog(
                    onDismiss = { showUsagePermissionDialog = false },
                    onConfirm = {
                        showUsagePermissionDialog = false
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                )
            }
        }
    }

    private fun checkDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
            if (roleManager.isRoleAvailable(RoleManager.ROLE_HOME) && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                startActivityForResult(intent, 101)
            }
        }
    }
}

@Composable
private fun HomeContent(
    uiState: HomeUiState,
    onCycleTheme: () -> Unit,
    onEditGoals: () -> Unit,
    onRequestUsagePermission: () -> Unit,
    onRetryUsage: () -> Unit,
    onRetrySettings: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val color = MaterialTheme.colorScheme.onBackground

    Box(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    if (dragAmount < -20) onOpenDrawer()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AndroidView(
                modifier = Modifier.clickable(onClick = onCycleTheme).padding(16.dp),
                factory = { context ->
                    TextClock(context).apply {
                        textSize = 80f
                        setTextColor(color.toArgb())
                    }
                },
                update = { view -> view.setTextColor(color.toArgb()) }
            )

            val themeName = stringResource(
                when (uiState.themeMode) {
                    1 -> R.string.theme_dark
                    2 -> R.string.theme_light
                    else -> R.string.theme_system
                }
            )
            Text(
                text = stringResource(R.string.theme_hint, themeName),
                color = color.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.clickable(onClick = onCycleTheme).padding(bottom = 16.dp)
            )

            Text(
                text = if (uiState.goals.isEmpty()) {
                    stringResource(R.string.set_goals)
                } else {
                    uiState.goals.joinToString(separator = "\n") { "• $it" }
                },
                color = color.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clickable(onClick = onEditGoals).padding(bottom = 32.dp),
                textAlign = TextAlign.Center,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )

            UsageMetricsContent(
                usage = uiState.usage,
                observedUnlocks = uiState.observedUnlocks,
                onRequestPermission = onRequestUsagePermission,
                onRetry = onRetryUsage
            )

            if (!uiState.settingsAvailable) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.settings_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = onRetrySettings) {
                    Text(stringResource(R.string.retry))
                }
            }
        }
    }
}

@Composable
private fun UsageMetricsContent(
    usage: UsageUiState,
    observedUnlocks: Int,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit
) {
    val color = MaterialTheme.colorScheme.onBackground
    when (usage) {
        UsageUiState.Loading -> Text(
            text = stringResource(R.string.usage_loading),
            color = color.copy(alpha = 0.5f),
            style = MaterialTheme.typography.bodyMedium
        )
        is UsageUiState.Available -> {
            val duration = if (usage.screenMinutes >= 60) {
                stringResource(
                    R.string.duration_hours_minutes,
                    usage.screenMinutes / 60,
                    usage.screenMinutes % 60
                )
            } else {
                stringResource(R.string.duration_minutes, usage.screenMinutes)
            }
            val unlocks = androidx.compose.ui.platform.LocalContext.current.resources.getQuantityString(
                R.plurals.unlocks,
                usage.unlocks,
                usage.unlocks
            )
            Text(
                text = stringResource(
                    R.string.metrics_summary,
                    duration,
                    stringResource(R.string.screen_active_time),
                    unlocks
                ),
                color = color.copy(alpha = 0.5f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
        UsageUiState.PermissionRequired -> {
            ObservedUnlocks(observedUnlocks)
            TextButton(onClick = onRequestPermission) {
                Text(stringResource(R.string.enable_screen_metrics))
            }
        }
        UsageUiState.Unsupported -> {
            ObservedUnlocks(observedUnlocks)
            Text(
                text = stringResource(R.string.usage_unsupported),
                color = color.copy(alpha = 0.5f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
        UsageUiState.Error -> {
            ObservedUnlocks(observedUnlocks)
            Text(
                text = stringResource(R.string.usage_unavailable),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
        }
    }
}

@Composable
private fun ObservedUnlocks(count: Int) {
    val resources = LocalContext.current.resources
    Text(
        text = resources.getQuantityString(R.plurals.unlocks, count, count),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        text = stringResource(R.string.observed_unlocks_note),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun GoalsDialog(
    currentGoals: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    var goalOne by rememberSaveable(currentGoals) { mutableStateOf(currentGoals.getOrNull(0).orEmpty()) }
    var goalTwo by rememberSaveable(currentGoals) { mutableStateOf(currentGoals.getOrNull(1).orEmpty()) }
    var goalThree by rememberSaveable(currentGoals) { mutableStateOf(currentGoals.getOrNull(2).orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goals_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                listOf(goalOne, goalTwo, goalThree).forEachIndexed { index, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { newValue ->
                            val limited = newValue.take(120)
                            when (index) {
                                0 -> goalOne = limited
                                1 -> goalTwo = limited
                                else -> goalThree = limited
                            }
                        },
                        label = { Text(stringResource(R.string.goal_number, index + 1)) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        maxLines = 2
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(listOf(goalOne, goalTwo, goalThree)) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun UsagePermissionDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.usage_permission_title)) },
        text = { Text(stringResource(R.string.usage_permission_explanation)) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.open_settings)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
