package com.example.ui.screens.security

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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.security.AnalyzedAppInfo
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.AuthorizationConsentCard
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortCheckerPanel(viewModel: ToolkitViewModel) {
    val progress by viewModel.portProgress.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var hostInput by remember { mutableStateOf("127.0.0.1") }
    var portSpec by remember { mutableStateOf("common") }
    var authorized by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, OPEN, CLOSED

    val isScanning = progress != null && progress?.isFinished == false

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Port Checker TCP (Socket Asli)",
                    subtitle = "Cek port terbuka/tertutup/filtered & banner layanan pasif (timeout ${settings.portTimeoutMs}ms)",
                    icon = Icons.Rounded.Hub
                )
                Spacer(Modifier.height(10.dp))
                AuthorizationConsentCard(
                    checked = authorized,
                    onCheckedChange = { authorized = it },
                    scopeText = "Ini jaringan/perangkat milik saya sendiri (atau saya memiliki izin tertulis untuk memeriksa port host ini)."
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text("Host / IP Target") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("port_host_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = portSpec,
                    onValueChange = { portSpec = it },
                    label = { Text("Port (common, 22,80,443, atau 8000-8090)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("port_spec_input")
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { portSpec = "common" }, label = { Text("Umum (26)") })
                    AssistChip(onClick = { portSpec = "80,443,8080,8443" }, label = { Text("Web") })
                    AssistChip(onClick = { portSpec = "22,3306,5432,6379" }, label = { Text("SSH/DB") })
                    AssistChip(onClick = { hostInput = "127.0.0.1" }, label = { Text("Localhost") })
                }
                Spacer(Modifier.height(10.dp))
                if (isScanning) {
                    OutlinedButton(
                        onClick = { viewModel.stopPortScan() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("port_scan_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Hentikan Scan")
                    }
                } else {
                    Button(
                        onClick = { viewModel.startPortScan(hostInput, portSpec) },
                        enabled = authorized && hostInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("port_scan_start_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (authorized) "Mulai Cek Port" else "Centang Izin Terlebih Dahulu")
                    }
                }
            }
        }

        progress?.let { p ->
            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${p.targetHost} (${p.resolvedIp})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${p.scannedCount}/${p.totalCount} port • ${p.openPorts.size} terbuka, ${p.closedCount} tertutup • ${p.durationMs}ms" +
                                    if (p.wasCancelled) " (dihentikan)" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        StatusBadge(
                            label = "${p.openPorts.size} OPEN",
                            status = if (p.openPorts.isNotEmpty()) CheckStatus.INFO else CheckStatus.PASS
                        )
                    }
                    if (!p.isFinished && p.totalCount > 0) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { p.scannedCount.toFloat() / p.totalCount.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (p.error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(p.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (p.allResults.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = filterMode == "ALL",
                                onClick = { filterMode = "ALL" },
                                label = { Text("Semua (${p.allResults.size})") }
                            )
                            FilterChip(
                                selected = filterMode == "OPEN",
                                onClick = { filterMode = "OPEN" },
                                label = { Text("Terbuka (${p.openPorts.size})") }
                            )
                            FilterChip(
                                selected = filterMode == "CLOSED",
                                onClick = { filterMode = "CLOSED" },
                                label = { Text("Tertutup (${p.closedCount})") }
                            )
                        }
                    }
                }
            }

            val shown = when (filterMode) {
                "OPEN" -> p.allResults.filter { it.isOpen }
                "CLOSED" -> p.allResults.filter { !it.isOpen }
                else -> p.allResults
            }

            items(shown, key = { it.port }) { port ->
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${port.port}/tcp • ${port.serviceName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                        StatusBadge(
                            label = "${port.stateLabel} • ${port.latencyMs}ms",
                            status = if (port.isOpen) CheckStatus.PASS else CheckStatus.INFO
                        )
                    }
                    if (!port.banner.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Banner: ${port.banner}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UrlSecurityPanel(viewModel: ToolkitViewModel) {
    val result by viewModel.urlResult.collectAsStateWithLifecycle()
    val loading by viewModel.isUrlLoading.collectAsStateWithLifecycle()

    var urlInput by remember { mutableStateOf("https://example.com") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "TLS & HTTP Security Checker",
                    subtitle = "Cek sertifikat HTTPS, kedaluwarsa, SAN, security headers & flag cookie",
                    icon = Icons.Rounded.Http
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL Target") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_input_field")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.runUrlCheck(urlInput) },
                    enabled = !loading && urlInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_check_button")
                ) {
                    Text(if (loading) "Memeriksa TLS & Headers..." else "Audit Keamanan URL")
                }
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.finalUrl, style = MaterialTheme.typography.titleMedium)
                            Text("HTTP ${r.httpStatusCode} • ${r.latencyMs}ms", style = MaterialTheme.typography.bodySmall)
                        }
                        StatusBadge(
                            label = "GRADE ${r.grade} (${r.score})",
                            status = when {
                                r.score >= 80 -> CheckStatus.PASS
                                r.score >= 55 -> CheckStatus.WARN
                                else -> CheckStatus.FAIL
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Protokol", r.protocolVersion, true)
                    KeyValueRow("Cipher Suite", r.cipherSuite, true)
                    r.serverBanner?.let { KeyValueRow("Server Header", it, true) }
                }
            }

            r.certificate?.let { cert ->
                item {
                    CyberCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sertifikat TLS X.509", style = MaterialTheme.typography.titleSmall)
                            StatusBadge(
                                label = when {
                                    cert.isExpired -> "KEDALUWARSA"
                                    cert.isSelfSigned -> "SELF-SIGNED"
                                    cert.daysRemaining < 15 -> "${cert.daysRemaining} HARI"
                                    else -> "VALID (${cert.daysRemaining}h)"
                                },
                                status = when {
                                    cert.isExpired || cert.isSelfSigned -> CheckStatus.FAIL
                                    cert.daysRemaining < 15 -> CheckStatus.WARN
                                    else -> CheckStatus.PASS
                                }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        KeyValueRow("Subject", cert.subject, true)
                        KeyValueRow("Issuer", cert.issuer, true)
                        KeyValueRow("Berlaku Dari", cert.validFrom, true)
                        KeyValueRow("Kedaluwarsa", cert.validUntil, true)
                        KeyValueRow("Algoritma", cert.signatureAlgorithm, true)
                        if (cert.subjectAltNames.isNotEmpty()) {
                            KeyValueRow("SAN", cert.subjectAltNames.take(6).joinToString(", "), true)
                        }
                    }
                }
            }

            if (r.headers.isNotEmpty()) {
                item { Text("HTTP Security Headers", style = MaterialTheme.typography.titleMedium) }
                items(r.headers) { h ->
                    CyberCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(h.headerName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusBadge(
                                label = if (h.present) "ADA" else "HILANG",
                                status = if (h.present) CheckStatus.PASS else CheckStatus.WARN
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = h.value ?: h.recommendation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (r.cookieFindings.isNotEmpty()) {
                item {
                    CyberCard {
                        Text("Audit Keamanan Cookie", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        r.cookieFindings.forEach { cf ->
                            Text("• $cf", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (r.findings.isNotEmpty()) {
                item {
                    CyberCard {
                        Text("Ringkasan Temuan & Penjelasan", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        r.findings.forEach { f ->
                            Text("• $f", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSecurityPanel(viewModel: ToolkitViewModel) {
    val apps by viewModel.analyzedApps.collectAsStateWithLifecycle()
    val selectedApk by viewModel.selectedApkAnalysis.collectAsStateWithLifecycle()
    val loading by viewModel.isAppsLoading.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf("ALL") } // ALL, HIGH, MEDIUM, USER, SYSTEM
    var inspectedApp by remember { mutableStateOf<AnalyzedAppInfo?>(null) }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.analyzeExternalApk(uri)
    }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) viewModel.analyzeInstalledApps()
    }

    val filtered = remember(apps, searchQuery, filterType) {
        apps.filter { app ->
            val matchText = searchQuery.isBlank() ||
                app.appName.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            val matchFilter = when (filterType) {
                "HIGH" -> app.riskLevel == "HIGH"
                "MEDIUM" -> app.riskLevel == "MEDIUM"
                "USER" -> !app.isSystemApp
                "SYSTEM" -> app.isSystemApp
                else -> true
            }
            matchText && matchFilter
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
                    title = "App Security Analyzer",
                    subtitle = "Cek izin berbahaya (diminta & aktif), debuggable, backup, cleartext, exported IPC & SHA-256",
                    icon = Icons.Rounded.Apps
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.analyzeInstalledApps() },
                        enabled = !loading,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("apps_scan_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Apps")
                    }
                    OutlinedButton(
                        onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                        enabled = !loading,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("apps_pick_apk_button")
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Audit APK")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Cari nama atau package...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "ALL" to "Semua (${apps.size})",
                        "HIGH" to "Tinggi (${apps.count { it.riskLevel == "HIGH" }})",
                        "MEDIUM" to "Sedang (${apps.count { it.riskLevel == "MEDIUM" }})",
                        "USER" to "User",
                        "SYSTEM" to "Sistem"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filterType == key,
                            onClick = { filterType = key },
                            label = { Text(label) }
                        )
                    }
                }
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        selectedApk?.let { apk ->
            item {
                CyberCard(
                    onClick = { inspectedApp = apk },
                    borderColor = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("APK Eksternal: ${apk.appName}", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(
                            label = "${apk.riskLevel} (${apk.riskScore})",
                            status = when (apk.riskLevel) {
                                "HIGH" -> CheckStatus.FAIL
                                "MEDIUM" -> CheckStatus.WARN
                                else -> CheckStatus.PASS
                            }
                        )
                    }
                    Text(apk.packageName, style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { viewModel.clearSelectedApk() }) { Text("Tutup APK") }
                }
            }
        }

        items(filtered, key = { it.packageName }) { app ->
            CyberCard(onClick = { inspectedApp = app }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.appName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        label = "${app.riskLevel} ${app.riskScore}",
                        status = when (app.riskLevel) {
                            "HIGH" -> CheckStatus.FAIL
                            "MEDIUM" -> CheckStatus.WARN
                            else -> CheckStatus.PASS
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "v${app.versionName} • SDK ${app.targetSdk} • ${app.grantedDangerousPermissions.size}/${app.dangerousPermissions.size} izin sensitif aktif • ${app.exportedUnprotectedCount} exported",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    inspectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { inspectedApp = null },
            title = { Text(app.appName) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        KeyValueRow("Package", app.packageName, true)
                        KeyValueRow("Versi", "${app.versionName} (${app.versionCode})", true)
                        KeyValueRow("Target / Min SDK", "${app.targetSdk} / ${app.minSdk}", true)
                        KeyValueRow("Tipe", if (app.isSystemApp) "Sistem" else "Pengguna", false)
                        KeyValueRow("Debuggable", "${app.isDebuggable}", true)
                        KeyValueRow("Allow Backup", "${app.allowsBackup}", true)
                        KeyValueRow("Cleartext HTTP", "${app.usesCleartextTraffic}", true)
                        KeyValueRow("Signing SHA-256", app.signingSha256, true)
                    }
                    if (app.grantedDangerousPermissions.isNotEmpty()) {
                        item {
                            Text("Izin Sensitif Aktif (${app.grantedDangerousPermissions.size}):", style = MaterialTheme.typography.labelMedium)
                            Text(
                                app.grantedDangerousPermissions.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (app.dangerousPermissions.isNotEmpty()) {
                        item {
                            Text("Semua Izin Sensitif Diminta (${app.dangerousPermissions.size}):", style = MaterialTheme.typography.labelMedium)
                            Text(
                                app.dangerousPermissions.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                    }
                    item {
                        Text("Temuan Risiko:", style = MaterialTheme.typography.labelMedium)
                    }
                    items(app.findings) { f ->
                        Text(
                            text = "[${f.severity.name}] ${f.title}: ${f.detail}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedApp = null }) { Text("Tutup") }
            }
        )
    }
}

@Composable
fun LanScannerPanel(viewModel: ToolkitViewModel) {
    val progress by viewModel.lanProgress.collectAsStateWithLifecycle()
    var authorized by remember { mutableStateOf(false) }
    val detectedSubnet = remember(progress?.isFinished) { viewModel.detectCurrentSubnet() }

    val isScanning = progress != null && progress?.isFinished == false

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Network Scanner Jaringan Sendiri",
                    subtitle = "Deteksi subnet Wi-Fi aktif, ping/reachability & probe port TCP",
                    icon = Icons.Rounded.Radar
                )
                Spacer(Modifier.height(8.dp))
                KeyValueRow("Transport", detectedSubnet.transportLabel, false)
                KeyValueRow("IP Lokal", detectedSubnet.localIp ?: "Tidak ada", true)
                KeyValueRow("Subnet Target", detectedSubnet.subnetCidr, true)
                KeyValueRow("Gateway", detectedSubnet.gatewayIp ?: "Tidak terdeteksi", true)
                Spacer(Modifier.height(10.dp))
                AuthorizationConsentCard(
                    checked = authorized,
                    onCheckedChange = { authorized = it },
                    scopeText = "Ini jaringan Wi-Fi/LAN milik saya sendiri (atau saya memiliki izin untuk mengaudit perangkat di subnet ini)."
                )
                Spacer(Modifier.height(10.dp))
                if (isScanning) {
                    OutlinedButton(
                        onClick = { viewModel.stopLanScan() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lan_scan_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Hentikan Scan LAN")
                    }
                } else {
                    Button(
                        onClick = { viewModel.startLanScan() },
                        enabled = authorized,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lan_scan_start_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (authorized) "Scan Subnet Lokal" else "Centang Izin Terlebih Dahulu")
                    }
                }
            }
        }

        progress?.let { p ->
            item {
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Subnet ${p.subnetCidr}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Lokal: ${p.localIp} • Gateway: ${p.gatewayIp ?: "-"} • ${p.durationMs}ms" +
                                    if (p.wasCancelled) " (dihentikan)" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        StatusBadge(label = "${p.discoveredHosts.size} HOST", status = CheckStatus.INFO)
                    }
                    if (!p.isFinished && p.totalHosts > 0) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { p.scannedHosts.toFloat() / p.totalHosts.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Memeriksa ${p.scannedHosts}/${p.totalHosts} alamat...", style = MaterialTheme.typography.labelSmall)
                    }
                    if (p.macAvailabilityNote.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            p.macAvailabilityNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (p.error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(p.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            items(p.discoveredHosts, key = { it.ipAddress }) { host ->
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = host.ipAddress,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(host.hostname, style = MaterialTheme.typography.bodySmall)
                        }
                        val badgeLabel = when {
                            host.isLocalDevice -> "PERANGKAT INI"
                            host.isGateway -> "GATEWAY"
                            else -> "${host.latencyMs}ms"
                        }
                        StatusBadge(
                            label = badgeLabel,
                            status = if (23 in host.openPorts || 5555 in host.openPorts) CheckStatus.WARN else CheckStatus.PASS
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "MAC: ${host.macAddress} • Metode: ${host.discoveryMethod}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (host.openPorts.isNotEmpty()) {
                            "Port terbuka: ${host.openPorts.joinToString(", ")} • ${host.securityNote}"
                        } else host.securityNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
