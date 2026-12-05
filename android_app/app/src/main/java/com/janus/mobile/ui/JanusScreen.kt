package com.janus.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.janus.mobile.agent.*
import com.janus.mobile.dynamicui.*

@Composable
fun JanusPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun TaskRow(task: Task, busy: Boolean, onCheck: (Task) -> Unit) {
    Text(task.action.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
    Text(task.status.replaceFirstChar { it.uppercase() }, color = if (task.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    task.result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    if (!task.terminal) TextButton(onClick = { onCheck(task) }, enabled = !busy) { Text("Check status") }
}

@Composable
fun JanusScreen(controller: Controller, profile: Profile, onProfile: (Profile) -> Unit) {
    val state by controller.state.collectAsState()
    var apiKey by remember { mutableStateOf("") }
    val usb = profile.usb
    var command by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    if (settings) ProfileDialog(profile, { settings = false }) { onProfile(it); settings = false }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("J A N U S", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { settings = true }) { Text("Personalize") }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(if (profile.name.isBlank()) "Your workspace." else "Hello, ${profile.name}.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                Text(if (state.connected) "Your devices. Your way." else "Connect to your digital environment.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!state.connected) {
                    JanusPanel {
                        Text("Connect to Janus", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(apiKey, { apiKey = it }, label = { Text("Development API key") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !state.busy)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = usb, onCheckedChange = { onProfile(profile.copy(usb = it)) }, enabled = !state.busy)
                            Text("USB / ADB reverse (physical Android)")
                        }
                        Text(if (usb) "http://127.0.0.1:8000" else "http://10.0.2.2:8000", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { controller.connect(apiKey, usb) }, enabled = !state.busy && apiKey.trim().length >= 24 && BuildMode.debug, modifier = Modifier.fillMaxWidth()) { Text("Connect") }
                        if (!BuildMode.debug) Text("Local controller is disabled in release builds.")
                    }
                } else {
                    LaunchedEffect(Unit) { apiKey = "" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Devices", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = controller::refresh, enabled = !state.busy) { Text("Refresh") }
                    }
                    val visible = state.devices.filter { it.online || profile.showOffline || state.selected?.id == it.id }.sortedByDescending { it.online }
                    if (visible.isEmpty()) Text("No online devices. Start an agent and refresh.")
                    visible.forEach { device ->
                        JanusPanel {
                            Text(device.name, style = MaterialTheme.typography.titleMedium)
                            Text("${device.platform} · ${if (device.online) "Online" else "Offline"} · ${device.id.take(8)}", style = MaterialTheme.typography.bodySmall)
                            if (state.selected?.id == device.id) Text("Selected", color = MaterialTheme.colorScheme.primary)
                            else TextButton(onClick = { controller.select(device) }, enabled = !state.busy) { Text("Select device") }
                        }
                    }
                    val hidden = state.devices.size - visible.size
                    if (hidden > 0) Text("$hidden offline devices hidden. Change in Personalize.", style = MaterialTheme.typography.bodySmall)
                    state.selected?.let { _ ->
                        Text("Choose an interface", style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WorkspaceMode.entries.forEach { mode ->
                                FilterChip(selected = !state.aiWorkspace && state.mode == mode, onClick = { controller.workspace(mode) }, enabled = !state.busy,
                                    label = { Text(mode.label, maxLines = 1) }, modifier = Modifier.weight(1f))
                            }
                        }
                        if (state.workspace == null) Text(if (state.aiWorkspace) "No AI workspace available yet." else "Workspace not loaded. Refresh or choose an interface.", style = MaterialTheme.typography.bodySmall)
                        else state.workspace?.let {
                            if (state.aiWorkspace) Text("AI-generated · Review controls before execution", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            DynamicRenderer(it, state, controller::execute, controller::check)
                        }
                        TextButton(onClick = { command = "open my development workspace" }) { Text("Try a workspace request") }
                    }
                    TextButton(onClick = { history = !history }) { Text(if (history) "Hide task history" else "Task history (${state.tasks.size})") }
                    if (history) state.tasks.forEach { task -> JanusPanel { Text("Device ${task.deviceId.take(8)}", style = MaterialTheme.typography.labelSmall); TaskRow(task, state.busy, controller::check) } }
                    TextButton(onClick = { controller.disconnect(); command = "" }, enabled = !state.busy) { Text("Disconnect") }
                }
                Text("Janus 0.5 · Local development build", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(state.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
            if (state.connected && state.selected != null) {
                Text("Custom prompts are sent to the cloud AI. Avoid secrets.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(command, { command = it.take(1000) }, placeholder = { Text("Ask Janus…") }, singleLine = true, enabled = !state.busy, modifier = Modifier.weight(1f), shape = RoundedCornerShape(28.dp))
                    Button(onClick = { controller.command(command); command = "" }, enabled = !state.busy && command.isNotBlank(), shape = RoundedCornerShape(24.dp)) { Text("Send") }
                }
            }
        }
    }
}
