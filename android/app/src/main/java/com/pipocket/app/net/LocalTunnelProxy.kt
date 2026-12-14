package com.pipocket.app.net

import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class TunnelHttpResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
)

/**
 * Localhost loopback HTTP proxy (127.0.0.1:<ephemeral>) that allows Android WebView
 * to preview host machine localhost web demos over the existing E2EE Relay channel.
 */
class LocalTunnelProxy(
    private val sendTunnelRequest: (JsonObject) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<TunnelHttpResponse>>()
    private var serverSocket: ServerSocket? = null
    @Volatile private var targetRemotePort: Int = 5173

    val localPort: Int
        get() = serverSocket?.localPort ?: 0

    fun start(remotePort: Int): String {
        targetRemotePort = remotePort
        if (serverSocket == null || serverSocket?.isClosed == true) {
            val ss = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            scope.launch {
                while (!ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        }
        return "http://127.0.0.1:${localPort}/"
    }

    fun onTunnelResponse(tunnelId: String, response: TunnelHttpResponse) {
        pending.remove(tunnelId)?.complete(response)
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1]

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }

            val tunnelId = UUID.randomUUID().toString()
            val deferred = CompletableDeferred<TunnelHttpResponse>()
            pending[tunnelId] = deferred

            sendTunnelRequest(
                buildJsonObject {
                    put("id", "tun-$tunnelId")
                    put("type", "http_tunnel_request")
                    put("tunnelId", tunnelId)
                    put("port", targetRemotePort)
                    put("method", method)
                    put("path", path)
                    put("headers", buildJsonObject {
                        headers.forEach { (k, v) -> put(k, v) }
                    })
                },
            )

            val resp = withTimeoutOrNull(12_000L) { deferred.await() }
            pending.remove(tunnelId)

            val out = s.getOutputStream()
            if (resp == null) {
                val errBody = "Gateway Timeout (E2EE Tunnel)".toByteArray()
                out.write("HTTP/1.1 504 Gateway Timeout\r\nContent-Length: ${errBody.size}\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(errBody)
            } else {
                val contentType = resp.headers["content-type"] ?: "text/html; charset=utf-8"
                val headerText = buildString {
                    append("HTTP/1.1 ${resp.status} OK\r\n")
                    append("Content-Type: $contentType\r\n")
                    append("Content-Length: ${resp.body.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(headerText.toByteArray())
                out.write(resp.body)
            }
            out.flush()
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }
}
