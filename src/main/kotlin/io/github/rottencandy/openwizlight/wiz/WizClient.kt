package io.github.rottencandy.openwizlight.wiz

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/** The device answered a request with an `error` object instead of a `result`. */
class WizErrorException(ip: String, method: String, error: JSONObject) :
    IOException("$ip: $method failed: $error") {
    val code: Int = error.optInt("code")

    companion object {
        /** The firmware doesn't implement the method, e.g. `getModelConfig` before 1.22. */
        const val METHOD_NOT_FOUND = -32601

        /** Unsigned write to firmware that requires signing. */
        const val INVALID_PARAMS = -32602

        /** Bad signature, or a `sigTs` too far from the device's clock. */
        const val SECURITY_ERROR = -32605
    }
}

/** Request/response calls to a single WiZ device. */
object WizClient {

    private const val FIRST_SEND_INTERVAL_MS = 500L
    private const val MAX_BACKOFF_MS = 2000L
    private const val MAX_SENDS = 4

    /**
     * Sends `{"method": method, "params": params}` to the device and returns the reply's "result".
     * Resends with exponential backoff until a reply with the same method arrives, mirroring
     * pywizlight's `_send_udp_message_with_retry`. With a [signingKey] the request is signed
     * (see [signedMessage]); newer firmware rejects unsigned writes.
     *
     * @throws SocketTimeoutException if the device never answers
     * @throws WizErrorException if the device replies with an error
     */
    suspend fun request(
        ip: String,
        method: String,
        params: JSONObject = JSONObject(),
        signingKey: ByteArray? = null,
    ): JSONObject {
        val reply = requestReply(ip, method, params, signingKey)
        return reply.optJSONObject("result") ?: throw IOException("$ip: $method reply has no result")
    }

    /**
     * Like [request], but returns the whole reply instead of its "result", for callers that
     * need the envelope, e.g. to check [requiresSigning].
     */
    suspend fun requestReply(
        ip: String,
        method: String,
        params: JSONObject = JSONObject(),
        signingKey: ByteArray? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        val message = signingKey
            ?.let { signedMessage(method, params, it, System.currentTimeMillis() / 1000) }
            ?: plainMessage(method, params)
        val address = InetAddress.getByName(ip)
        val reply = DatagramSocket().use { socket ->
            backoffIntervals().firstNotNullOfOrNull { wait ->
                ensureActive()
                socket.sendJson(message, address)
                socket.receiveUntil(System.currentTimeMillis() + wait) { json, _ ->
                    json.takeIf { it.optString("method") == method }
                }
            } ?: throw SocketTimeoutException("$ip: no response to $method")
        }
        reply.optJSONObject("error")?.let { throw WizErrorException(ip, method, it) }
        reply
    }

    suspend fun getPilot(ip: String, signingKey: ByteArray? = null): WizPilot =
        parsePilot(request(ip, "getPilot", signingKey = signingKey))

    suspend fun setPower(ip: String, on: Boolean, signingKey: ByteArray? = null) {
        request(ip, "setPilot", JSONObject().put("state", on), signingKey)
    }

    /**
     * Sets brightness in percent, raised to at least [minDimming]; like pywizlight's `turn_on`,
     * this also switches the light on.
     */
    suspend fun setBrightness(
        ip: String,
        percent: Int,
        minDimming: Int = MIN_DIMMING,
        signingKey: ByteArray? = null,
    ) {
        val dimming = percent.coerceIn(minDimming, MAX_DIMMING)
        request(ip, "setPilot", JSONObject().put("state", true).put("dimming", dimming), signingKey)
    }

    /**
     * Sets the white colour temperature in Kelvin, switching the light on and out of any
     * colour or scene. [kelvin] is clamped to [range], defaulting to pywizlight's 1000–10000 K.
     */
    suspend fun setColorTemp(
        ip: String,
        kelvin: Int,
        range: KelvinRange = KelvinRange(MIN_KELVIN, MAX_KELVIN),
        signingKey: ByteArray? = null,
    ) {
        val temp = kelvin.coerceIn(range.min, range.max)
        request(ip, "setPilot", JSONObject().put("state", true).put("temp", temp), signingKey)
    }

    /**
     * Shows [color], switching the light on and out of white mode or any scene. Sent as r/g/b
     * plus warm white, as pywizlight's `hs2rgbcw` computes.
     */
    suspend fun setColor(ip: String, color: HueSat, signingKey: ByteArray? = null) {
        val (r, g, b, w) = hsToRgbCw(color)
        val params = JSONObject().put("state", true).put("r", r).put("g", g).put("b", b).put("w", w)
        request(ip, "setPilot", params, signingKey)
    }

    /** Starts the scene [sceneId] (see [SCENE_NAMES]), switching the light on. */
    suspend fun setScene(ip: String, sceneId: Int, signingKey: ByteArray? = null) {
        request(ip, "setPilot", JSONObject().put("state", true).put("sceneId", sceneId), signingKey)
    }

    /** Sets how fast the running scene changes, clamped to [MIN_SPEED]–[MAX_SPEED]. */
    suspend fun setSpeed(ip: String, speed: Int, signingKey: ByteArray? = null) {
        request(ip, "setPilot", JSONObject().put("speed", speed.coerceIn(MIN_SPEED, MAX_SPEED)), signingKey)
    }

    /** Restarts the device; it's unreachable until it reconnects to Wi-Fi. */
    suspend fun reboot(ip: String, signingKey: ByteArray? = null) {
        request(ip, "reboot", signingKey = signingKey)
    }

    /**
     * Detects what the device supports, given its `getSystemConfig` reply. Queries
     * `getModelConfig`, falling back to `getUserConfig` on firmware older than 1.22.
     * Returns null if the device can't be identified.
     */
    suspend fun getCapabilities(
        ip: String,
        systemConfig: JSONObject,
        signingKey: ByteArray? = null,
    ): WizCapabilities? {
        val modelConfig = requestOrNullIfUnsupported(ip, "getModelConfig", signingKey)
        val userConfig = if (modelConfig == null) request(ip, "getUserConfig", signingKey = signingKey) else null
        return detectCapabilities(systemConfig, modelConfig, userConfig)
    }

    /** Like [request], but returns null if the firmware doesn't implement [method]. */
    private suspend fun requestOrNullIfUnsupported(ip: String, method: String, signingKey: ByteArray?): JSONObject? =
        try {
            request(ip, method, signingKey = signingKey)
        } catch (e: WizErrorException) {
            if (e.code == WizErrorException.METHOD_NOT_FOUND) null else throw e
        }

    private fun backoffIntervals(): Sequence<Long> =
        generateSequence(FIRST_SEND_INTERVAL_MS) { minOf(it * 2, MAX_BACKOFF_MS) }.take(MAX_SENDS)
}

/** Parses light state from a `getPilot` result or `syncPilot` params, which share a format. */
internal fun parsePilot(result: JSONObject): WizPilot =
    WizPilot(
        on = result.optBoolean("state"),
        dimming = result.takeIf { it.has("dimming") }?.optInt("dimming"),
        temp = result.optInt("temp").takeIf { it > 0 },
        color = listOf("r", "g", "b").takeIf { keys -> keys.all(result::has) }?.let {
            rgbCwToHs(result.optInt("r"), result.optInt("g"), result.optInt("b"), result.optInt("w"))
        },
        // Like pywizlight, a Rhythm schedule takes precedence; sceneId 0 means no scene.
        scene = if (result.has("schdPsetId")) RHYTHM_SCENE_ID else result.optInt("sceneId").takeIf { it > 0 },
        speed = result.takeIf { it.has("speed") }?.optInt("speed"),
    )
