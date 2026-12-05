package com.janus.mobile

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import com.janus.mobile.agent.Controller
import com.janus.mobile.ui.*

class MainActivity : ComponentActivity() {
    private val controller: Controller by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val store = ProfileStore(this)
        setContent {
            var profile by remember { mutableStateOf(store.read()) }
            JanusTheme(profile) { JanusScreen(controller, profile) { store.save(it); profile = it } }
        }
    }
}
