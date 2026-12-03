package com.vocamoney

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.vocamoney.feature.onboarding.OnboardingPrefs
import com.vocamoney.feature.onboarding.OnboardingScreen
import kotlinx.coroutines.launch
import com.vocamoney.core.designsystem.VocaMoneyTheme
import com.vocamoney.core.navigation.VocaMoneyNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars with light icons: the app is dark-only (Figma style).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as VocaMoneyApp
        val database = app.database
        val onboarding = OnboardingPrefs(this)
        // Privacy retention: clear sentences older than 30 days each time the app starts (L6).
        lifecycleScope.launch { runCatching { app.ledgerRepository.clearExpiredTranscripts() } }
        setContent {
            VocaMoneyTheme {
                var showIntro by rememberSaveable { mutableStateOf(!onboarding.done) }
                if (showIntro) {
                    OnboardingScreen(onDone = {
                        onboarding.done = true
                        showIntro = false
                    })
                } else {
                    val categoriesFlow = remember { database.categoryDao().observeAll() }
                    val categories by categoriesFlow.collectAsState(initial = emptyList())
                    VocaMoneyNavHost(app = app, categoryCount = categories.size, onReplayIntro = { showIntro = true })
                }
            }
        }
    }

    /** Challenge days close at local midnight: refresh them each time the app comes to the front (S3). */
    override fun onStart() {
        super.onStart()
        val app = application as VocaMoneyApp
        lifecycleScope.launch { runCatching { app.challengeRepository.reevaluateAll() } }
    }
}
