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
import androidx.compose.ui.unit.sp

data class Profile(val name: String = "", val appearance: String = "System", val accent: String = "Graphite", val showOffline: Boolean = false, val usb: Boolean = false)

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("janus_appearance", Context.MODE_PRIVATE)
    fun read() = Profile(prefs.getString("name", "").orEmpty().take(40),
        prefs.getString("appearance", "System").orEmpty().takeIf { it in listOf("System", "Light", "Dark") } ?: "System",
        prefs.getString("accent", "Graphite").orEmpty().takeIf { it in listOf("Blue", "Graphite", "Sage") } ?: "Graphite", prefs.getBoolean("offline", false), prefs.getBoolean("usb", false))
    fun save(value: Profile) { prefs.edit().putString("name", value.name.trim().take(40)).putString("appearance", value.appearance).putString("accent", value.accent).putBoolean("offline", value.showOffline).putBoolean("usb", value.usb).apply() }
}

@Composable
fun JanusTheme(profile: Profile, content: @Composable () -> Unit) {
    val dark = when (profile.appearance) { "Dark" -> true; "Light" -> false; else -> isSystemInDarkTheme() }
    val primary = if (dark) Color(0xFFD6D7DB) else when (profile.accent) {
        "Graphite" -> if (dark) Color(0xFFD1D5DB) else Color(0xFF454B55)
        "Sage" -> if (dark) Color(0xFFA6D5BC) else Color(0xFF27644D)
        else -> if (dark) Color(0xFF8DBBFF) else Color(0xFF0066CC)
    }
    val colors = if (dark) darkColorScheme(
        primary = primary, onPrimary = Color(0xFF1B1D21), primaryContainer = Color(0xFF373B42), onPrimaryContainer = Color(0xFFF2F2F7),
        secondary = Color(0xFFD1D1D6), onSecondary = Color(0xFF1B1D21), secondaryContainer = Color(0xFF373B42), onSecondaryContainer = Color(0xFFF2F2F7),
        tertiary = Color(0xFF9CC4B4), onTertiary = Color(0xFF1B1D21), tertiaryContainer = Color(0xFF454B55), onTertiaryContainer = Color(0xFFF2F2F7),
        background = Color(0xFF1B1D21), surface = Color(0xFF292C32), surfaceVariant = Color(0xFF373B42),
        surfaceContainerLowest = Color(0xFF161618), surfaceContainerLow = Color(0xFF24282F), surfaceContainer = Color(0xFF292C32),
        surfaceContainerHigh = Color(0xFF353942), surfaceContainerHighest = Color(0xFF454B55),
        surfaceTint = Color.Transparent, outline = Color(0xFF8E8E93), outlineVariant = Color(0xFF454B55),
        onBackground = Color(0xFFF2F2F7), onSurface = Color(0xFFF2F2F7), onSurfaceVariant = Color(0xFFAEAEB2))
    else lightColorScheme(
        primary = primary, onPrimary = Color.White, primaryContainer = Color(0xFFE5E5EA), onPrimaryContainer = Color(0xFF24282F),
        secondary = Color(0xFF454B55), onSecondary = Color.White, secondaryContainer = Color(0xFFDEE5ED), onSecondaryContainer = Color(0xFF24282F),
        tertiary = Color(0xFF386D5E), onTertiary = Color.White, tertiaryContainer = Color(0xFFD1D1D6), onTertiaryContainer = Color(0xFF24282F),
        background = Color(0xFFEEF0F4), surface = Color(0xFFFCFCFE), surfaceVariant = Color(0xFFE5E5EA),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAFAFC), surfaceContainer = Color(0xFFF2F2F7),
        surfaceContainerHigh = Color(0xFFE5E5EA), surfaceContainerHighest = Color(0xFFD1D1D6),
        surfaceTint = Color.Transparent, outline = Color(0xFF77777C), outlineVariant = Color(0xFFD1D1D6),
        onBackground = Color(0xFF1B1D21), onSurface = Color(0xFF1B1D21), onSurfaceVariant = Color(0xFF5C5C63))
    val typography = Typography()
    MaterialTheme(colorScheme = colors, typography = typography.copy(
        bodyLarge = typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.sp),
        bodyMedium = typography.bodyMedium.copy(fontSize = 17.sp, lineHeight = 24.sp),
        bodySmall = typography.bodySmall.copy(fontSize = 16.sp, lineHeight = 23.sp),
        labelLarge = typography.labelLarge.copy(fontSize = 16.sp),
        labelMedium = typography.labelMedium.copy(fontSize = 16.sp),
        labelSmall = typography.labelSmall.copy(fontSize = 16.sp)), content = content)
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
                Text("Light mode accent")
                Text("Dark mode always uses Graphite.", fontSize = 17.sp)
                listOf("Blue", "Graphite", "Sage").forEach { choice ->
                    FilterChip(selected = draft.accent == choice, onClick = { draft = draft.copy(accent = choice) }, label = { Text(choice) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(checked = draft.showOffline, onCheckedChange = { draft = draft.copy(showOffline = it) })
                    Text("Show offline devices")
                }

            }
        }, confirmButton = { TextButton(onClick = { onSave(draft.copy(name = draft.name.trim())) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
