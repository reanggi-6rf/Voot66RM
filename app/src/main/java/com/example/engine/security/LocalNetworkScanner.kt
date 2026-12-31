package com.example.engine.security

import android.content.Context
import android.net.ConnectivityManager
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class DiscoveredHost(
    val ipAddress: String,
    val hostname: String,
    val isLocalDevice: Boolean,
    val isGateway: Boolean,
    val latencyMs: Long,
    val openPorts: List<Int>,
    val securityNote: String
)

data class LanScanProgress(
    val subnetCidr: String,
    val localIp: String,
    val gatewayIp: String?,
    val scannedHosts: Int,
    val totalHosts: Int,
    val discoveredHosts: List<DiscoveredHost>,
    val isFinished: Boolean,
    val durationMs: Long,
    val error: String? = null
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Authorized Local Network Scan ($subnetCidr)")
        appendLine("- **Local Device IP**: $localIp")
        appendLine("- **Gateway**: ${gatewayIp ?: "Unknown"}")
        appendLine("- **Hosts Probed**: $scannedHosts / $totalHosts")
        appendLine("- **Active Devices Found**: ${discoveredHosts.size}")
        appendLine("- **Duration**: ${durationMs}ms")
        appendLine()
        if (discoveredHosts.isNotEmpty()) {
            appendLine("| IP | Hostname | Open Ports | Note |")
            appendLine("|----|----------|------------|------|")
            discoveredHosts.forEach { h ->
                val portsStr = h.openPorts.joinToString(",").ifBlank { "ICMP/Echo" }
                appendLine("| ${h.ipAddress} | ${h.hostname} | $portsStr | ${h.securityNote} |")
            }
        }
    }
}

class LocalNetworkScanner(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    private val probePorts = listOf(80, 443, 22, 53, 8080, 445, 5555, 23)

    fun scanLocalSubnet(): Flow<LanScanProgress> = flow {
        val startMs = System.currentTimeMillis()
        val (localIp, gatewayIp) = resolveActiveIpv4AndGateway()

        if (localIp == null) {
            emit(
                LanScanProgress(
                    subnetCidr = "Unavailable",
                    localIp = "None",
                    gatewayIp = null,
                    scannedHosts = 0,
                    totalHosts = 0,
                    discoveredHosts = emptyList(),
                    isFinished = true,
                    durationMs = 0,
                    error = "No active IPv4 local network interface (Wi-Fi/Ethernet) detected."
                )
            )
            return@flow
        }

        val prefix = localIp.substringBeforeLast(".")
        val subnetCidr = "$prefix.0/24"
        val targets = (1..254).map { "$prefix.$it" }
        val discovered = mutableListOf<DiscoveredHost>()
        var scanned = 0
        val semaphore = Semaphore(32)

        emit(
            LanScanProgress(
                subnetCidr = subnetCidr,
                localIp = localIp,
                gatewayIp = gatewayIp,
                scannedHosts = 0,
                totalHosts = targets.size,
                discoveredHosts = emptyList(),
                isFinished = false,
                durationMs = 0
            )
        )

        targets.chunked(24).forEach { batch ->
            val found = coroutineScope {
                batch.map { ip ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            probeHost(ip, localIp, gatewayIp)
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            scanned += batch.size
            discovered += found

            emit(
                LanScanProgress(
                    subnetCidr = subnetCidr,
                    localIp = localIp,
                    gatewayIp = gatewayIp,
                    scannedHosts = scanned,
                    totalHosts = targets.size,
                    discoveredHosts = discovered.sortedBy { it.ipAddress.substringAfterLast(".").toIntOrNull() ?: 0 },
                    isFinished = scanned >= targets.size,
                    durationMs = System.currentTimeMillis() - startMs
                )
            )
        }

        repository.logInfo("LanScanner", "Completed LAN scan on $subnetCidr: ${discovered.size} live hosts")
    }.flowOn(Dispatchers.IO)

    private fun probeHost(ip: String, localIp: String, gatewayIp: String?): DiscoveredHost? {
        if (ip == localIp) {
            return DiscoveredHost(
                ipAddress = ip,
                hostname = "This Device (Local)",
                isLocalDevice = true,
                isGateway = false,
                latencyMs = 0,
                openPorts = emptyList(),
                securityNote = "Host running Hacker Toolkit"
            )
        }

        val t0 = System.currentTimeMillis()
        val reachable = runCatching { InetAddress.getByName(ip).isReachable(280) }.getOrDefault(false)
        val openPorts = mutableListOf<Int>()

        // Fast TCP connect probe on standard management/service ports
        for (port in probePorts) {
            val isOpen = runCatching {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(ip, port), 180)
                    true
                }
            }.getOrDefault(false)
            if (isOpen) openPorts += port
        }

        if (!reachable && openPorts.isEmpty()) return null

        val latency = (System.currentTimeMillis() - t0).coerceAtLeast(1)
        val hostName = runCatching {
            val name = InetAddress.getByName(ip).canonicalHostName
            if (name == ip) {
                if (ip == gatewayIp) "Gateway / Router" else "LAN Host"
            } else name
        }.getOrDefault(if (ip == gatewayIp) "Gateway / Router" else "LAN Host")

        val note = when {
            23 in openPorts -> "WARNING: Unencrypted Telnet (23) exposed"
            5555 in openPorts -> "WARNING: ADB over TCP (5555) exposed"
            80 in openPorts && 443 !in openPorts -> "Plaintext HTTP admin/service (80)"
            ip == gatewayIp -> "Network Gateway"
            openPorts.isNotEmpty() -> "Active TCP services (${openPorts.size})"
            else -> "Responded to reachability probe"
        }

        return DiscoveredHost(
            ipAddress = ip,
            hostname = hostName,
            isLocalDevice = false,
            isGateway = ip == gatewayIp,
            latencyMs = latency,
            openPorts = openPorts,
            securityNote = note
        )
    }

    private fun resolveActiveIpv4AndGateway(): Pair<String?, String?> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }
        val linkIp = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
            ?.address?.hostAddress
        val gwIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress

        if (linkIp != null) return linkIp to gwIp

        val fallbackIp = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull()
        return fallbackIp to gwIp
    }
}
