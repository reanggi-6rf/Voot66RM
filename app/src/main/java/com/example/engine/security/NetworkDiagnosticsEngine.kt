package com.example.engine.security

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

data class NetworkInterfaceInfo(
    val name: String,
    val displayName: String,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val mtu: Int,
    val addresses: List<String>
)

data class NetworkDiagnosticsResult(
    val isConnected: Boolean,
    val transportType: String,
    val isVpnActive: Boolean,
    val isMetered: Boolean,
    val isValidated: Boolean,
    val interfaceName: String,
    val ipv4Addresses: List<String>,
    val ipv6Addresses: List<String>,
    val dnsServers: List<String>,
    val gatewayRoutes: List<String>,
    val domains: String,
    val mtu: Int,
    val interfaces: List<NetworkInterfaceInfo>,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Network Diagnostics Report")
        appendLine("- **Status**: ${if (isConnected) "Connected" else "Offline"}")
        appendLine("- **Active Transport**: $transportType")
        appendLine("- **VPN Active**: $isVpnActive")
        appendLine("- **Metered**: $isMetered | **Validated**: $isValidated")
        appendLine("- **Interface**: $interfaceName (MTU: $mtu)")
        appendLine("- **IPv4**: ${ipv4Addresses.joinToString(", ").ifBlank { "None" }}")
        appendLine("- **IPv6**: ${ipv6Addresses.joinToString(", ").ifBlank { "None" }}")
        appendLine("- **DNS Servers**: ${dnsServers.joinToString(", ").ifBlank { "None" }}")
        appendLine("- **Routes / Gateway**: ${gatewayRoutes.joinToString(", ").ifBlank { "None" }}")
    }
}

data class DnsRecordItem(
    val name: String,
    val type: String,
    val ttl: Int,
    val data: String
)

data class DnsLookupResult(
    val domain: String,
    val resolverUsed: String,
    val systemResolvedIps: List<String>,
    val canonicalHostname: String,
    val dohRecords: List<DnsRecordItem>,
    val latencyMs: Long,
    val error: String? = null
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## DNS Lookup: $domain")
        appendLine("- **Resolver**: $resolverUsed")
        appendLine("- **Latency**: ${latencyMs}ms")
        appendLine("- **Canonical Hostname**: $canonicalHostname")
        appendLine("- **System InetAddress IPs**: ${systemResolvedIps.joinToString(", ").ifBlank { "None" }}")
        if (dohRecords.isNotEmpty()) {
            appendLine()
            appendLine("### DNS Records (DoH)")
            dohRecords.forEach {
                appendLine("- **${it.type}** `${it.name}` -> `${it.data}` (TTL: ${it.ttl}s)")
            }
        }
        if (error != null) appendLine("- **Note**: $error")
    }
}

class NetworkDiagnosticsEngine(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun inspectNetwork(): NetworkDiagnosticsResult = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        val transports = mutableListOf<String>()
        if (caps != null) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports += "Wi-Fi"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports += "Cellular"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports += "Ethernet"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports += "VPN"
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports += "Bluetooth"
        }

        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isMetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

        val ipv4 = mutableListOf<String>()
        val ipv6 = mutableListOf<String>()
        linkProps?.linkAddresses?.forEach { linkAddr ->
            val addr = linkAddr.address
            val formatted = "${addr.hostAddress}/${linkAddr.prefixLength}"
            when (addr) {
                is Inet4Address -> ipv4 += formatted
                is Inet6Address -> ipv6 += formatted
            }
        }

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val routes = linkProps?.routes?.mapNotNull { route ->
            val gw = route.gateway?.hostAddress
            if (gw != null && route.isDefaultRoute) "Default -> $gw"
            else if (gw != null) "${route.destination} via $gw"
            else null
        }?.distinct().orEmpty()

        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu ?: 0
        } else {
            0
        }

        val ifaces = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().map { iface ->
                val addrs = iface.inetAddresses.toList().mapNotNull { it.hostAddress }
                NetworkInterfaceInfo(
                    name = iface.name,
                    displayName = iface.displayName,
                    isUp = runCatching { iface.isUp }.getOrDefault(false),
                    isLoopback = runCatching { iface.isLoopback }.getOrDefault(false),
                    mtu = runCatching { iface.mtu }.getOrDefault(0),
                    addresses = addrs
                )
            }.filter { it.addresses.isNotEmpty() || it.isUp }
        }.getOrElse {
            repository.logError("NetworkEngine", "Failed enumerating interfaces", it)
            emptyList()
        }

        NetworkDiagnosticsResult(
            isConnected = activeNetwork != null && caps != null,
            transportType = transports.joinToString(" + ").ifBlank { "Disconnected" },
            isVpnActive = isVpn,
            isMetered = isMetered,
            isValidated = isValidated,
            interfaceName = linkProps?.interfaceName ?: "N/A",
            ipv4Addresses = ipv4,
            ipv6Addresses = ipv6,
            dnsServers = dnsServers,
            gatewayRoutes = routes,
            domains = linkProps?.domains ?: "N/A",
            mtu = mtu,
            interfaces = ifaces
        )
    }

    suspend fun lookupDns(
        rawDomain: String,
        recordTypes: List<String> = listOf("A", "AAAA", "MX", "TXT", "CNAME", "NS"),
        dnsServer: String = "1.1.1.1"
    ): DnsLookupResult = withContext(Dispatchers.IO) {
        val domain = rawDomain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
        val start = System.currentTimeMillis()
        if (domain.isBlank()) {
            return@withContext DnsLookupResult(
                domain = rawDomain,
                resolverUsed = dnsServer,
                systemResolvedIps = emptyList(),
                canonicalHostname = "",
                dohRecords = emptyList(),
                latencyMs = 0,
                error = "Domain atau hostname tidak boleh kosong."
            )
        }

        val systemIps = mutableListOf<String>()
        var canonical = domain
        var sysErr: String? = null
        runCatching {
            val all = InetAddress.getAllByName(domain)
            all.forEach { addr ->
                addr.hostAddress?.let { systemIps += it }
                canonical = addr.canonicalHostName ?: canonical
            }
        }.onFailure {
            sysErr = it.message
            repository.logWarn("DnsLookup", "System resolver failed for $domain: ${it.message}")
        }

        val dohRecords = mutableListOf<DnsRecordItem>()
        var dohErr: String? = null
        val dohBase = if (dnsServer == "8.8.8.8") {
            "https://dns.google/resolve"
        } else {
            "https://cloudflare-dns.com/dns-query"
        }
        val encodedDomain = java.net.URLEncoder.encode(domain, "UTF-8")

        recordTypes.forEach { type ->
            runCatching {
                val url = "$dohBase?name=$encodedDomain&type=$type"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val json = JSONObject(body)
                        val status = json.optInt("Status", 0)
                        if (status == 3 && dohErr == null) dohErr = "NXDOMAIN (domain tidak ditemukan)"
                        else if (status == 2 && dohErr == null) dohErr = "SERVFAIL dari server DoH"
                        val answers = json.optJSONArray("Answer")
                        if (answers != null) {
                            for (i in 0 until answers.length()) {
                                val obj = answers.getJSONObject(i)
                                val rName = obj.optString("name", domain)
                                val rTtl = obj.optInt("TTL", 0)
                                val rData = obj.optString("data", "")
                                val rTypeNum = obj.optInt("type", 0)
                                val mappedType = mapDnsType(rTypeNum, type)
                                if (rData.isNotBlank()) {
                                    dohRecords += DnsRecordItem(rName, mappedType, rTtl, rData)
                                }
                            }
                        }
                    } else {
                        dohErr = "DoH HTTP ${resp.code}"
                    }
                }
            }.onFailure {
                dohErr = it.message
            }
        }

        val elapsed = System.currentTimeMillis() - start
        val combinedErr = when {
            systemIps.isEmpty() && dohRecords.isEmpty() -> sysErr ?: dohErr ?: "No DNS records returned"
            dohRecords.isEmpty() && dohErr != null -> "DoH unavailable ($dohErr); showing system resolver results."
            else -> null
        }

        repository.logInfo("DnsLookup", "Resolved $domain in ${elapsed}ms (${systemIps.size} system, ${dohRecords.size} DoH)")

        DnsLookupResult(
            domain = domain,
            resolverUsed = if (dnsServer == "8.8.8.8") "Google DoH (8.8.8.8) + System" else "Cloudflare DoH (1.1.1.1) + System",
            systemResolvedIps = systemIps.distinct(),
            canonicalHostname = canonical,
            dohRecords = dohRecords.distinct(),
            latencyMs = elapsed,
            error = combinedErr
        )
    }

    private fun mapDnsType(code: Int, fallback: String): String = when (code) {
        1 -> "A"
        2 -> "NS"
        5 -> "CNAME"
        6 -> "SOA"
        12 -> "PTR"
        15 -> "MX"
        16 -> "TXT"
        28 -> "AAAA"
        else -> fallback
    }
}
