package com.janus.mobile

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.janus.mobile.agent.Controller
import com.janus.mobile.ui.JanusScreen

class MainActivity : ComponentActivity() {
    private val controller: Controller by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFA9C7FF))
                         else lightColorScheme(primary = Color(0xFF2459A6))
            MaterialTheme(colorScheme = colors) { JanusScreen(controller) }
        }
    }
}
