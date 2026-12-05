package com.janus.mobile.dynamicui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.janus.mobile.agent.*
import com.janus.mobile.ui.JanusPanel
import com.janus.mobile.ui.TaskRow

@Composable
fun DynamicRenderer(spec: InterfaceSpec, state: ScreenState, onAction: (ActionRequest) -> Unit, onCheck: (Task) -> Unit) {
    val device = state.selected ?: return
    if (spec.deviceId != device.id) return
    JanusPanel {
        Text(spec.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        spec.nodes.forEach { node -> key(node.id) {
            when (node) {
                is Node.Copy -> Text(node.text, fontSize = 17.sp, lineHeight = 24.sp)
                is Node.Status -> Text(if (device.online) "Device online" else "Device offline", fontSize = 18.sp)
                is Node.Activity -> {
                    Text("Latest task", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    val task = state.tasks.firstOrNull { it.deviceId == device.id }
                    if (task == null) Text("No recent task.", fontSize = 17.sp) else TaskRow(task, state.busy, onCheck)
                }
                is Node.Action -> {
                    val cap = state.capabilities.firstOrNull { compatible(node.request, it) }
                    val permitted = cap?.allowed == true
                    val label = actionTitle(node.request)
                    if (node.request.arguments.isNotEmpty()) {
                        Text("Review action", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        node.request.arguments.entries.sortedBy { if (it.key == "text") 1 else 0 }.forEach { (name, value) ->
                            Text(when (name) { "path" -> "Folder or file"; "text" -> "Content"; "date" -> "Date"; else -> "Title" }, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
                                Text(value, Modifier.fillMaxWidth().padding(12.dp), fontSize = 17.sp, lineHeight = 23.sp,
                                    fontFamily = if (node.request.action == "write_project_file" && name == "text") FontFamily.Monospace else FontFamily.Default)
                            }
                        }
                        if (node.request.action == "run_python_project") Text("Runs a locally approved Python file with your Mac user permissions.", fontSize = 17.sp)
                    }
                    Button(onClick = { onAction(node.request) }, enabled = !state.busy && device.online && permitted,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                        Text((if (node.request.arguments.isNotEmpty()) "Confirm: " else "") + label + if (cap?.simulated == true) " · Simulated" else "", fontSize = 17.sp)
                    }
                    if (!permitted || !device.online) Text(if (!device.online) "Device offline" else "Permission required", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } }
    }
}
