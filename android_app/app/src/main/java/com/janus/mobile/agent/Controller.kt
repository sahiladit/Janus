package com.janus.mobile.agent

import androidx.lifecycle.AndroidViewModel
import android.app.Application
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


class Controller(application: Application) : AndroidViewModel(application) {
    private val history = HistoryStore(application)
    private val mutable = MutableStateFlow(history.read())
    val state = mutable.asStateFlow()
    private var api: JanusApi? = null
    private fun append(id: String, entry: ChatEntry) {
        mutable.update { s -> s.copy(conversations = s.conversations + (id to (s.conversations[id].orEmpty() + entry).takeLast(100))) }
        history.save(mutable.value)
    }
    fun switchChat(sessionId: String? = null) {
        if (mutable.value.busy) return
        val id = mutable.value.selected?.id ?: return
        mutable.update { it.switchChat(id, sessionId) }
        history.save(mutable.value)
    }
    fun clearChats() {
        if (mutable.value.busy) return
        val id = mutable.value.selected?.id ?: return
        mutable.update { it.copy(conversations = it.conversations - id, archives = it.archives - id, tasks = it.tasks.filterNot { t -> t.deviceId == id }) }
        history.save(mutable.value)
    }
    private fun operation(chatError: Boolean = false, block: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = when (e) {
                    is ApiException -> e.message.orEmpty()
                    is java.io.IOException -> "Connection lost. A submitted task may still have run. Check before retrying."
                    else -> "Could not complete the request. Check the backend."
                }
                mutable.update { it.copy(message = message) }
                if (chatError) mutable.value.selected?.let { append(it.id, ChatEntry.Message("assistant", message, forContext = false)) }
            } finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun connect(key: String, usb: Boolean) = operation {
        require(key.trim().length >= 24)
        val client = JanusApi(key.trim(), if (usb) "http://127.0.0.1:8000" else "http://10.0.2.2:8000")
        val devices = client.devices()
        api = client
        mutable.value = history.read().copy(connected = true, busy = true, devices = devices, message = "Choose a device.")
    }
    fun disconnect() {
        if (mutable.value.busy) return
        api = null
        mutable.value = history.read()
    }
    fun back() {
        if (!mutable.value.busy) mutable.update { it.copy(selected = null, capabilities = emptyList(), message = "Choose a device.") }
    }
    fun refresh() = operation(chatError = true) {
        val client = api ?: return@operation
        val list = client.devices()
        val current = list.firstOrNull { it.id == mutable.value.selected?.id }
        mutable.update { it.copy(devices = list, selected = current, capabilities = emptyList(), message = "Devices refreshed.") }
        if (current != null) loadCapabilities(client, current)
    }
    fun select(device: Device) = operation {
        val client = api ?: return@operation
        mutable.update { it.copy(selected = device, capabilities = emptyList(), message = "") }
        loadCapabilities(client, device)
    }
    private suspend fun loadCapabilities(client: JanusApi, device: Device): Discovery {
        val info = client.discover(device.id)
        mutable.update { it.copy(selected = device.copy(online = info.online), devices = it.devices.map { d -> if (d.id == device.id) d.copy(online = info.online) else d }, capabilities = info.capabilities) }
        return info
    }
    fun workspace(mode: WorkspaceMode) = operation(chatError = true) {
        val client = api ?: return@operation
        val device = mutable.value.selected ?: return@operation
        append(device.id, ChatEntry.Message("assistant", "Here is your ${mode.label.lowercase()}.", client.workspace(device.id, mode), false))
    }
    fun command(text: String) = operation(chatError = true) {
        val client = api ?: return@operation
        val device = mutable.value.selected ?: return@operation
        val prompt = text.trim().take(1000)
        if (prompt.isEmpty()) return@operation
        append(device.id, ChatEntry.Message("user", prompt))
        val mode = WorkspaceMode.resolve(prompt)
        if (mode != null) {
            append(device.id, ChatEntry.Message("assistant", "Here is your ${mode.label.lowercase()}.", client.workspace(device.id, mode), false))
            return@operation
        }
        // Exact supported commands remain local and execute directly after validation.
        val action = CommandRouter.resolve(prompt, mutable.value.capabilities)
        if (action != null) { submit(client, device, action); return@operation }
        // Only the selected device's bounded conversation goes to Groq.
        // Task results are included only on a subsequent cloud chat request.
        val turns = mutable.value.turnsFor(device.id)
        val reply = client.chat(device.id, turns)
        loadCapabilities(client, device)
        append(device.id, ChatEntry.Message("assistant", reply.message, reply.spec))
    }
    fun execute(action: ActionRequest) = operation(chatError = true) {
        val client = api ?: return@operation
        val device = mutable.value.selected ?: return@operation
        submit(client, device, action)
    }
    private suspend fun submit(client: JanusApi, device: Device, action: ActionRequest) {
        val info = loadCapabilities(client, device)
        val cap = info.capabilities.find { compatible(action, it) }
        if (!info.online || cap == null || !cap.allowed) {
            append(device.id, ChatEntry.Message("assistant", "Action unavailable: device offline or permission denied.", forContext = false))
            return
        }
        val task = client.submit(device.id, action)
        require(task.deviceId == device.id)
        record(task)
        append(device.id, ChatEntry.Execution(task.id, actionTitle(action)))
        monitor(client, task)
    }
    fun check(task: Task) = operation(chatError = true) {
        val client = api ?: return@operation
        if (task.deviceId != mutable.value.selected?.id) return@operation
        val current = client.task(task.id)
        require(current.deviceId == task.deviceId)
        monitor(client, current)
    }
    private suspend fun monitor(client: JanusApi, initial: Task) {
        var task = initial
        repeat(20) {
            require(task.deviceId == initial.deviceId)
            record(task)
            if (task.terminal) return
            delay(750)
            task = client.task(task.id)
        }
        require(task.deviceId == initial.deviceId)
        record(task)
    }
    private fun record(task: Task) {
        mutable.update { s -> s.copy(tasks = (listOf(task) + s.tasks.filterNot { it.id == task.id }).take(300)) }
        history.save(mutable.value)
    }
}
