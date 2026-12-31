package com.example.engine.security

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class PortScanEntry(
    val port: Int,
    val serviceName: String,
    val isOpen: Boolean,
    val latencyMs: Long,
    val stateLabel: String = if (isOpen) "TERBUKA" else "TERTUTUP",
    val banner: String? = null
)

data class PortScanProgress(
    val targetHost: String,
    val resolvedIp: String,
    val scannedCount: Int,
    val totalCount: Int,
    val openPorts: List<PortScanEntry>,
    val allResults: List<PortScanEntry> = emptyList(),
    val isFinished: Boolean,
    val wasCancelled: Boolean = false,
    val durationMs: Long,
    val error: String? = null
) {
    val closedCount: Int get() = allResults.count { !it.isOpen }

    fun toMarkdownReport(): String = buildString {
        appendLine("## Pemeriksaan Port TCP (Authorized): $targetHost ($resolvedIp)")
        appendLine("- **Port Diperiksa**: $scannedCount / $totalCount${if (wasCancelled) " (dihentikan pengguna)" else ""}")
        appendLine("- **Terbuka**: ${openPorts.size} | **Tertutup/Filtered**: $closedCount")
        appendLine("- **Durasi**: ${durationMs}ms")
        appendLine()
        if (allResults.isEmpty()) {
            appendLine("Tidak ada hasil port.")
        } else {
            appendLine("| Port | Status | Layanan | Latency | Banner |")
            appendLine("|------|--------|---------|---------|--------|")
            allResults.sortedBy { it.port }.forEach { p ->
                val bannerSafe = p.banner?.replace("\n", " ")?.take(48) ?: "-"
                appendLine("| ${p.port}/tcp | ${p.stateLabel} | ${p.serviceName} | ${p.latencyMs}ms | $bannerSafe |")
            }
        }
    }
}

class PortCheckerEngine(private val repository: ToolkitRepository) {

    companion object {
        val COMMON_PORTS = listOf(
            21, 22, 23, 25, 53, 80, 110, 111, 135, 139, 143, 443, 445,
            465, 587, 993, 995, 1433, 1883, 3306, 3389, 5432, 5900, 6379, 8080, 8443
        )

        private val SERVICE_NAMES = mapOf(
            21 to "FTP",
            22 to "SSH",
            23 to "Telnet",
            25 to "SMTP",
            53 to "DNS",
            80 to "HTTP",
            110 to "POP3",
            111 to "RPCBind",
            135 to "MSRPC",
            139 to "NetBIOS",
            143 to "IMAP",
            443 to "HTTPS",
            445 to "SMB",
            465 to "SMTPS",
            587 to "SMTP Submission",
            993 to "IMAPS",
            995 to "POP3S",
            1433 to "MSSQL",
            1883 to "MQTT",
            3306 to "MySQL",
            3389 to "RDP",
            5432 to "PostgreSQL",
            5555 to "ADB/Debug",
            5900 to "VNC",
            6379 to "Redis",
            8000 to "HTTP-Alt",
            8080 to "HTTP-Proxy",
            8443 to "HTTPS-Alt",
            9000 to "AppServer"
        )

        fun parsePortSpec(spec: String): List<Int> {
            val cleaned = spec.trim()
            if (cleaned.isEmpty() || cleaned.equals("common", ignoreCase = true)) {
                return COMMON_PORTS
            }
            val result = linkedSetOf<Int>()
            cleaned.split(",").forEach { token ->
                val part = token.trim()
                if (part.contains("-")) {
                    val bounds = part.split("-")
                    if (bounds.size == 2) {
                        val start = bounds[0].trim().toIntOrNull()
                        val end = bounds[1].trim().toIntOrNull()
                        if (start != null && end != null && start in 1..65535 && end in start..65535) {
                            for (p in start..end) {
                                result += p
                                if (result.size >= 256) break
                            }
                        }
                    }
                } else {
                    part.toIntOrNull()?.takeIf { it in 1..65535 }?.let { result += it }
                }
            }
            return result.take(256)
        }

        fun serviceNameFor(port: Int): String = SERVICE_NAMES[port] ?: "TCP-$port"
    }

    fun scanPorts(
        targetHost: String,
        ports: List<Int>,
        timeoutMs: Int
    ): Flow<PortScanProgress> = flow {
        val startMs = System.currentTimeMillis()
        val host = targetHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")

        if (host.isBlank() || ports.isEmpty()) {
            emit(
                PortScanProgress(
                    targetHost = targetHost,
                    resolvedIp = "",
                    scannedCount = 0,
                    totalCount = ports.size,
                    openPorts = emptyList(),
                    allResults = emptyList(),
                    isFinished = true,
                    durationMs = 0,
                    error = "Target host atau daftar port tidak valid."
                )
            )
            return@flow
        }

        val resolvedIp = runCatching {
            InetAddress.getByName(host).hostAddress ?: host
        }.getOrElse { err ->
            repository.logError("PortChecker", "DNS resolution failed for $host", err)
            emit(
                PortScanProgress(
                    targetHost = host,
                    resolvedIp = "Unresolved",
                    scannedCount = 0,
                    totalCount = ports.size,
                    openPorts = emptyList(),
                    allResults = emptyList(),
                    isFinished = true,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = "Gagal resolve host '$host': ${err.message}"
                )
            )
            return@flow
        }

        val openList = mutableListOf<PortScanEntry>()
        val allList = mutableListOf<PortScanEntry>()
        var scanned = 0
        val semaphore = Semaphore(24)

        emit(
            PortScanProgress(
                targetHost = host,
                resolvedIp = resolvedIp,
                scannedCount = 0,
                totalCount = ports.size,
                openPorts = emptyList(),
                allResults = emptyList(),
                isFinished = false,
                durationMs = 0
            )
        )

        try {
            ports.chunked(12).forEach { batch ->
                currentCoroutineContext().ensureActive()
                val results = coroutineScope {
                    batch.map { port ->
                        async(Dispatchers.IO) {
                            currentCoroutineContext().ensureActive()
                            semaphore.withPermit {
                                probeTcpPort(resolvedIp, port, timeoutMs)
                            }
                        }
                    }.awaitAll()
                }
                scanned += batch.size
                allList += results
                results.filter { it.isOpen }.forEach { openList += it }

                emit(
                    PortScanProgress(
                        targetHost = host,
                        resolvedIp = resolvedIp,
                        scannedCount = scanned,
                        totalCount = ports.size,
                        openPorts = openList.sortedBy { it.port },
                        allResults = allList.sortedBy { it.port },
                        isFinished = scanned >= ports.size,
                        durationMs = System.currentTimeMillis() - startMs
                    )
                )
            }

            repository.logInfo(
                "PortChecker",
                "Scanned $host ($resolvedIp): ${openList.size}/${ports.size} open in ${System.currentTimeMillis() - startMs}ms"
            )
        } catch (ce: CancellationException) {
            emit(
                PortScanProgress(
                    targetHost = host,
                    resolvedIp = resolvedIp,
                    scannedCount = scanned,
                    totalCount = ports.size,
                    openPorts = openList.sortedBy { it.port },
                    allResults = allList.sortedBy { it.port },
                    isFinished = true,
                    wasCancelled = true,
                    durationMs = System.currentTimeMillis() - startMs
                )
            )
            throw ce
        }
    }.flowOn(Dispatchers.IO)

    private fun probeTcpPort(ip: String, port: Int, timeoutMs: Int): PortScanEntry {
        val t0 = System.currentTimeMillis()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                val latency = System.currentTimeMillis() - t0
                val banner = runCatching {
                    socket.soTimeout = 280
                    val buf = ByteArray(128)
                    val read = socket.getInputStream().read(buf)
                    if (read > 0) {
                        String(buf, 0, read, Charsets.UTF_8)
                            .replace(Regex("[\\x00-\\x1F\\x7F]"), " ")
                            .trim()
                            .takeIf { it.isNotEmpty() }
                    } else null
                }.getOrNull()

                PortScanEntry(
                    port = port,
                    serviceName = serviceNameFor(port),
                    isOpen = true,
                    latencyMs = latency,
                    stateLabel = "TERBUKA",
                    banner = banner
                )
            }
        } catch (e: java.net.SocketTimeoutException) {
            PortScanEntry(
                port = port,
                serviceName = serviceNameFor(port),
                isOpen = false,
                latencyMs = System.currentTimeMillis() - t0,
                stateLabel = "FILTERED"
            )
        } catch (_: Exception) {
            PortScanEntry(
                port = port,
                serviceName = serviceNameFor(port),
                isOpen = false,
                latencyMs = System.currentTimeMillis() - t0,
                stateLabel = "TERTUTUP"
            )
        }
    }
}
