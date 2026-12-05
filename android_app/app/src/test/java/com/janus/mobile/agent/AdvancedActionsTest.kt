package com.janus.mobile.agent

import com.janus.mobile.dynamicui.*
import org.junit.Assert.*
import org.junit.Test

class AdvancedActionsTest {
    @Test fun validTypedParametersAndNoTraversal() {
        assertTrue(validArguments(ActionRequest("write_project_file", arguments = mapOf("path" to "demo/main.py", "text" to "print(42)"))))
        assertFalse(validArguments(ActionRequest("write_project_file", arguments = mapOf("path" to "../main.py", "text" to "bad"))))
        assertFalse(validArguments(ActionRequest("create_calendar_event", arguments = mapOf("title" to "Birthday", "date" to "2026-02-30"))))
        assertTrue(validArguments(ActionRequest("create_calendar_event", arguments = mapOf("title" to "Birthday", "date" to "2026-12-17"))))
    }
    @Test fun archivesAreDeviceScopedAndCannotReplayButtons() {
        val request = ActionRequest("write_document", arguments = mapOf("text" to "Hello"))
        val spec = InterfaceSpec("a", "Write", listOf(Node.Action("a1", "Write", request)))
        val a = ChatEntry.Message("assistant", "Review", spec)
        val original = ScreenState(conversations = mapOf("a" to listOf(ChatEntry.Message("user", "Write a letter"), a), "b" to listOf(ChatEntry.Message("user", "Windows only"))))
        val next = original.switchChat("a")
        assertTrue(next.conversations["a"].orEmpty().isEmpty())
        assertEquals(original.conversations["b"], next.conversations["b"])
        val previous = next.archives.getValue("a").single()
        val restored = next.switchChat("a", previous.id)
        val message = restored.conversations.getValue("a").last() as ChatEntry.Message
        assertNull(message.spec)
        assertTrue(message.text.contains("Hello"))
        assertTrue(message.text.contains("not executed"))
    }
    @Test fun typedDecoderRejectsExtraFieldsAndWrongTarget() {
        val raw = """{"version":1,"device_id":"mac","title":"Write","components":[{"id":"write","type":"button","label":"Write","action":{"capability":"write_document","parameters":{"text":"Hi"}}}]}"""
        val action = (InterfaceDecoder.decode(raw, "mac").nodes.single() as Node.Action).request
        assertEquals("Hi", action.arguments["text"])
        assertTrue(runCatching { InterfaceDecoder.decode(raw, "other") }.isFailure)
        assertTrue(runCatching { InterfaceDecoder.decode(raw.replace("\"text\":\"Hi\"", "\"text\":\"Hi\",\"shell\":\"bad\""), "mac") }.isFailure)
    }
}
