package com.dumbphone.launcher.feature.appdrawer.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dumbphone.launcher.R
import com.dumbphone.launcher.domain.AppInfo
import com.dumbphone.launcher.feature.mindfuldelay.ui.MindfulDelayActivity

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDrawerScreen(
    viewModel: AppDrawerViewModel = hiltViewModel(),
    onClose: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val launchFailed = stringResource(R.string.app_launch_failed)
    val appUnavailable = stringResource(R.string.app_not_available)
    val saveFailed = stringResource(R.string.setting_update_failed)

    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is AppDrawerEvent.NavigateToMindfulDelay -> {
                        context.startActivity(MindfulDelayActivity.createIntent(context, event.app))
                    }
                    is AppDrawerEvent.ShowMessage -> {
                        val message = when (event.message) {
                            AppDrawerMessage.LaunchFailed -> launchFailed.format(event.appName.orEmpty())
                            AppDrawerMessage.AppUnavailable -> appUnavailable.format(event.appName.orEmpty())
                            AppDrawerMessage.SaveFailed -> saveFailed
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        if (dragAmount > 20) onClose()
                    }
                }
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_apps)) },
                singleLine = true,
                trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                    {
                        TextButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Text(stringResource(R.string.clear_search))
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() })
            )

            Box(
                modifier = Modifier.fillMaxSize().padding(top = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    uiState.isLoading -> CircularProgressIndicator()
                    uiState.error != null -> ErrorState(
                        message = stringResource(
                            if (uiState.error == AppDrawerError.Catalog) {
                                R.string.app_catalog_error
                            } else {
                                R.string.settings_error
                            }
                        ),
                        onRetry = viewModel::retry
                    )
                    uiState.apps.isEmpty() -> Text(
                        text = stringResource(
                            if (uiState.searchQuery.isBlank()) R.string.no_apps_installed else R.string.no_search_results
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(uiState.apps, key = AppInfo::stableId) { app ->
                            AppListItem(
                                app = app,
                                isPaused = app.packageName in uiState.pausedPackages,
                                enabled = !uiState.isLaunching,
                                onClick = { viewModel.launchApp(app) },
                                onLongClick = { viewModel.togglePause(app.packageName) }
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = message, color = MaterialTheme.colorScheme.onBackground)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) {
            Text(stringResource(R.string.retry))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppListItem(
    app: AppInfo,
    isPaused: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isPaused) stringResource(R.string.paused_app_label, app.label) else app.label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onLongClick, enabled = enabled) {
            Text(stringResource(if (isPaused) R.string.remove_pause else R.string.pause_app))
        }
    }
}
