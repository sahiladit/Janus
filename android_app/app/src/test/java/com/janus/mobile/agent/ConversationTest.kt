package com.janus.mobile.agent

import org.junit.Assert.*
import org.junit.Test

class ConversationTest {
    @Test fun onlySelectedDeviceHistoryAndResultsAreSent() {
        val a = Device("a", "Mac", "macos-test", true)
        val b = Device("b", "Windows", "windows-simulator", true)
        val state = ScreenState(selected = a, conversations = mapOf(
            "a" to listOf(ChatEntry.Message("user", "Hello Mac"), ChatEntry.Execution("a-task", "Storage"),
                ChatEntry.Execution("b-task", "Wrong target"), ChatEntry.Message("assistant", "local error", forContext=false), ChatEntry.Message("user", "How much?")),
            "b" to listOf(ChatEntry.Message("user", "Private Windows message"))), tasks = listOf(
            Task("a-task", "a", "get_storage_status", "completed", "12 GiB free"),
            Task("b-task", "b", "get_device_status", "completed", "Wrong result")))
        assertEquals(3, state.turnsFor("a").size)
        assertTrue(state.turnsFor("a")[1].content.contains("12 GiB free"))
        assertEquals(listOf(ChatTurn("user", "Private Windows message")), state.turnsFor("b"))
        assertEquals(1, state.copy(selected=b).conversation.size)
    }
    @Test fun contextIsBoundedAndNewActionsAreRouted() {
        val state = ScreenState(conversations = mapOf("a" to (1..30).map { ChatEntry.Message("user", "$it") }))
        assertEquals(12, state.turnsFor("a").size)
        assertEquals("30", state.turnsFor("a").last().content)
        val cap = Capability("open_calculator", "Calculator", "", false, false, emptyList(), true)
        assertEquals(ActionRequest("open_calculator"), CommandRouter.resolve("Please open calculator", listOf(cap)))
        assertNull(CommandRouter.resolve("open calculator and delete files", listOf(cap)))
    }
}
