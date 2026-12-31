package com.example.engine.security

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class DiscoveredHost(
    val ipAddress: String,
    val hostname: String,
    val macAddress: String,
    val isLocalDevice: Boolean,
    val isGateway: Boolean,
    val latencyMs: Long,
    val discoveryMethod: String,
    val openPorts: List<Int>,
    val securityNote: String
)

data class LanScanProgress(
    val subnetCidr: String,
    val localIp: String,
    val gatewayIp: String?,
    val transportLabel: String,
    val scannedHosts: Int,
    val totalHosts: Int,
    val discoveredHosts: List<DiscoveredHost>,
    val isFinished: Boolean,
    val wasCancelled: Boolean = false,
    val durationMs: Long,
    val macAvailabilityNote: String = "",
    val error: String? = null
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Audit Jaringan Lokal (LAN) — $subnetCidr")
        appendLine("- **Transport**: $transportLabel")
        appendLine("- **IP Perangkat Ini**: $localIp")
        appendLine("- **Gateway / Router**: ${gatewayIp ?: "Tidak terdeteksi"}")
        appendLine("- **Host Diperiksa**: $scannedHosts / $totalHosts${if (wasCancelled) " (dihentikan pengguna)" else ""}")
        appendLine("- **Host Aktif Ditemukan**: ${discoveredHosts.size}")
        appendLine("- **Durasi**: ${durationMs}ms")
        if (macAvailabilityNote.isNotBlank()) {
            appendLine("- **Status MAC**: $macAvailabilityNote")
        }
        appendLine()
        if (discoveredHosts.isNotEmpty()) {
            appendLine("| IP | Hostname | MAC | Latency | Open Ports | Catatan |")
            appendLine("|----|----------|-----|---------|------------|---------|")
            discoveredHosts.forEach { h ->
                val portsStr = h.openPorts.joinToString(",").ifBlank { "-" }
                appendLine("| ${h.ipAddress} | ${h.hostname} | ${h.macAddress} | ${h.latencyMs}ms | $portsStr | ${h.securityNote} |")
            }
        }
    }
}

class LocalNetworkScanner(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    private val probePorts = listOf(80, 443, 22, 53, 8080, 445, 5555, 23)

    data class ActiveSubnetInfo(
        val localIp: String?,
        val prefixLength: Int,
        val gatewayIp: String?,
        val transportLabel: String,
        val subnetCidr: String,
        val hostTargets: List<String>
    )

    fun detectActiveSubnet(): ActiveSubnetInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Seluler (LAN scan terbatas)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Jaringan Lain"
        }

        val linkV4 = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }

        var localIp = linkV4?.address?.hostAddress
        var prefixLen = linkV4?.prefixLength ?: 24
        val gwIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress

        if (localIp == null) {
            val fallback = runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                    .flatMap { iface ->
                        iface.interfaceAddresses.mapNotNull { ia ->
                            val addr = ia.address
                            if (addr is Inet4Address && !addr.isLoopbackAddress) {
                                addr.hostAddress to ia.networkPrefixLength.toInt()
                            } else null
                        }
                    }
                    .firstOrNull()
            }.getOrNull()
            localIp = fallback?.first
            prefixLen = fallback?.second ?: 24
        }

        if (localIp == null) {
            return ActiveSubnetInfo(null, 24, null, transport, "Tidak tersedia", emptyList())
        }

        // Clamp scan range to at most /24 (254 hosts) so mobile scans never freeze on /16 or /8
        val effectivePrefix = prefixLen.coerceIn(24, 30)
        val targets = computeSubnetHosts(localIp, effectivePrefix)
        val networkAddr = computeNetworkAddress(localIp, effectivePrefix)
        val displayCidr = if (prefixLen < 24) {
            "$networkAddr/$effectivePrefix (subnet asli /$prefixLen dibatasi 254 host)"
        } else {
            "$networkAddr/$effectivePrefix"
        }

        return ActiveSubnetInfo(
            localIp = localIp,
            prefixLength = prefixLen,
            gatewayIp = gwIp,
            transportLabel = transport,
            subnetCidr = displayCidr,
            hostTargets = targets
        )
    }

    fun scanLocalSubnet(): Flow<LanScanProgress> = flow {
        val startMs = System.currentTimeMillis()
        val info = detectActiveSubnet()
        val localIp = info.localIp

        if (localIp == null || info.hostTargets.isEmpty()) {
            emit(
                LanScanProgress(
                    subnetCidr = info.subnetCidr,
                    localIp = "Tidak ada",
                    gatewayIp = null,
                    transportLabel = info.transportLabel,
                    scannedHosts = 0,
                    totalHosts = 0,
                    discoveredHosts = emptyList(),
                    isFinished = true,
                    durationMs = 0,
                    error = "Tidak ada antarmuka IPv4 Wi-Fi/Ethernet aktif yang terdeteksi. Hubungkan perangkat ke Wi-Fi Anda terlebih dahulu."
                )
            )
            return@flow
        }

        val arpTable = readArpTable()
        val macNote = if (arpTable.isNotEmpty()) {
            "Tabel ARP terbaca (${arpTable.size} entri)"
        } else {
            "MAC disembunyikan OS (Android 10+ membatasi /proc/net/arp tanpa root)"
        }
        val localMac = readLocalMacAddress(localIp)

        val discovered = mutableListOf<DiscoveredHost>()
        var scanned = 0
        val semaphore = Semaphore(28)

        emit(
            LanScanProgress(
                subnetCidr = info.subnetCidr,
                localIp = localIp,
                gatewayIp = info.gatewayIp,
                transportLabel = info.transportLabel,
                scannedHosts = 0,
                totalHosts = info.hostTargets.size,
                discoveredHosts = emptyList(),
                isFinished = false,
                durationMs = 0,
                macAvailabilityNote = macNote
            )
        )

        try {
            info.hostTargets.chunked(16).forEach { batch ->
                currentCoroutineContext().ensureActive()
                val found = coroutineScope {
                    batch.map { ip ->
                        async(Dispatchers.IO) {
                            currentCoroutineContext().ensureActive()
                            semaphore.withPermit {
                                probeHost(
                                    ip = ip,
                                    localIp = localIp,
                                    gatewayIp = info.gatewayIp,
                                    localMac = localMac,
                                    arpTable = arpTable
                                )
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                scanned += batch.size
                discovered += found

                emit(
                    LanScanProgress(
                        subnetCidr = info.subnetCidr,
                        localIp = localIp,
                        gatewayIp = info.gatewayIp,
                        transportLabel = info.transportLabel,
                        scannedHosts = scanned,
                        totalHosts = info.hostTargets.size,
                        discoveredHosts = discovered.sortedBy { ipv4ToLong(it.ipAddress) },
                        isFinished = scanned >= info.hostTargets.size,
                        durationMs = System.currentTimeMillis() - startMs,
                        macAvailabilityNote = macNote
                    )
                )
            }
            repository.logInfo("LanScanner", "Completed LAN scan on ${info.subnetCidr}: ${discovered.size} live hosts")
        } catch (ce: CancellationException) {
            emit(
                LanScanProgress(
                    subnetCidr = info.subnetCidr,
                    localIp = localIp,
                    gatewayIp = info.gatewayIp,
                    transportLabel = info.transportLabel,
                    scannedHosts = scanned,
                    totalHosts = info.hostTargets.size,
                    discoveredHosts = discovered.sortedBy { ipv4ToLong(it.ipAddress) },
                    isFinished = true,
                    wasCancelled = true,
                    durationMs = System.currentTimeMillis() - startMs,
                    macAvailabilityNote = macNote
                )
            )
            throw ce
        }
    }.flowOn(Dispatchers.IO)

    private fun probeHost(
        ip: String,
        localIp: String,
        gatewayIp: String?,
        localMac: String,
        arpTable: Map<String, String>
    ): DiscoveredHost? {
        if (ip == localIp) {
            return DiscoveredHost(
                ipAddress = ip,
                hostname = "Perangkat Ini (Lokal)",
                macAddress = localMac,
                isLocalDevice = true,
                isGateway = false,
                latencyMs = 0,
                discoveryMethod = "Local Interface",
                openPorts = emptyList(),
                securityNote = "Perangkat yang menjalankan Hacker Toolkit"
            )
        }

        val t0 = System.currentTimeMillis()
        var method = ""
        val pingOk = runCatching {
            val pb = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip)
                .redirectErrorStream(true)
            val proc = pb.start()
            val exited = proc.waitFor()
            if (exited == 0) {
                method = "ICMP Ping"
                true
            } else false
        }.getOrDefault(false)

        val reachable = if (pingOk) true else {
            val ok = runCatching { InetAddress.getByName(ip).isReachable(250) }.getOrDefault(false)
            if (ok) method = "Reachability"
            ok
        }

        val openPorts = mutableListOf<Int>()
        for (port in probePorts) {
            if (Thread.currentThread().isInterrupted) break
            val isOpen = runCatching {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(ip, port), 160)
                    true
                }
            }.getOrDefault(false)
            if (isOpen) openPorts += port
        }

        if (!reachable && openPorts.isEmpty()) return null

        val latency = (System.currentTimeMillis() - t0).coerceAtLeast(1)
        if (method.isBlank() && openPorts.isNotEmpty()) method = "TCP Probe"

        val hostName = runCatching {
            val name = InetAddress.getByName(ip).canonicalHostName
            if (name == ip) {
                if (ip == gatewayIp) "Gateway / Router" else "LAN Host"
            } else name
        }.getOrDefault(if (ip == gatewayIp) "Gateway / Router" else "LAN Host")

        val mac = arpTable[ip] ?: "Tidak tersedia (dibatasi OS)"

        val note = when {
            23 in openPorts -> "PERINGATAN: Telnet (23) tanpa enkripsi terbuka"
            5555 in openPorts -> "PERINGATAN: ADB over TCP (5555) terbuka"
            445 in openPorts -> "Layanan SMB/File Sharing (445) aktif"
            80 in openPorts && 443 !in openPorts -> "Panel HTTP tanpa HTTPS (80) aktif"
            ip == gatewayIp -> "Gateway / Router jaringan"
            openPorts.isNotEmpty() -> "Layanan TCP aktif (${openPorts.size} port)"
            else -> "Merespons $method"
        }

        return DiscoveredHost(
            ipAddress = ip,
            hostname = hostName,
            macAddress = mac,
            isLocalDevice = false,
            isGateway = ip == gatewayIp,
            latencyMs = latency,
            discoveryMethod = method,
            openPorts = openPorts,
            securityNote = note
        )
    }

    private fun readArpTable(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        runCatching {
            val arp = File("/proc/net/arp")
            if (arp.exists() && arp.canRead()) {
                arp.readLines().drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = cols[3]
                        if (mac != "00:00:00:00:00:00" && mac.contains(":")) {
                            result[ip] = mac.uppercase()
                        }
                    }
                }
            }
        }
        return result
    }

    private fun readLocalMacAddress(localIp: String): String {
        return runCatching {
            val iface = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .firstOrNull { ni ->
                    ni.inetAddresses.toList().any { it.hostAddress == localIp }
                }
            val bytes = iface?.hardwareAddress
            if (bytes != null && bytes.isNotEmpty()) {
                bytes.joinToString(":") { "%02X".format(it) }
            } else "Dibatasi Android 10+"
        }.getOrDefault("Dibatasi Android 10+")
    }

    companion object {
        fun ipv4ToLong(ip: String): Long {
            val parts = ip.split(".")
            if (parts.size != 4) return 0L
            var res = 0L
            for (p in parts) {
                val octet = p.toLongOrNull() ?: return 0L
                if (octet !in 0..255) return 0L
                res = (res shl 8) or octet
            }
            return res
        }

        fun longToIpv4(value: Long): String {
            return "${(value shr 24) and 0xFF}.${(value shr 16) and 0xFF}.${(value shr 8) and 0xFF}.${value and 0xFF}"
        }

        fun computeNetworkAddress(ip: String, prefixLen: Int): String {
            val mask = if (prefixLen <= 0) 0L else (-1L shl (32 - prefixLen.coerceIn(1, 32))) and 0xFFFFFFFFL
            return longToIpv4(ipv4ToLong(ip) and mask)
        }

        fun computeSubnetHosts(ip: String, prefixLen: Int): List<String> {
            val clamped = prefixLen.coerceIn(24, 30)
            val mask = (-1L shl (32 - clamped)) and 0xFFFFFFFFL
            val net = ipv4ToLong(ip) and mask
            val broadcast = net or (mask.inv() and 0xFFFFFFFFL)
            val start = net + 1
            val end = (broadcast - 1).coerceAtMost(start + 253)
            if (start > end) return listOf(ip)
            return (start..end).map { longToIpv4(it) }
        }
    }
}
