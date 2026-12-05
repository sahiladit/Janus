package com.janus.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.janus.mobile.agent.*

@Composable
fun JanusScreen(controller: Controller) {
    val state by controller.state.collectAsState()
    var key by remember { mutableStateOf("") }
    var usb by remember { mutableStateOf(false) }
    var command by remember { mutableStateOf("") }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("J A N U S", style = MaterialTheme.typography.headlineMedium)
            Text("Device controller  /  Sprint 03", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!state.connected) {
                Text("Connect to Janus", style = MaterialTheme.typography.titleLarge)
                Text("Local development only. Enter ONE_API_KEY from your Mac's .env file. It stays in app memory, not storage.")
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Development API key") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !state.busy)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = usb, onCheckedChange = { usb = it }, enabled = !state.busy)
                    Text("USB / adb reverse (physical Android)")
                }
                Text(if (usb) "http://127.0.0.1:8000" else "http://10.0.2.2:8000", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { controller.connect(key, usb) }, enabled = !state.busy && key.trim().length >= 24 && BuildMode.debug,
                    modifier = Modifier.fillMaxWidth()) { Text("Connect") }
                if (!BuildMode.debug) Text("Local controller is disabled in release builds.")
                LaunchedEffect(state.connected) { if (state.connected) key = "" }
            } else {
                LaunchedEffect(Unit) { key = "" }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Session connected", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { controller.disconnect(); command = "" }, enabled = !state.busy) { Text("Disconnect") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Devices", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = controller::refresh, enabled = !state.busy) { Text("Refresh") }
                }
                if (state.devices.isEmpty()) Text("No registered devices. Start the Python agent, then refresh.")
                state.devices.sortedByDescending { it.online }.forEach { device ->
                    OutlinedCard(onClick = { controller.select(device) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(device.name, style = MaterialTheme.typography.titleMedium)
                            Text("${device.platform} • ${if (device.online) "Online" else "Offline"}")
                            Text(device.id.take(8), style = MaterialTheme.typography.labelSmall)
                            if (state.selected?.id == device.id) Text("Selected", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                state.selected?.let { device ->
                    HorizontalDivider()
                    Text("Capabilities", style = MaterialTheme.typography.titleLarge)
                    Text("Target: ${device.name} · ${if (device.online) "Online" else "Offline"}")
                    if (state.capabilities.isEmpty()) Text("No capabilities loaded. Refresh to try again.")
                    state.capabilities.forEach { capability ->
                        CapabilityCard(capability, device.online && !state.busy, controller::execute)
                    }
                    Text("Command", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(command, { command = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Enter a supported command") }, enabled = !state.busy)
                    Text("Try: open notepad, open textedit, or check device status. Availability depends on the selected device.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { controller.command(command); command = "" }, enabled = !state.busy && device.online && command.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Send command") }
                }
                HorizontalDivider()
                Text("Task activity", style = MaterialTheme.typography.titleLarge)
                if (state.tasks.isEmpty()) Text("No tasks in this session.")
                state.tasks.forEach { task ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(task.action, style = MaterialTheme.typography.titleMedium)
                            Text("${task.status.uppercase()} · device ${task.deviceId.take(8)}")
                            Text(task.id, style = MaterialTheme.typography.labelSmall)
                            task.result?.let { Text(it) }
                            if (!task.terminal) OutlinedButton(onClick = { controller.check(task) }, enabled = !state.busy) { Text("Check status") }
                        }
                    }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(state.message, style = MaterialTheme.typography.bodyMedium)
            Text("Local prototype • Software that adapts to you.", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Reusable action surface. Sprint 4 can bind a validated interface node to the same ActionRequest. */
@Composable
fun CapabilityCard(capability: Capability, enabled: Boolean, onAction: (ActionRequest) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(capability.label, style = MaterialTheme.typography.titleMedium)
            Text(capability.description, style = MaterialTheme.typography.bodySmall)
            Text(if (capability.allowed) "Permission allowed" else "Permission denied", color = if (capability.allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            if (capability.simulated) Text("Simulation only", style = MaterialTheme.typography.labelMedium)
            if (!capability.supported) Text("Unsupported schema/version in this client.")
            else if (capability.action == "open_application") capability.applications.forEach { app ->
                Button(onClick = { onAction(ActionRequest(capability.action, app)) }, enabled = enabled && capability.allowed, modifier = Modifier.fillMaxWidth()) { Text("Open $app") }
            } else if (capability.action == "get_device_status") {
                Button(onClick = { onAction(ActionRequest(capability.action)) }, enabled = enabled && capability.allowed, modifier = Modifier.fillMaxWidth()) { Text("Check device status") }
            }
        }
    }
}
