package io.github.rottencandy.openwizlight.wiz

/**
 * A WiZ device found on the local network.
 *
 * @property moduleName hardware module identifier (e.g. "ESP01_SHRGB1C_31"), null until fetched
 * @property fwVersion firmware version, null until fetched
 * @property pilot current light state, null until fetched
 * @property systemConfig every field of the `getSystemConfig` reply, as display strings
 * @property capabilities supported controls, null until detected or if detection failed
 * @property requiresSigning whether the firmware only accepts signed writes (see [requiresSigning])
 */
data class WizDevice(
    val ip: String,
    val mac: String,
    val moduleName: String? = null,
    val fwVersion: String? = null,
    val pilot: WizPilot? = null,
    val systemConfig: Map<String, String> = emptyMap(),
    val capabilities: WizCapabilities? = null,
    val requiresSigning: Boolean = false,
)

/**
 * Name for a device the user hasn't named: its kind and the last six hex digits of its MAC,
 * as Home Assistant's WiZ integration does (e.g. "RGB tunable 1A2B3C"). The bulbs store no
 * name of their own. Until the kind is known it's "WiZ 1A2B3C".
 */
fun WizDevice.defaultName(): String {
    val kind = capabilities?.deviceClass ?: moduleName?.let(::deviceClassOf)
    return "${kind?.label ?: "WiZ"} ${mac.takeLast(6).uppercase()}"
}

/**
 * Light state as reported by `getPilot`.
 *
 * @property dimming brightness in percent, null for devices that don't dim (e.g. sockets)
 * @property temp white colour temperature in Kelvin, null when the light isn't in white
 *   mode (e.g. showing an RGB colour or a scene) or doesn't support it
 * @property color current colour, null when the light isn't showing one
 * @property scene running scene's `sceneId` (see [SCENE_NAMES]), null when none is
 * @property speed effect speed, [MIN_SPEED]–[MAX_SPEED], null if not reported
 */
data class WizPilot(
    val on: Boolean,
    val dimming: Int? = null,
    val temp: Int? = null,
    val color: HueSat? = null,
    val scene: Int? = null,
    val speed: Int? = null,
)

/** Lowest brightness most lights accept; pywizlight uses the same fallback when the model doesn't report `minDimLevel`. */
const val MIN_DIMMING = 10
const val MAX_DIMMING = 100

/** Colour temperature limits pywizlight clamps to when the device's own range is unknown. */
const val MIN_KELVIN = 1000
const val MAX_KELVIN = 10000
