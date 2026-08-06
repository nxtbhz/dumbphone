package com.dumbphone.launcher.feature.mindfuldelay.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dumbphone.launcher.R
import com.dumbphone.launcher.core.designsystem.MinimalistTheme
import com.dumbphone.launcher.core.designsystem.isMinimalistDarkTheme
import com.dumbphone.launcher.domain.AppInfo
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MindfulDelayActivity : ComponentActivity() {
    private val viewModel: MindfulDelayViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!hasValidTarget(intent)) {
            finish()
            return
        }
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val useDarkTheme = isMinimalistDarkTheme(uiState.themeMode)

            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }

            LaunchedEffect(viewModel) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    viewModel.events.collect { event ->
                        if (event == MindfulDelayEvent.AppLaunched) finish()
                    }
                }
            }

            MinimalistTheme(themeMode = uiState.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (!uiState.isPromptVisible) {
                        Column(
                            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.breathe),
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = resources.getQuantityString(
                                    R.plurals.seconds_remaining,
                                    uiState.remainingSeconds,
                                    uiState.remainingSeconds
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.mindful_question, uiState.appName),
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (uiState.launchFailed) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.app_launch_failed, uiState.appName),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.height(48.dp))
                            Button(
                                onClick = { finish() },
                                modifier = Modifier.fillMaxWidth().height(60.dp)
                            ) {
                                Text(stringResource(R.string.mindful_no))
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            TextButton(
                                enabled = !uiState.isLaunching,
                                onClick = viewModel::continueToApp
                            ) {
                                Text(
                                    text = stringResource(R.string.mindful_yes, uiState.appName),
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun hasValidTarget(intent: Intent): Boolean =
        intent.hasExtra(EXTRA_PACKAGE) &&
            intent.hasExtra(EXTRA_COMPONENT) &&
            intent.hasExtra(EXTRA_USER) &&
            intent.hasExtra(EXTRA_APP_NAME)

    companion object {
        const val EXTRA_PACKAGE = "TARGET_PACKAGE"
        const val EXTRA_COMPONENT = "TARGET_COMPONENT"
        const val EXTRA_USER = "TARGET_USER"
        const val EXTRA_APP_NAME = "TARGET_APP_NAME"

        fun createIntent(context: Context, app: AppInfo): Intent =
            Intent(context, MindfulDelayActivity::class.java).apply {
                putExtra(EXTRA_PACKAGE, app.packageName)
                putExtra(EXTRA_COMPONENT, app.componentName.flattenToString())
                putExtra(EXTRA_USER, app.user)
                putExtra(EXTRA_APP_NAME, app.label)
            }
    }
}
