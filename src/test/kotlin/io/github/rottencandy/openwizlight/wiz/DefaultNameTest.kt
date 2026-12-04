package io.github.rottencandy.openwizlight.wiz

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultNameTest {

    private val device = WizDevice(ip = "192.168.1.2", mac = "a8bb501a2b3c")

    @Test
    fun `unknown model falls back to WiZ`() {
        assertEquals("WiZ 1A2B3C", device.defaultName())
    }

    @Test
    fun `kind comes from the module name`() {
        assertEquals("RGB tunable 1A2B3C", device.copy(moduleName = "ESP25_SHRGB_01").defaultName())
        assertEquals("Socket 1A2B3C", device.copy(moduleName = "ESP10_SOCKET_06").defaultName())
    }

    @Test
    fun `detected capabilities take precedence`() {
        val caps = WizCapabilities(DeviceClass.DIMMABLE_WHITE, effects = true, dualHead = false, null, MIN_DIMMING)
        assertEquals("Dimmable white 1A2B3C", device.copy(capabilities = caps).defaultName())
    }
}
