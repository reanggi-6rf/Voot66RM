package com.example.engine.server

import android.content.Context
import android.net.ConnectivityManager
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ServerRequestLog(
    val timestamp: String,
    val clientIp: String,
    val method: String,
    val path: String,
    val statusCode: Int
)

data class MiniServerState(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val localIp: String = "0.0.0.0",
    val serveDir: String = "",
    val logs: List<ServerRequestLog> = emptyList(),
    val error: String? = null
)

class MiniHttpServer(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null

    private val _state = MutableStateFlow(MiniServerState())
    val state: StateFlow<MiniServerState> = _state.asStateFlow()

    fun getLocalIpv4(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeIp = cm?.getLinkProperties(cm.activeNetwork)?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
            ?.address?.hostAddress
        if (!activeIp.isNullOrBlank()) return activeIp

        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull() ?: "127.0.0.1"
    }

    fun start(port: Int, serveDir: File) {
        if (_state.value.isRunning) return
        if (!serveDir.exists()) serveDir.mkdirs()

        scope.launch {
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                val ip = getLocalIpv4()
                _state.value = MiniServerState(
                    isRunning = true,
                    port = port,
                    localIp = ip,
                    serveDir = serveDir.absolutePath,
                    logs = emptyList(),
                    error = null
                )
                repository.logInfo("MiniServer", "HTTP server listening on http://$ip:$port serving ${serveDir.absolutePath}")

                while (!socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    scope.launch { handleClient(client, serveDir) }
                }
            } catch (e: Exception) {
                repository.logError("MiniServer", "Server failed on port $port", e)
                _state.update {
                    it.copy(isRunning = false, error = "${e.javaClass.simpleName}: ${e.message}")
                }
            } finally {
                _state.update { it.copy(isRunning = false) }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.update { it.copy(isRunning = false) }
        repository.logInfo("MiniServer", "HTTP server stopped")
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    private fun handleClient(socket: Socket, serveDir: File) {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
        var method = "GET"
        var rawPath = "/"
        var status = 200

        try {
            socket.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            method = parts.getOrNull(0) ?: "GET"
            rawPath = parts.getOrNull(1) ?: "/"

            // Drain headers
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }

            val cleanPath = URLDecoder.decode(rawPath.substringBefore("?"), "UTF-8")
                .trimStart('/')
            val canonicalRoot = serveDir.canonicalPath
            val requested = if (cleanPath.isEmpty()) File(serveDir, "index.html") else File(serveDir, cleanPath)
            val safe = requested.canonicalPath == canonicalRoot ||
                requested.canonicalPath.startsWith(canonicalRoot + File.separator)

            val out = socket.getOutputStream()
            when {
                !safe -> {
                    status = 403
                    writeResponse(out, 403, "Forbidden", "text/plain; charset=utf-8", "403 Forbidden".toByteArray())
                }
                requested.exists() && requested.isDirectory -> {
                    val idx = File(requested, "index.html")
                    if (idx.exists() && idx.isFile) {
                        status = 200
                        writeResponse(out, 200, "OK", mimeTypeFor(idx.name), idx.readBytes())
                    } else {
                        val html = buildDirectoryListingHtml(requested, cleanPath)
                        status = 200
                        writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray())
                    }
                }
                requested.exists() && requested.isFile -> {
                    status = 200
                    writeResponse(out, 200, "OK", mimeTypeFor(requested.name), requested.readBytes())
                }
                else -> {
                    status = 404
                    val body = "404 Not Found: /$cleanPath".toByteArray()
                    writeResponse(out, 404, "Not Found", "text/plain; charset=utf-8", body)
                }
            }
        } catch (e: Exception) {
            status = 500
            repository.logWarn("MiniServer", "Client handler error: ${e.message}")
        } finally {
            runCatching { socket.close() }
            val entry = ServerRequestLog(sdf.format(Date()), clientIp, method, rawPath, status)
            _state.update { it.copy(logs = (listOf(entry) + it.logs).take(100)) }
        }
    }

    private fun writeResponse(out: OutputStream, code: Int, reason: String, contentType: String, body: ByteArray) {
        val header = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            append("Server: HackerToolkit-Android\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(body)
        out.flush()
    }

    private fun buildDirectoryListingHtml(dir: File, relative: String): String {
        val items = dir.listFiles().orEmpty().sortedBy { it.name.lowercase() }
        return buildString {
            append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>Index of /$relative</title>")
            append("<style>body{background:#080C12;color:#E2E8F0;font-family:monospace;padding:24px;}a{color:#00E5FF;display:block;padding:6px 0;}</style></head><body>")
            append("<h2>Index of /$relative</h2>")
            if (relative.isNotEmpty()) append("<a href='../'>.. (parent)</a>")
            items.forEach { f ->
                val suffix = if (f.isDirectory) "/" else ""
                val href = if (relative.isEmpty()) "/${f.name}$suffix" else "/$relative/${f.name}$suffix"
                append("<a href='$href'>${f.name}$suffix (${if (f.isDirectory) "dir" else "${f.length()} B"})</a>")
            }
            append("</body></html>")
        }
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "js" -> "application/javascript; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "txt", "log", "md", "py", "kt", "sh" -> "text/plain; charset=utf-8"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }
}
