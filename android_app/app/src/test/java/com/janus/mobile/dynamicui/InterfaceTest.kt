package com.janus.mobile.dynamicui

import com.janus.mobile.agent.*
import org.junit.Assert.*
import org.junit.Test

class InterfaceTest {
    private fun spec(nodes: String, device: String = "mac", version: Int = 1) = """{"version":$version,"device_id":"$device","title":"Workspace","components":[$nodes]}"""
    private val button = """{"id":"open","type":"button","label":"Open","action":{"capability":"open_application","parameters":{"application":"textedit"}}}"""
    @Test fun acceptsSupportedButton() {
        val parsed = InterfaceDecoder.decode(spec(button), "mac")
        assertEquals(ActionRequest("open_application", "textedit"), (parsed.nodes.single() as Node.Action).request)
    }
    @Test fun rejectsUntrustedSpecs() {
        for (raw in listOf(spec(button, "other"), spec(button, version = 2), spec("$button,$button"), spec(button.replace("textedit", "terminal")), spec(button.replace("open_application", "run_shell")), spec(button.replace("\"application\":", "\"extra\":true,\"application\":")), spec("""{"id":"script","type":"webview","label":"bad"}"""))) {
            assertTrue(runCatching { InterfaceDecoder.decode(raw, "mac") }.isFailure)
        }
    }
    @Test fun commandAndWorkspaceRouting() {
        val c = Capability("open_application", "Open", "", true, false, listOf("textedit"), true)
        assertEquals(ActionRequest("open_application", "textedit"), CommandRouter.resolve("Janus, can you please launch TextEdit on my Mac?", listOf(c)))
        assertNull(CommandRouter.resolve("open TextEdit and run shell", listOf(c)))
        assertEquals(WorkspaceMode.OVERVIEW, WorkspaceMode.resolve("Janus, open my development workspace."))
        assertNull(WorkspaceMode.resolve("delete all files"))
        assertTrue(compatible(ActionRequest("open_application", "textedit"), c))
        assertFalse(compatible(ActionRequest("open_application", "notepad"), c))
    }
}
