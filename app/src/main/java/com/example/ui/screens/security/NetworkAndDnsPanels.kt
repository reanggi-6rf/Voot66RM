package com.example.ui.screens.security

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale

@Composable
fun DeviceAuditPanel(viewModel: ToolkitViewModel) {
    val result by viewModel.deviceAudit.collectAsStateWithLifecycle()
    val loading by viewModel.isDeviceLoading.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Device Hardware & Security Audit",
                    subtitle = "Real OS patch, SELinux, encryption & lockscreen checks",
                    icon = Icons.Rounded.PhoneAndroid,
                    trailing = {
                        Button(
                            onClick = { viewModel.runDeviceAudit(saveToHistory = true) },
                            enabled = !loading,
                            modifier = Modifier.testTag("device_audit_run_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Audit & Save")
                        }
                    }
                )
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        result?.let { r ->
            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${r.manufacturer} ${r.model}", style = MaterialTheme.typography.titleLarge)
                            Text("Android ${r.androidVersion} (API ${r.sdkInt})", style = MaterialTheme.typography.bodySmall)
                        }
                        StatusBadge(
                            label = "SCORE ${r.securityScore}/100",
                            status = if (r.securityScore >= 80) CheckStatus.PASS else if (r.securityScore >= 60) CheckStatus.WARN else CheckStatus.FAIL
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    KeyValueRow("Security Patch", r.securityPatch, true)
                    KeyValueRow("Kernel", r.kernelVersion, true)
                    KeyValueRow("ABIs", r.architecture, true)
                    KeyValueRow("CPU Cores", "${r.cpuCores}", true)
                    KeyValueRow("RAM", "${r.availableRamMb} MB free / ${r.totalRamMb} MB", true)
                    KeyValueRow("Data Storage", "${"%.2f".format(Locale.US, r.freeStorageGb)} GB free / ${"%.2f".format(Locale.US, r.totalStorageGb)} GB", true)
                    KeyValueRow("SELinux", r.selinuxStatus, true)
                    KeyValueRow("Verified Boot", r.verifiedBootState, true)
                    KeyValueRow("Indikasi Root", if (r.rootDetected) "TERDETEKSI (${r.rootIndicators.size})" else "Tidak Terdeteksi", true)
                    KeyValueRow("Build Tags", r.buildTags, true)
                }
            }

            items(r.checks) { chk ->
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(chk.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusBadge(label = chk.status.name, status = chk.status)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = chk.value,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(chk.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun NetworkInfoPanel(viewModel: ToolkitViewModel) {
    val info by viewModel.networkInfo.collectAsStateWithLifecycle()
    val loading by viewModel.isNetworkLoading.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Network & Interface Diagnostics",
                    subtitle = "ConnectivityManager, LinkProperties & Linux NetworkInterfaces",
                    icon = Icons.Rounded.Lan,
                    trailing = {
                        Button(
                            onClick = { viewModel.runNetworkInspection(saveToHistory = true) },
                            enabled = !loading,
                            modifier = Modifier.testTag("network_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Inspect")
                        }
                    }
                )
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        info?.let { n ->
            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(n.transportType, style = MaterialTheme.typography.titleLarge)
                        StatusBadge(
                            label = if (n.isConnected) "ONLINE" else "OFFLINE",
                            status = if (n.isConnected) CheckStatus.PASS else CheckStatus.FAIL
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Interface", n.interfaceName, true)
                    KeyValueRow("VPN Tunnel", if (n.isVpnActive) "Active" else "Not Detected", true)
                    KeyValueRow("Validated", if (n.isValidated) "Yes" else "No", true)
                    KeyValueRow("Metered", if (n.isMetered) "Yes" else "No", true)
                    KeyValueRow("MTU", "${n.mtu}", true)
                    KeyValueRow("IPv4", n.ipv4Addresses.joinToString("\n").ifBlank { "None" }, true)
                    KeyValueRow("IPv6", n.ipv6Addresses.joinToString("\n").ifBlank { "None" }, true)
                    KeyValueRow("DNS Servers", n.dnsServers.joinToString("\n").ifBlank { "None" }, true)
                    KeyValueRow("Routes", n.gatewayRoutes.joinToString("\n").ifBlank { "None" }, true)
                }
            }

            item {
                Text("Detected Network Interfaces (${n.interfaces.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(n.interfaces) { iface ->
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(iface.name, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily))
                        StatusBadge(
                            label = if (iface.isUp) "UP" else "DOWN",
                            status = if (iface.isUp) CheckStatus.PASS else CheckStatus.INFO
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "MTU: ${iface.mtu} • Loopback: ${iface.isLoopback}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (iface.addresses.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = iface.addresses.joinToString("\n"),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DnsLookupPanel(viewModel: ToolkitViewModel) {
    val result by viewModel.dnsResult.collectAsStateWithLifecycle()
    val loading by viewModel.isDnsLoading.collectAsStateWithLifecycle()
    val whoisResult by viewModel.whoisResult.collectAsStateWithLifecycle()
    val whoisLoading by viewModel.isWhoisLoading.collectAsStateWithLifecycle()

    var domainInput by remember { mutableStateOf("example.com") }
    val allTypes = listOf("A", "AAAA", "MX", "TXT", "CNAME", "NS")
    var selectedTypes by remember { mutableStateOf(setOf("A", "AAAA", "MX", "TXT", "CNAME")) }
    var resolverChoice by remember { mutableStateOf("1.1.1.1") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "DNS Lookup (DoH Cloudflare / Google)",
                    subtitle = "Ambil record A, AAAA, MX, TXT, CNAME & NS asli via DNS-over-HTTPS",
                    icon = Icons.Rounded.Dns
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = { domainInput = it },
                    label = { Text("Domain / Hostname / IP") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dns_domain_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = resolverChoice == "1.1.1.1",
                        onClick = { resolverChoice = "1.1.1.1" },
                        label = { Text("Cloudflare 1.1.1.1") }
                    )
                    FilterChip(
                        selected = resolverChoice == "8.8.8.8",
                        onClick = { resolverChoice = "8.8.8.8" },
                        label = { Text("Google 8.8.8.8") }
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allTypes.forEach { t ->
                        val active = t in selectedTypes
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedTypes = if (active && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t
                            },
                            label = { Text(t) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.runDnsLookup(domainInput, selectedTypes.toList(), resolverChoice) },
                        enabled = !loading && domainInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dns_lookup_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (loading) "Resolving..." else "DNS Lookup")
                    }
                    OutlinedButton(
                        onClick = { viewModel.runWhoisLookup(domainInput) },
                        enabled = !whoisLoading && domainInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("whois_lookup_button")
                    ) {
                        Text(if (whoisLoading) "Loading..." else "WHOIS / RDAP")
                    }
                }
                if (loading || whoisLoading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        result?.let { r ->
            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(r.domain, style = MaterialTheme.typography.titleLarge)
                        StatusBadge(
                            label = "${r.latencyMs} ms",
                            status = if (r.error == null) CheckStatus.PASS else CheckStatus.WARN
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("Resolver", r.resolverUsed, false)
                    KeyValueRow("Canonical", r.canonicalHostname, true)
                    KeyValueRow("System IPs", r.systemResolvedIps.joinToString("\n").ifBlank { "None" }, true)
                    if (r.error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(r.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (r.dohRecords.isNotEmpty()) {
                item {
                    Text("DNS Records (${r.dohRecords.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(r.dohRecords) { rec ->
                    CyberCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatusBadge(label = rec.type, status = CheckStatus.INFO)
                            Text("TTL ${rec.ttl}s", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = rec.data,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        whoisResult?.let { w ->
            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("WHOIS / RDAP: ${w.query}", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(
                            label = if (w.error == null) w.queryType else "ERROR",
                            status = if (w.error == null) CheckStatus.PASS else CheckStatus.FAIL
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (w.error != null) {
                        Text(w.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    } else {
                        if (w.handle.isNotBlank()) KeyValueRow("Handle / Range", w.handle, true)
                        if (w.name.isNotBlank()) KeyValueRow("Nama / Org", w.name, true)
                        if (w.registrar.isNotBlank()) KeyValueRow("Registrar", w.registrar, false)
                        if (w.country.isNotBlank()) KeyValueRow("Negara", w.country, true)
                        if (w.status.isNotEmpty()) KeyValueRow("Status", w.status.joinToString(", "), false)
                        if (w.events.isNotEmpty()) {
                            w.events.forEach { (k, v) -> KeyValueRow(k, v, true) }
                        }
                        if (w.nameservers.isNotEmpty()) {
                            KeyValueRow("Nameservers", w.nameservers.joinToString("\n"), true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WifiInfoPanel(viewModel: ToolkitViewModel) {
    val wifi by viewModel.wifiResult.collectAsStateWithLifecycle()
    val loading by viewModel.isWifiLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshWifiInfo(saveToHistory = true)
    }

    val requiredPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.NEARBY_WIFI_DEVICES
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Wi-Fi Security & Signal Telemetry",
                    subtitle = "Uses WifiManager, ConnectivityManager & Android 10+ runtime permissions",
                    icon = Icons.Rounded.Wifi,
                    trailing = {
                        Button(
                            onClick = { viewModel.refreshWifiInfo(saveToHistory = true) },
                            enabled = !loading,
                            modifier = Modifier.testTag("wifi_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Scan")
                        }
                    }
                )
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        wifi?.let { w ->
            if (!w.hasLocationPermission || !w.hasNearbyWifiPermission || !w.isLocationServiceEnabled) {
                item {
                    CyberCard {
                        Text("Android 10+ Permission & Location Gate", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(w.advisoryNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!w.hasLocationPermission || !w.hasNearbyWifiPermission) {
                                Button(
                                    onClick = { permLauncher.launch(requiredPerms) },
                                    modifier = Modifier.testTag("wifi_grant_permission_button")
                                ) {
                                    Text("Grant Wi-Fi Perms")
                                }
                            }
                            if (!w.isLocationServiceEnabled) {
                                OutlinedButton(
                                    onClick = {
                                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                    }
                                ) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Location Settings")
                                }
                            }
                        }
                    }
                }
            }

            w.securityWarning?.let { warn ->
                item {
                    CyberCard(
                        borderColor = MaterialTheme.colorScheme.error
                    ) {
                        StatusBadge(label = "PERINGATAN KEAMANAN WI-FI", status = CheckStatus.FAIL)
                        Spacer(Modifier.height(6.dp))
                        Text(warn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(w.ssid, style = MaterialTheme.typography.titleLarge)
                            Text("BSSID: ${w.bssid}", style = MaterialTheme.typography.labelSmall)
                        }
                        StatusBadge(label = w.securityType, status = w.securityRating)
                    }
                    Spacer(Modifier.height(10.dp))
                    KeyValueRow("Wi-Fi Transport", if (w.isWifiConnected) "Terhubung" else "Tidak Aktif", true)
                    KeyValueRow("Sinyal (RSSI)", "${w.rssiDbm} dBm (${w.signalQualityLabel})", true)
                    KeyValueRow("Frekuensi / Band", "${w.frequencyMhz} MHz (${w.bandLabel})", true)
                    KeyValueRow("Channel", if (w.channel > 0) "Ch ${w.channel}" else "Tidak diketahui", true)
                    KeyValueRow("Standar", w.wifiStandard, true)
                    KeyValueRow("Link Speed", "${w.linkSpeedMbps} Mbps", true)
                    w.txLinkSpeedMbps?.let { KeyValueRow("Tx / Rx Speed", "$it / ${w.rxLinkSpeedMbps ?: 0} Mbps", true) }
                    KeyValueRow("IPv4 / Gateway", "${w.ipv4Address} -> ${w.gateway}", true)
                    KeyValueRow("DNS", w.dnsServers.joinToString(", ").ifBlank { "None" }, true)
                }
            }

            if (w.nearbyAps.isNotEmpty()) {
                item {
                    Text("Access Point Wi-Fi di Sekitar (${w.nearbyAps.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(w.nearbyAps) { ap ->
                    CyberCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ap.ssid, style = MaterialTheme.typography.titleSmall)
                                Text(ap.bssid, style = MaterialTheme.typography.labelSmall)
                            }
                            StatusBadge(
                                label = ap.securityLabel,
                                status = if (ap.isWeakSecurity) CheckStatus.FAIL else CheckStatus.PASS
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${ap.levelDbm} dBm • ${ap.frequencyMhz} MHz • Ch ${if (ap.channel > 0) ap.channel else "-"} • ${ap.capabilities}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
