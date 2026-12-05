package com.janus.mobile.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class Profile(val name: String = "", val appearance: String = "System", val accent: String = "Blue", val showOffline: Boolean = false, val usb: Boolean = false)

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("janus_appearance", Context.MODE_PRIVATE)
    fun read() = Profile(prefs.getString("name", "").orEmpty().take(40),
        prefs.getString("appearance", "System").orEmpty().takeIf { it in listOf("System", "Light", "Dark") } ?: "System",
        prefs.getString("accent", "Blue").orEmpty().takeIf { it in listOf("Blue", "Graphite", "Sage") } ?: "Blue", prefs.getBoolean("offline", false), prefs.getBoolean("usb", false))
    fun save(value: Profile) { prefs.edit().putString("name", value.name.trim().take(40)).putString("appearance", value.appearance).putString("accent", value.accent).putBoolean("offline", value.showOffline).putBoolean("usb", value.usb).apply() }
}

@Composable
fun JanusTheme(profile: Profile, content: @Composable () -> Unit) {
    val dark = when (profile.appearance) { "Dark" -> true; "Light" -> false; else -> isSystemInDarkTheme() }
    val primary = when (profile.accent) {
        "Graphite" -> if (dark) Color(0xFFD1D5DB) else Color(0xFF454B56)
        "Sage" -> if (dark) Color(0xFFA6D5BC) else Color(0xFF27644D)
        else -> if (dark) Color(0xFF8DBBFF) else Color(0xFF0066CC)
    }
    val colors = if (dark) darkColorScheme(primary = primary, onPrimary = Color(0xFF11151B),
        background = Color(0xFF101114), surface = Color(0xFF1D1E22), surfaceVariant = Color(0xFF292B30),
        onBackground = Color(0xFFF3F3F5), onSurface = Color(0xFFF3F3F5), onSurfaceVariant = Color(0xFFB9BAC2))
    else lightColorScheme(primary = primary, onPrimary = Color.White, background = Color(0xFFF2F2F7),
        surface = Color.White, surfaceVariant = Color(0xFFE8E9EE), onBackground = Color(0xFF18191D),
        onSurface = Color(0xFF18191D), onSurfaceVariant = Color(0xFF585D68))
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun ProfileDialog(profile: Profile, onDismiss: () -> Unit, onSave: (Profile) -> Unit) {
    var draft by remember { mutableStateOf(profile) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Make Janus yours") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(draft.name, { draft = draft.copy(name = it.take(40)) }, label = { Text("Display name (optional)") }, singleLine = true)
                Text("Appearance")
                listOf("System", "Light", "Dark").forEach { choice ->
                    FilterChip(selected = draft.appearance == choice, onClick = { draft = draft.copy(appearance = choice) }, label = { Text(choice) })
                }
                Text("Accent")
                listOf("Blue", "Graphite", "Sage").forEach { choice ->
                    FilterChip(selected = draft.accent == choice, onClick = { draft = draft.copy(accent = choice) }, label = { Text(choice) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(checked = draft.showOffline, onCheckedChange = { draft = draft.copy(showOffline = it) })
                    Text("Show offline devices")
                }
                Text("Appearance preferences stay on this phone. No API key is saved.", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(onClick = { onSave(draft.copy(name = draft.name.trim())) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
