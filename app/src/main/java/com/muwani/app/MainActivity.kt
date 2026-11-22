package com.muwani.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muwani.app.data.AppSettings
import com.muwani.app.ui.MuwaniNavHost
import com.muwani.app.ui.theme.MuwaniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as MuwaniApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            MuwaniTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                MuwaniNavHost()
            }
        }
    }
}
