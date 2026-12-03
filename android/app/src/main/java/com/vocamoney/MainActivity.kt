package com.vocamoney

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
        setContent {
            VocaMoneyTheme {
                val categoriesFlow = remember { database.categoryDao().observeAll() }
                val categories by categoriesFlow.collectAsState(initial = emptyList())
                VocaMoneyNavHost(app = app, categoryCount = categories.size)
            }
        }
    }
}
