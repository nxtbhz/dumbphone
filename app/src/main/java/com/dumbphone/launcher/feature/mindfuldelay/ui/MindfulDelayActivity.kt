package com.dumbphone.launcher.feature.mindfuldelay.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dumbphone.launcher.core.designsystem.MinimalistTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MindfulDelayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val targetPackage = intent.getStringExtra("TARGET_PACKAGE") ?: return finish()

        var appName = targetPackage
        try {
            val pm = packageManager
            val info = pm.getApplicationInfo(targetPackage, 0)
            appName = pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {}

        setContent {
            MinimalistTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var showPrompt by remember { mutableStateOf(false) }
                    val scale = remember { Animatable(1f) }

                    LaunchedEffect(Unit) {
                        scale.animateTo(
                            targetValue = 1.5f,
                            animationSpec = tween(durationMillis = 5000, easing = FastOutSlowInEasing)
                        )
                        showPrompt = true
                    }

                    if (!showPrompt) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Breathe...",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = scale.value
                                    scaleY = scale.value
                                }
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Do you really need to open $appName right now?",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(48.dp))
                            
                            Button(
                                onClick = { finish() },
                                modifier = Modifier.fillMaxWidth().height(60.dp)
                            ) {
                                Text("No, get me out of here")
                            }
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            TextButton(
                                onClick = {
                                    val launchIntent = packageManager.getLaunchIntentForPackage(targetPackage)
                                    if (launchIntent != null) {
                                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        startActivity(launchIntent)
                                    }
                                    finish()
                                }
                            ) {
                                Text("Yes, continue to $appName", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                            }
                        }
                }
            }
        }
    }
}
}

