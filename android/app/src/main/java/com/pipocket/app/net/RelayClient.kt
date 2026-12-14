package com.pipocket.app.net

import com.pipocket.app.crypto.E2eeCrypto
import com.pipocket.app.crypto.EncryptedEnvelope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class PairedHostConfig(
    val hostId: String,
    val hostName: String,
    val relayUrl: String,
    val roomToken: String,
    val peerId: String,
    val localPublicKeySpkiBase64: String,
    val aesKey: ByteArray,
)

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Single-flight WebSocket Relay client with exponential backoff & seq catchup.
 */
class RelayClient {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val connectingGuard = AtomicBoolean(false)
    private var activeSocket: WebSocket? = null
    private var currentHost: PairedHostConfig? = null
    private var backoffMs = 1500L

    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    val state = _state.asStateFlow()

    private val _latestSeq = MutableStateFlow(0L)
    val latestSeq = _latestSeq.asStateFlow()

    private val _incoming = MutableSharedFlow<JsonObject>(extraBufferCapacity = 256)
    val incoming = _incoming.asSharedFlow()

    fun connect(host: PairedHostConfig) {
        currentHost = host
        if (!connectingGuard.compareAndSet(false, true)) return
        _state.value = ConnectionState.CONNECTING
        activeSocket?.close(1000, "Switching host")

        val req = Request.Builder().url(host.relayUrl).build()
        activeSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                backoffMs = 1500L
                val reg = buildJsonObject {
                    put("type", "register")
                    put("role", "client")
                    put("hostId", host.hostId)
                    put("peerId", host.peerId)
                    put("roomToken", host.roomToken)
                    put("publicKeySpkiBase64", host.localPublicKeySpkiBase64)
                }
                webSocket.send(reg.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val obj = json.parseToJsonElement(text).jsonObject
                    when (obj["type"]?.jsonPrimitive?.content) {
                        "registered" -> {
                            _state.value = ConnectionState.CONNECTED
                            connectingGuard.set(false)
                            // Request lossless catchup since lastSeq
                            sendEncrypted(buildJsonObject {
                                put("id", "sync-${System.currentTimeMillis()}")
                                put("type", "sync_since")
                                put("lastSeq", _latestSeq.value)
                            })
                        }
                        "forward" -> {
                            val envJson = obj["envelope"] ?: return
                            val env = json.decodeFromJsonElement(EncryptedEnvelope.serializer(), envJson)
                            if (env.seq > _latestSeq.value) {
                                _latestSeq.value = env.seq
                            }
                            val decrypted = E2eeCrypto.decryptJson(host.aesKey, env)
                            val payload = json.parseToJsonElement(decrypted).jsonObject
                            _incoming.tryEmit(payload)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handleDisconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleDisconnect()
            }
        })
    }

    private fun handleDisconnect() {
        _state.value = ConnectionState.DISCONNECTED
        connectingGuard.set(false)
        val host = currentHost ?: return
        val wait = backoffMs
        backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
        scope.launch {
            delay(wait)
            if (currentHost?.hostId == host.hostId && _state.value == ConnectionState.DISCONNECTED) {
                connect(host)
            }
        }
    }

    fun sendEncrypted(payload: JsonObject) {
        val host = currentHost ?: return
        val ws = activeSocket ?: return
        val env = E2eeCrypto.encryptJson(host.aesKey, payload.toString(), 0)
        val wire = buildJsonObject {
            put("type", "forward")
            put("hostId", host.hostId)
            put("fromPeerId", host.peerId)
            put("envelope", json.encodeToJsonElement(EncryptedEnvelope.serializer(), env))
        }
        ws.send(wire.toString())
    }

    fun disconnect() {
        currentHost = null
        activeSocket?.close(1000, "User disconnect")
        activeSocket = null
        _state.value = ConnectionState.DISCONNECTED
        connectingGuard.set(false)
    }
}
