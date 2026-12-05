package com.janus.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun TaskRow(task: Task, busy: Boolean, onCheck: (Task) -> Unit) {
    Text(when (task.status) { "completed" -> "Completed"; "failed" -> "Failed"; else -> "In progress" },
        fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
        color = if (task.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    task.result?.let { Text(it, fontSize = 17.sp, lineHeight = 24.sp) }
    if (!task.terminal) OutlinedButton(onClick = { onCheck(task) }, enabled = !busy) { Text("Check status", fontSize = 16.sp) }
}

@Composable
fun JanusScreen(controller: Controller, profile: Profile, onProfile: (Profile) -> Unit) {
    val state by controller.state.collectAsState()
    var apiKey by remember { mutableStateOf("") }
    var command by remember(state.selected?.id) { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    var actions by remember { mutableStateOf(false) }
    var sessions by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val device = state.selected
    BackHandler(enabled = device != null) { if (!state.busy) controller.back() }
    if (settings) ProfileDialog(profile, { settings = false }) { onProfile(it); settings = false }
    if (sessions && device != null) AlertDialog(onDismissRequest = { sessions = false }, title = { Text("Conversations") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Button(onClick = { controller.switchChat(); sessions = false; command = "" }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("New chat", fontSize = 18.sp) } }
                items(state.archives[device.id].orEmpty(), key = { it.id }) { chat ->
                    Surface(Modifier.fillMaxWidth().clickable(enabled = !state.busy) { controller.switchChat(chat.id); sessions = false; command = "" },
                        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(chat.title, Modifier.padding(16.dp), fontSize = 18.sp, lineHeight = 25.sp)
                    }
                }
                item { TextButton(onClick = { sessions = false; confirmClear = true }, enabled = !state.busy) { Text("Clear local chats", fontSize = 17.sp, color = MaterialTheme.colorScheme.error) } }
            }
        }, confirmButton = { TextButton(onClick = { sessions = false }) { Text("Done", fontSize = 17.sp) } })
    if (confirmClear && device != null) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Clear conversations?") },
        text = { Text("Remove this device's conversations from this phone. Backend task records are not deleted.", fontSize = 18.sp) },
        confirmButton = { TextButton(onClick = { controller.clearChats(); confirmClear = false }) { Text("Clear", fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", fontSize = 18.sp) } })
    if (actions && device != null) AlertDialog(onDismissRequest = { actions = false }, title = { Text("Device actions") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Run an approved action or open a workspace.", fontSize = 16.sp) }
                items(state.capabilities.flatMap { cap -> cap.requests().map { cap to it } }) { (cap, request) ->
                    Button(onClick = { actions = false; controller.execute(request) },
                        enabled = !state.busy && device.online && cap.allowed, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(actionTitle(request) + if (!cap.allowed) " · Locked" else if (cap.simulated) " · Simulated" else "", fontSize = 16.sp)
                    }
                }
                item { HorizontalDivider(); Spacer(Modifier.height(8.dp)) }
                items(WorkspaceMode.entries.toList()) { mode ->
                    OutlinedButton(onClick = { actions = false; controller.workspace(mode) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(mode.label, fontSize = 16.sp) }
                }
            }
        }, confirmButton = { TextButton(onClick = { actions = false }) { Text("Done", fontSize = 17.sp) } })
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (device != null) TextButton(onClick = controller::back, enabled = !state.busy, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("‹ Devices", fontSize = 17.sp) }
                else Text("Janus", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (device != null) { Spacer(Modifier.weight(1f)); TextButton(onClick = { sessions = true }, enabled = !state.busy) { Text("Chats", fontSize = 17.sp) } }
                TextButton(onClick = { settings = true }) { Text("Settings", fontSize = 17.sp) }
            }
            if (!state.connected) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item { Text(if (profile.name.isBlank()) "Welcome to Janus" else "Welcome, ${profile.name}", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold) }
                    item { JanusPanel {
                        Text("Connect", fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(apiKey, { apiKey = it }, label = { Text("Janus API key", fontSize = 16.sp) }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !state.busy)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(profile.usb, { onProfile(profile.copy(usb = it)) }, enabled = !state.busy)
                            Text("USB connection", fontSize = 17.sp)
                        }
                        Button(onClick = { controller.connect(apiKey, profile.usb) }, enabled = !state.busy && apiKey.trim().length >= 24 && BuildMode.debug, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Connect", fontSize = 18.sp) }
                        if (!BuildMode.debug) Text("Local controller is disabled in release builds.")
                    } }
                    item { Text("Chats stay on this phone. Recent messages are sent to Groq when you ask AI. Do not enter secrets.", fontSize = 17.sp, lineHeight = 24.sp) }
                    item { Text(state.message, fontSize = 16.sp) }
                }
            } else if (device == null) {
                LaunchedEffect(Unit) { apiKey = "" }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (profile.name.isBlank()) "Your devices" else "${profile.name}'s devices", fontSize = 27.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = controller::refresh, enabled = !state.busy) { Text("Refresh", fontSize = 16.sp) }
                }
                val visible = state.devices.filter { it.online || profile.showOffline }.sortedByDescending { it.online }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    if (visible.isEmpty()) item { Text("No online devices. Start an agent and refresh.", fontSize = 17.sp) }
                    items(visible, key = { it.id }) { d ->
                        Surface(Modifier.fillMaxWidth().clickable(enabled = !state.busy) { controller.select(d) }, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(d.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                    Text(if (d.online) "●  Online" else "Offline", fontSize = 17.sp, color = if (d.online) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("›", fontSize = 28.sp)
                            }
                        }
                    }

                    item { TextButton(onClick = controller::disconnect, enabled = !state.busy) { Text("Disconnect", fontSize = 17.sp) } }
                    if (state.message != "Choose a device." && state.message != "Devices refreshed.") item { Text(state.message, fontSize = 16.sp) }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(device.name, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (device.online) "●  Online" else "Offline", fontSize = 17.sp, color = if (device.online) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = controller::refresh, enabled = !state.busy) { Text("Refresh", fontSize = 16.sp) }
                }
                val listState = rememberLazyListState()
                val entries = state.conversation
                LaunchedEffect(device.id, entries.size, state.busy) {
                    if (entries.isNotEmpty()) listState.scrollToItem(entries.lastIndex)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (entries.isEmpty()) item {
                        Text(if (profile.name.isBlank()) "What can I do for you?" else "How can I help, ${profile.name}?", fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(16.dp))
                        Text("Ask a question or choose an action.", fontSize = 18.sp)
                    }
                    items(entries) { entry -> when (entry) {
                        is ChatEntry.Message -> {
                            val user = entry.role == "user"
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = if (user) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(Modifier.widthIn(max = 340.dp), shape = RoundedCornerShape(24.dp), color = if (user) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
                                    Text(entry.text, Modifier.padding(horizontal = 18.dp, vertical = 14.dp), fontSize = 18.sp, lineHeight = 25.sp)
                                }
                                entry.spec?.let { DynamicRenderer(it, state, controller::execute, controller::check) }
                            }
                        }
                        is ChatEntry.Execution -> JanusPanel {
                            Text(entry.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            val task = state.tasks.firstOrNull { it.id == entry.taskId && it.deviceId == device.id }
                            if (task != null) TaskRow(task, state.busy, controller::check) else Text("Saved task result is no longer available on this phone.", fontSize = 17.sp)
                        }
                    } }
                }
                if (state.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Working…", Modifier.padding(vertical = 5.dp), fontSize = 16.sp) }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(command, { command = it.take(1000) }, placeholder = { Text("Message Janus…", fontSize = 17.sp) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp), maxLines = 4, enabled = !state.busy, modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp))
                    Button(onClick = { controller.command(command); command = "" }, enabled = !state.busy && command.isNotBlank(), modifier = Modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(22.dp)) { Text("Send", fontSize = 17.sp) }
                }
                OutlinedButton(onClick = { actions = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 48.dp)) { Text("Actions", fontSize = 17.sp) }
            }
            if (state.busy && device == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
