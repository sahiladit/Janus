package com.janus.mobile.agent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.janus.mobile.network.JanusApi
import com.janus.mobile.network.ApiException
import com.janus.mobile.dynamicui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScreenState(val connected: Boolean = false, val busy: Boolean = false,
    val devices: List<Device> = emptyList(), val selected: Device? = null,
    val capabilities: List<Capability> = emptyList(), val tasks: List<Task> = emptyList(), val message: String = "Connect to your local Janus backend.",
    val workspace: InterfaceSpec? = null, val mode: WorkspaceMode = WorkspaceMode.OVERVIEW, val aiWorkspace: Boolean = false)

class Controller : ViewModel() {
    private val mutable = MutableStateFlow(ScreenState())
    val state = mutable.asStateFlow()
    private var api: JanusApi? = null
    private fun operation(block: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = when (e) {
                    is ApiException -> e.message.orEmpty()
                    is java.io.IOException -> "Network error. Check backend and emulator. A submitted task may still have executed; do not blindly retry."
                    else -> "Unexpected response or invalid input. Check the backend API."
                }
                mutable.update { it.copy(message = message) }
            } finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun connect(key: String, usb: Boolean) = operation {
        require(key.trim().length >= 24)
        val client = JanusApi(key.trim(), if (usb) "http://127.0.0.1:8000" else "http://10.0.2.2:8000")
        val devices = client.devices() // authenticated test, not just /health
        api = client
        mutable.update { ScreenState(connected = true, busy = true, devices = devices, message = "Connected. Select a device.") }
    }
    fun disconnect() {
        if (mutable.value.busy) return
        api = null
        mutable.value = ScreenState()
    }
    fun refresh() = operation {
        val client = api ?: return@operation
        val list = client.devices()
        val current = list.firstOrNull { it.id == mutable.value.selected?.id }
        mutable.update { it.copy(devices = list, selected = current, capabilities = emptyList(), workspace = null, message = "Devices refreshed.") }
        if (current != null) loadCapabilities(client, current)
    }
    fun select(device: Device) = operation {
        val client = api ?: return@operation
        mutable.update { it.copy(selected = device, capabilities = emptyList(), workspace = null) }
        loadCapabilities(client, device)
    }
    private suspend fun loadCapabilities(client: JanusApi, device: Device) {
        val info = client.discover(device.id)
        mutable.update { it.copy(selected = device.copy(online = info.online), devices = it.devices.map { d -> if (d.id == device.id) d.copy(online = info.online) else d }, capabilities = info.capabilities,
            message = if (info.online) "Capabilities loaded." else "Device is offline. Start the agent and refresh.") }
        fetchWorkspace(client, device, mutable.value.mode)
    }
    private suspend fun fetchWorkspace(client: JanusApi, device: Device, mode: WorkspaceMode) {
        mutable.update { it.copy(mode = mode, workspace = null, aiWorkspace = false) }
        val spec = client.workspace(device.id, mode)
        mutable.update { it.copy(workspace = spec, message = "${mode.label} ready.") }
    }
    fun workspace(mode: WorkspaceMode) = operation {
        val client = api ?: return@operation
        val device = mutable.value.selected ?: return@operation
        fetchWorkspace(client, device, mode)
    }
    fun command(text: String) {
        if (mutable.value.busy) return
        WorkspaceMode.resolve(text)?.let { workspace(it); return }
        val action = CommandRouter.resolve(text, mutable.value.capabilities)
        if (action == null) plan(text)
        else execute(action)
    }
    private fun plan(text: String) = operation {
        val client = api ?: return@operation
        val device = mutable.value.selected ?: return@operation
        mutable.update { it.copy(message = "Planning with cloud AI…", workspace = null, aiWorkspace = true) }
        val result = client.plan(device.id, text.trim())
        val info = client.discover(device.id)
        mutable.update { it.copy(workspace = result.spec, message = result.message, capabilities = info.capabilities,
            selected = device.copy(online = info.online),
            devices = it.devices.map { d -> if (d.id == device.id) d.copy(online = info.online) else d }) }
    }
    fun execute(action: ActionRequest) = operation {
        val client = api ?: return@operation
        val device = mutable.value.selected ?: return@operation
        // Recheck current permissions immediately before submit. Backend remains authoritative.
        val info = client.discover(device.id)
        mutable.update { it.copy(selected = device.copy(online = info.online), devices = it.devices.map { d -> if (d.id == device.id) d.copy(online = info.online) else d }, capabilities = info.capabilities) }
        val cap = info.capabilities.find { compatible(action, it) }
        if (!info.online || cap == null || !cap.allowed ||
            (action.action == "open_application" && action.application !in cap.applications) ||
            (action.action == "get_device_status" && action.application != null)) {
            mutable.update { it.copy(message = "Action blocked: offline, unsupported or permission denied.") }; return@operation
        }
        mutable.update { it.copy(message = "Submitting ${action.action}…") }
        val task = client.submit(device.id, action)
        record(task)
        monitor(client, task)
    }
    fun check(task: Task) = operation {
        val client = api ?: return@operation
        monitor(client, client.task(task.id))
    }
    private suspend fun monitor(client: JanusApi, initial: Task) {
        var task = initial
        repeat(20) {
            record(task)
            if (task.terminal) { mutable.update { s -> s.copy(message = "Task ${task.status}.") }; return }
            delay(750)
            task = client.task(task.id)
        }
        record(task)
        mutable.update { it.copy(message = if (task.terminal) "Task ${task.status}." else "Still running. Use Check status; do not resubmit.") }
    }
    private fun record(task: Task) = mutable.update { s -> s.copy(tasks = (listOf(task) + s.tasks.filterNot { it.id == task.id }).take(30)) }
}
