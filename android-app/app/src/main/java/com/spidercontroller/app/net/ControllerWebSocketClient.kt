package com.spidercontroller.app.net

import com.spidercontroller.app.model.ControllerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Off-UI-thread WebSocket client built on OkHttp.
 *
 * - Authenticates with the PC receiver's PIN (or cached session token for quick reconnect).
 * - Sends compact controller_state JSON updates at up to 60 Hz when input changes,
 *   plus periodic resync packets when controls are held and heartbeats every 400 ms.
 * - Sends a neutral state before graceful disconnect so no keys stay stuck on Windows.
 */
class ControllerWebSocketClient(
    private val onPaired: (token: String, backend: String, profileName: String, targetHz: Int) -> Unit,
    private val onPairRejected: (reason: String) -> Unit,
    private val onConnectionLost: (reason: String) -> Unit,
    private val onConnectingState: (message: String) -> Unit,
    private val onLatencyUpdate: (latencyMs: Long) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // WebSocket stays open indefinitely
        .retryOnConnectionFailure(false)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var senderJob: Job? = null
    private var heartbeatJob: Job? = null

    private val isPaired = AtomicBoolean(false)
    private val isClosingManually = AtomicBoolean(false)
    private val sequence = AtomicLong(1L)
    private val latestState = AtomicReference(ControllerState.NEUTRAL)
    private val pendingHeartbeatSentAt = AtomicLong(0L)

    @Volatile
    private var lastSentState: ControllerState? = null

    @Volatile
    private var targetHz: Int = 60

    fun updateState(state: ControllerState) {
        latestState.set(state)
    }

    fun connect(
        host: String,
        port: Int,
        pin: String,
        deviceName: String,
        sessionToken: String? = null
    ) {
        disconnect(sendNeutral = false, notifyLost = false)
        isClosingManually.set(false)
        isPaired.set(false)
        lastSentState = null
        sequence.set(1L)

        val cleanHost = host.trim()
        val url = "ws://$cleanHost:$port"
        onConnectingState("Connecting to $cleanHost:$port...")

        val request = try {
            Request.Builder().url(url).build()
        } catch (e: IllegalArgumentException) {
            onPairRejected("Invalid IP or port: ${e.message}")
            return
        }

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onConnectingState("Authenticating with PC receiver...")
                val pairJson = JSONObject().apply {
                    put("type", "pair")
                    put("device_name", deviceName)
                    if (!sessionToken.isNullOrBlank() && pin.isBlank()) {
                        put("token", sessionToken)
                    } else {
                        put("pin", pin.trim())
                    }
                }.toString()
                webSocket.send(pairJson)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                stopLoops()
                val wasPaired = isPaired.getAndSet(false)
                if (!isClosingManually.get()) {
                    val detail = reason.ifBlank { "PC receiver closed connection (code $code)." }
                    if (wasPaired) onConnectionLost(detail) else onPairRejected(detail)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                stopLoops()
                isPaired.set(false)
                if (!isClosingManually.get()) {
                    val msg = t.message ?: "Unable to reach PC receiver. Check Wi-Fi and firewall."
                    onConnectionLost("Connection failed: $msg")
                }
            }
        })
    }

    private fun handleServerMessage(text: String) {
        val json = try {
            JSONObject(text)
        } catch (_: Exception) {
            return
        }

        when (json.optString("type")) {
            "pair_result" -> {
                val success = json.optBoolean("success", false)
                if (success) {
                    val token = json.optString("token", "")
                    val backend = json.optString("backend", "keyboard_mouse")
                    val profileName = json.optString("profile_name", "")
                    targetHz = json.optInt("target_hz", 60).coerceIn(15, 120)
                    isPaired.set(true)
                    startLoops()
                    onPaired(token, backend, profileName, targetHz)
                } else {
                    val msg = json.optString("message", "Pairing rejected.")
                    isClosingManually.set(true)
                    webSocket?.close(1000, "Pair rejected")
                    webSocket = null
                    onPairRejected(msg)
                }
            }

            "heartbeat_ack" -> {
                val sentAt = pendingHeartbeatSentAt.getAndSet(0L)
                if (sentAt > 0L) {
                    val rtt = (System.currentTimeMillis() - sentAt).coerceAtLeast(0L)
                    onLatencyUpdate(rtt)
                }
            }

            "error" -> {
                if (json.optString("code") == "unauthorized") {
                    isPaired.set(false)
                    stopLoops()
                    onPairRejected(json.optString("message", "Session unauthorized."))
                }
            }
        }
    }

    private fun startLoops() {
        stopLoops()

        senderJob = scope.launch {
            val intervalMs = (1000L / targetHz).coerceAtLeast(8L)
            var lastForcedSendMs = 0L

            while (isActive && isPaired.get()) {
                val ws = webSocket ?: break
                val current = latestState.get()
                val now = System.currentTimeMillis()
                val changed = current != lastSentState
                val keepAliveHeld = !current.isNeutral() && (now - lastForcedSendMs) >= 250L

                if (changed || keepAliveHeld) {
                    val seq = sequence.getAndIncrement()
                    ws.send(current.toJson(seq, now))
                    lastSentState = current
                    lastForcedSendMs = now
                }
                delay(intervalMs)
            }
        }

        heartbeatJob = scope.launch {
            while (isActive && isPaired.get()) {
                val ws = webSocket ?: break
                val now = System.currentTimeMillis()
                pendingHeartbeatSentAt.set(now)
                val hb = JSONObject().apply {
                    put("type", "heartbeat")
                    put("timestamp", now)
                }.toString()
                ws.send(hb)
                delay(400L)
            }
        }
    }

    private fun stopLoops() {
        senderJob?.cancel()
        senderJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    fun disconnect(sendNeutral: Boolean = true, notifyLost: Boolean = false) {
        isClosingManually.set(!notifyLost)
        val ws = webSocket
        val wasPaired = isPaired.getAndSet(false)
        stopLoops()

        if (ws != null) {
            if (sendNeutral && wasPaired) {
                try {
                    val now = System.currentTimeMillis()
                    ws.send(ControllerState.NEUTRAL.toJson(sequence.getAndIncrement(), now))
                    ws.send(JSONObject().put("type", "disconnect").toString())
                } catch (_: Exception) {
                }
            }
            ws.close(1000, "User disconnected")
        }
        webSocket = null
        lastSentState = null
        latestState.set(ControllerState.NEUTRAL)
    }

    fun shutdown() {
        disconnect(sendNeutral = true, notifyLost = false)
        client.dispatcher.executorService.shutdown()
    }
}
