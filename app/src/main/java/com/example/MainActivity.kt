package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ai.configureAppCheck
import com.example.di.SynthGridContainer
import com.example.ui.navigation.SynthGridNavHost
import com.example.ui.theme.SynthGridTheme

class MainActivity : ComponentActivity() {

    private lateinit var container: SynthGridContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        // STEP 2: Enable full edge-to-edge dark studio chrome.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        container = SynthGridContainer(applicationContext)

        setContent {
            SynthGridTheme {
                SynthGridNavHost(container = container)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::container.isInitialized) {
            container.release()
        }
    }
}
