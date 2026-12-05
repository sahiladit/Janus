package com.janus.mobile.agent

import org.junit.Assert.*
import org.junit.Test

class CommandRouterTest {
    private fun launch(app: String) = Capability("open_application", "Open", "", true, false, listOf(app), true)
    private val status = Capability("get_device_status", "Status", "", false, true, emptyList(), true)
    @Test fun normalizesSupportedCommand() = assertEquals(ActionRequest("open_application", "notepad"), CommandRouter.resolve("  OPEN   Notepad ", listOf(launch("notepad"))))
    @Test fun rejectsWrongDevice() = assertNull(CommandRouter.resolve("open textedit", listOf(launch("notepad"))))
    @Test fun rejectsArbitraryCommands() = assertNull(CommandRouter.resolve("run shell", listOf(launch("notepad"), status)))
    @Test fun statusShortcutDoesNotGrantPermission() = assertEquals(ActionRequest("get_device_status"), CommandRouter.resolve("check device status", listOf(status)))
    @Test fun rejectsUnsupportedVersion() = assertNull(CommandRouter.resolve("open notepad", listOf(launch("notepad").copy(supported = false))))
}
