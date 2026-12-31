package com.example.engine.server

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SocketMessage(
    val direction: String, // SENT, RECV, SYS, ERR
    val text: String,
    val timestamp: String
)

data class SocketChatState(
    val isConnected: Boolean = false,
    val host: String = "",
    val port: Int = 8080,
    val messages: List<SocketMessage> = emptyList(),
    val error: String? = null
)

class SocketChatClient(private val repository: ToolkitRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: Socket? = null
    private var writer: BufferedWriter? = null

    private val _state = MutableStateFlow(SocketChatState())
    val state: StateFlow<SocketChatState> = _state.asStateFlow()

    private fun now(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    fun connectTcp(host: String, port: Int) {
        disconnect()
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) {
            append("ERR", "Host atau port tidak valid.")
            return
        }
        scope.launch {
            try {
                append("SYS", "Menghubungkan TCP ke $cleanHost:$port ...")
                val sock = Socket()
                sock.connect(InetSocketAddress(cleanHost, port), 5000)
                socket = sock
                writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                _state.update {
                    it.copy(isConnected = true, host = cleanHost, port = port, error = null)
                }
                append("SYS", "Terhubung ke $cleanHost:$port")

                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    append("RECV", line)
                }
                append("SYS", "Koneksi ditutup oleh server.")
            } catch (e: Exception) {
                repository.logError("SocketChat", "TCP error $cleanHost:$port", e)
                append("ERR", "${e.javaClass.simpleName}: ${e.message}")
                _state.update { it.copy(error = e.message) }
            } finally {
                runCatching { socket?.close() }
                socket = null
                writer = null
                _state.update { it.copy(isConnected = false) }
            }
        }
    }

    fun sendTcpMessage(message: String) {
        val w = writer
        if (w == null || !_state.value.isConnected) {
            append("ERR", "Belum terhubung ke server TCP.")
            return
        }
        scope.launch {
            try {
                w.write(message)
                w.newLine()
                w.flush()
                append("SENT", message)
            } catch (e: Exception) {
                append("ERR", "Kirim gagal: ${e.message}")
            }
        }
    }

    suspend fun sendHttpMessage(urlStr: String, method: String, payload: String): Unit = withContext(Dispatchers.IO) {
        try {
            val normalized = if (urlStr.startsWith("http://") || urlStr.startsWith("https://")) urlStr else "http://$urlStr"
            append("SENT", "HTTP $method $normalized ${if (payload.isNotBlank()) "-> $payload" else ""}")
            val conn = (URL(normalized).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 6000
                readTimeout = 6000
                if (method == "POST" && payload.isNotEmpty()) {
                    doOutput = true
                    setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                    outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty().take(1500)
            append("RECV", "HTTP $code:\n$body")
            conn.disconnect()
        } catch (e: Exception) {
            repository.logError("SocketChat", "HTTP message failed", e)
            append("ERR", "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    fun disconnect() {
        runCatching { socket?.close() }
        socket = null
        writer = null
        _state.update { it.copy(isConnected = false) }
    }

    fun clearMessages() {
        _state.update { it.copy(messages = emptyList()) }
    }

    private fun append(dir: String, text: String) {
        _state.update {
            it.copy(messages = (it.messages + SocketMessage(dir, text, now())).takeLast(200))
        }
    }
}
