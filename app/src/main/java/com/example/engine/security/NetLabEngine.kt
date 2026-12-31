package com.example.engine.security

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class PingResult(
    val host: String,
    val output: String,
    val exitCode: Int,
    val methodUsed: String,
    val latencyMs: Long
)

data class HttpClientResponse(
    val method: String,
    val url: String,
    val statusCode: Int,
    val statusMessage: String,
    val latencyMs: Long,
    val headers: Map<String, String>,
    val body: String,
    val error: String? = null
)

data class DownloadResult(
    val url: String,
    val savedFile: File,
    val bytesDownloaded: Long,
    val contentType: String?,
    val durationMs: Long
)

class NetLabEngine(private val repository: ToolkitRepository) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun runPing(rawHost: String, count: Int = 4): PingResult = withContext(Dispatchers.IO) {
        val host = rawHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
        val t0 = System.currentTimeMillis()
        if (host.isBlank() || host.any { it.isWhitespace() || it in ";|&$`" }) {
            return@withContext PingResult(host, "Host tidak valid.", 1, "Validation", 0)
        }

        // Try native Android /system/bin/ping first
        val native = runCatching {
            val pb = ProcessBuilder("/system/bin/ping", "-c", count.coerceIn(1, 10).toString(), "-W", "2", host)
                .redirectErrorStream(true)
            val proc = pb.start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val code = proc.waitFor()
            Triple(out, code, "/system/bin/ping")
        }.getOrNull()

        if (native != null && native.first.isNotBlank()) {
            val elapsed = System.currentTimeMillis() - t0
            repository.logInfo("NetLab", "ping $host exit=${native.second}")
            return@withContext PingResult(host, native.first.trim(), native.second, native.third, elapsed)
        }

        // Fallback to real InetAddress.isReachable probes
        val lines = mutableListOf<String>()
        var reachableCount = 0
        runCatching {
            val addr = InetAddress.getByName(host)
            lines += "Resolved: $host -> ${addr.hostAddress} (via InetAddress.isReachable)"
            repeat(count.coerceIn(1, 6)) { i ->
                val p0 = System.currentTimeMillis()
                val ok = addr.isReachable(2000)
                val dt = System.currentTimeMillis() - p0
                if (ok) reachableCount++
                lines += "seq=${i + 1}: ${if (ok) "reachable" else "timeout"} time=${dt}ms"
            }
        }.onFailure {
            lines += "Error: ${it.javaClass.simpleName}: ${it.message}"
        }
        PingResult(
            host = host,
            output = lines.joinToString("\n"),
            exitCode = if (reachableCount > 0) 0 else 1,
            methodUsed = "InetAddress.isReachable",
            latencyMs = System.currentTimeMillis() - t0
        )
    }

    suspend fun fetchPublicIp(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.ipify.org?format=text")
                .header("User-Agent", "HackerToolkit/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                val ip = resp.body?.string()?.trim().orEmpty()
                require(ip.isNotEmpty()) { "Respon kosong dari api.ipify.org" }
                repository.logInfo("NetLab", "Public IP fetched: $ip")
                ip
            }
        }.onFailure {
            repository.logError("NetLab", "Failed fetching public IP", it)
        }
    }

    suspend fun sendHttpRequest(
        rawUrl: String,
        method: String,
        headersRaw: String,
        bodyText: String
    ): HttpClientResponse = withContext(Dispatchers.IO) {
        val url = rawUrl.trim().let {
            if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
        }
        val t0 = System.currentTimeMillis()
        try {
            val builder = Request.Builder().url(url)
            var contentType = "application/json; charset=utf-8"

            headersRaw.lines().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val k = line.substring(0, idx).trim()
                    val v = line.substring(idx + 1).trim()
                    if (k.equals("Content-Type", ignoreCase = true)) contentType = v
                    if (k.isNotEmpty()) builder.header(k, v)
                }
            }

            when (method.uppercase()) {
                "POST", "PUT", "PATCH" -> {
                    val body = bodyText.toRequestBody(contentType.toMediaTypeOrNull())
                    builder.method(method.uppercase(), body)
                }
                "DELETE" -> {
                    if (bodyText.isNotBlank()) {
                        builder.delete(bodyText.toRequestBody(contentType.toMediaTypeOrNull()))
                    } else builder.delete()
                }
                "HEAD" -> builder.head()
                else -> builder.get()
            }

            client.newCall(builder.build()).execute().use { resp ->
                val latency = System.currentTimeMillis() - t0
                val headerMap = linkedMapOf<String, String>()
                resp.headers.names().forEach { name ->
                    headerMap[name] = resp.headers.values(name).joinToString(", ")
                }
                val respBody = resp.body?.string().orEmpty().take(50_000)
                HttpClientResponse(
                    method = method.uppercase(),
                    url = resp.request.url.toString(),
                    statusCode = resp.code,
                    statusMessage = resp.message,
                    latencyMs = latency,
                    headers = headerMap,
                    body = respBody
                )
            }
        } catch (e: Exception) {
            repository.logError("NetLab", "HTTP $method $url failed", e)
            HttpClientResponse(
                method = method.uppercase(),
                url = url,
                statusCode = 0,
                statusMessage = e.javaClass.simpleName,
                latencyMs = System.currentTimeMillis() - t0,
                headers = emptyMap(),
                body = "",
                error = e.message ?: "Request failed"
            )
        }
    }

    suspend fun downloadFile(rawUrl: String, targetDir: File): Result<DownloadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = rawUrl.trim().let {
                if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
            }
            if (!targetDir.exists()) targetDir.mkdirs()
            val t0 = System.currentTimeMillis()
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download gagal: HTTP ${resp.code} ${resp.message}")
                val body = resp.body ?: error("Body respon kosong")
                val fileName = url.substringBefore("?").substringAfterLast('/')
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .ifBlank { "download_${System.currentTimeMillis()}.bin" }
                val dest = File(targetDir, fileName)
                var total = 0L
                body.byteStream().use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            total += n
                        }
                    }
                }
                val dt = System.currentTimeMillis() - t0
                repository.logInfo("NetLab", "Downloaded $fileName ($total B) in ${dt}ms")
                DownloadResult(url, dest, total, resp.header("Content-Type"), dt)
            }
        }.onFailure {
            repository.logError("NetLab", "Download failed for $rawUrl", it)
        }
    }
}
