package com.dumbphone.launcher.feature.home.ui

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dumbphone.launcher.core.designsystem.MinimalistTheme
import com.dumbphone.launcher.feature.appdrawer.ui.AppDrawerScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class HomeActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshScreenTime(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkDefaultLauncher()

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            var isDrawerOpen by remember { mutableStateOf(false) }

            BackHandler(enabled = isDrawerOpen) {
                isDrawerOpen = false
            }

            MinimalistTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
                            val color = MaterialTheme.colorScheme.onBackground
                            val unlocks by viewModel.unlocksToday.collectAsState()
                            val goalsText by viewModel.goals.collectAsState()
                            val screenTimeMinutes by viewModel.screenTimeMinutes.collectAsState()
                            var showGoalsDialog by remember { mutableStateOf(false) }
                            val context = androidx.compose.ui.platform.LocalContext.current

                            androidx.compose.runtime.LaunchedEffect(Unit) {
                                viewModel.refreshScreenTime(context)
                            }

                            if (showGoalsDialog) {
                                var tempGoals by remember { mutableStateOf(goalsText) }
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showGoalsDialog = false },
                                    title = { androidx.compose.material3.Text("Your Goals") },
                                    text = {
                                        androidx.compose.material3.OutlinedTextField(
                                            value = tempGoals,
                                            onValueChange = { tempGoals = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            minLines = 3
                                        )
                                    },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            viewModel.saveGoals(tempGoals)
                                            showGoalsDialog = false
                                        }) {
                                            androidx.compose.material3.Text("Save")
                                        }
                                    }
                                )
                            }

                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .systemBarsPadding()
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures { _, dragAmount ->
                                            if (dragAmount < -20) { // Deslizou para a esquerda
                                                isDrawerOpen = true
                                            }
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                            ) {
                                AndroidView(
                                    modifier = Modifier.clickable { viewModel.cycleTheme() }.padding(16.dp),
                                    factory = { ctx ->
                                        TextClock(ctx).apply {
                                            format12Hour = "hh:mm"
                                            format24Hour = "HH:mm"
                                            textSize = 80f
                                            setTextColor(color.toArgb())
                                        }
                                    },
                                    update = { view ->
                                        view.setTextColor(color.toArgb())
                                    }
                                )

                                androidx.compose.material3.Text(
                                    text = if (goalsText.isBlank()) "Set Goals..." else goalsText,
                                    color = color.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier
                                        .clickable { showGoalsDialog = true }
                                        .padding(bottom = 32.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )

                                val timeText = if (screenTimeMinutes != null) {
                                    val h = screenTimeMinutes!! / 60
                                    val m = screenTimeMinutes!! % 60
                                    if (h > 0) "${h}h ${m}m" else "${m}m"
                                } else ""

                                val metricText = if (timeText.isNotEmpty()) {
                                    "$timeText screen time • $unlocks unlocks"
                                } else {
                                    "$unlocks unlocks"
                                }

                                androidx.compose.material3.Text(
                                    text = metricText,
                                    color = color.copy(alpha = 0.5f),
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                if (screenTimeMinutes == null) {
                                    androidx.compose.material3.TextButton(onClick = { viewModel.requestUsageStatsPermission(context) }) {
                                        androidx.compose.material3.Text("Enable screen time")
                                    }
                                }
                            }
                        }
                    }
                }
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
