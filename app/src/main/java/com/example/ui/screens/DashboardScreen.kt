package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.engine.security.CheckStatus
import com.example.ui.MiniPcTab
import com.example.ui.SecurityToolTab
import com.example.ui.ToolkitViewModel
import com.example.ui.WorkspaceTab
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickModuleItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    viewModel: ToolkitViewModel,
    onOpenTerminal: () -> Unit,
    onOpenSecurityTool: (SecurityToolTab) -> Unit,
    onOpenMiniPcTool: (MiniPcTab) -> Unit,
    onOpenWorkspaceTab: (WorkspaceTab) -> Unit
) {
    val deviceAudit by viewModel.deviceAudit.collectAsStateWithLifecycle()
    val battery by viewModel.batteryTelemetry.collectAsStateWithLifecycle()
    val networkInfo by viewModel.networkInfo.collectAsStateWithLifecycle()
    val wifiResult by viewModel.wifiResult.collectAsStateWithLifecycle()
    val linuxStatus by viewModel.linuxEnvStatus.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val serverState by viewModel.miniServerState.collectAsStateWithLifecycle()
    val cyber = LocalCyberColors.current

    val miniPcModules = listOf(
        QuickModuleItem("Mini Browser", "WebView asli + SSL", Icons.Rounded.Language, MaterialTheme.colorScheme.primary, "dash_browser") {
            onOpenMiniPcTool(MiniPcTab.BROWSER)
        },
        QuickModuleItem("JS / Termux", "WebView JS & Python", Icons.Rounded.Code, cyber.success, "dash_runners") {
            onOpenMiniPcTool(MiniPcTab.RUNNERS)
        },
        QuickModuleItem("Git Clone", "JGit repo publik", Icons.Rounded.CloudDownload, cyber.violet, "dash_git") {
            onOpenMiniPcTool(MiniPcTab.GIT)
        },
        QuickModuleItem("Calc / Crypto", "Math, Hash, Base64", Icons.Rounded.Calculate, cyber.warning, "dash_calc_crypto") {
            onOpenMiniPcTool(MiniPcTab.CALC_CRYPTO)
        },
        QuickModuleItem("Cam / GPS / Sensor", "Hardware real-time", Icons.Rounded.Sensors, cyber.danger, "dash_hardware") {
            onOpenMiniPcTool(MiniPcTab.HARDWARE)
        },
        QuickModuleItem("HTTP Server", if (serverState.isRunning) "ON :${serverState.port}" else "Port 8080 ServerSocket", Icons.Rounded.Dns, cyber.success, "dash_server") {
            onOpenMiniPcTool(MiniPcTab.SERVER)
        },
        QuickModuleItem("Socket Chat", "TCP / HttpURLConn", Icons.Rounded.Chat, MaterialTheme.colorScheme.primary, "dash_socket") {
            onOpenMiniPcTool(MiniPcTab.SOCKET)
        },
        QuickModuleItem("Media Player", "Audio & Video lokal", Icons.Rounded.MusicNote, cyber.violet, "dash_media") {
            onOpenMiniPcTool(MiniPcTab.MEDIA)
        },
        QuickModuleItem("Gallery", "Zoom gambar lokal", Icons.Rounded.PhotoLibrary, cyber.warning, "dash_gallery") {
            onOpenMiniPcTool(MiniPcTab.GALLERY)
        },
        QuickModuleItem("Alarms / Notif", "AlarmManager asli", Icons.Rounded.Alarm, cyber.danger, "dash_alarms") {
            onOpenMiniPcTool(MiniPcTab.ALARMS)
        },
        QuickModuleItem("Install APK", "Installer Android", Icons.Rounded.Android, cyber.success, "dash_apk") {
            onOpenMiniPcTool(MiniPcTab.APK)
        },
        QuickModuleItem("Notes / SQLite", "CRUD DB lokal", Icons.Rounded.Storage, MaterialTheme.colorScheme.primary, "dash_notes") {
            onOpenWorkspaceTab(WorkspaceTab.NOTES)
        }
    )

    val securityModules = listOf(
        QuickModuleItem("Device Audit", "OS, SELinux & patch", Icons.Rounded.PhoneAndroid, MaterialTheme.colorScheme.primary, "dash_device_audit") {
            onOpenSecurityTool(SecurityToolTab.DEVICE)
        },
        QuickModuleItem("Net Lab", "Ping, IP, HTTP, DL", Icons.Rounded.NetworkPing, cyber.success, "dash_netlab") {
            onOpenSecurityTool(SecurityToolTab.NET_LAB)
        },
        QuickModuleItem("Network Info", "IP, DNS, routes & VPN", Icons.Rounded.Lan, cyber.success, "dash_network_info") {
            onOpenSecurityTool(SecurityToolTab.NETWORK)
        },
        QuickModuleItem("DNS Lookup", "A, AAAA, MX, TXT, DoH", Icons.Rounded.Dns, cyber.violet, "dash_dns_lookup") {
            onOpenSecurityTool(SecurityToolTab.DNS)
        },
        QuickModuleItem("Port Checker", "Authorized TCP probe", Icons.Rounded.Hub, cyber.warning, "dash_port_checker") {
            onOpenSecurityTool(SecurityToolTab.PORTS)
        },
        QuickModuleItem("URL / TLS", "Cert & HTTP headers", Icons.Rounded.Http, MaterialTheme.colorScheme.primary, "dash_url_checker") {
            onOpenSecurityTool(SecurityToolTab.URL)
        },
        QuickModuleItem("Wi-Fi Info", "Signal & WPA security", Icons.Rounded.Wifi, cyber.success, "dash_wifi_info") {
            onOpenSecurityTool(SecurityToolTab.WIFI)
        },
        QuickModuleItem("App Analyzer", "APK & manifest risk", Icons.Rounded.Apps, cyber.danger, "dash_app_analyzer") {
            onOpenSecurityTool(SecurityToolTab.APPS)
        },
        QuickModuleItem("LAN Scanner", "Authorized /24 sweep", Icons.Rounded.Radar, cyber.warning, "dash_lan_scanner") {
            onOpenSecurityTool(SecurityToolTab.LAN)
        },
        QuickModuleItem("Hash & PW Audit", "File MD5/SHA & entropi", Icons.Rounded.Security, cyber.violet, "dash_hash_pw") {
            onOpenSecurityTool(SecurityToolTab.HASH_PW)
        }
    )

    val toolkitModules = listOf(
        QuickModuleItem("Interactive Shell", "${sessions.size} active session(s)", Icons.Rounded.Terminal, cyber.success, "dash_terminal") {
            onOpenTerminal()
        },
        QuickModuleItem("File & Code Editor", "Copy, Zip/Unzip, Edit", Icons.Rounded.FolderOpen, MaterialTheme.colorScheme.primary, "dash_files") {
            onOpenWorkspaceTab(WorkspaceTab.FILES)
        },
        QuickModuleItem("Reports & Export", "${scanHistory.size} saved record(s)", Icons.Rounded.Description, cyber.violet, "dash_reports") {
            onOpenWorkspaceTab(WorkspaceTab.REPORTS)
        },
        QuickModuleItem("Learning Center", "Guides & cyber quiz", Icons.Rounded.School, cyber.warning, "dash_learn") {
            onOpenWorkspaceTab(WorkspaceTab.LEARN)
        },
        QuickModuleItem("Diagnostics", "Error & event logs", Icons.Rounded.BugReport, cyber.danger, "dash_diagnostics") {
            onOpenWorkspaceTab(WorkspaceTab.LOGS)
        },
        QuickModuleItem("Settings", "Theme & timeouts", Icons.Rounded.Settings, MaterialTheme.colorScheme.onSurfaceVariant, "dash_settings") {
            onOpenWorkspaceTab(WorkspaceTab.SETTINGS)
        }
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Command Banner
        item {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_cyber_hero_1798720186456)
            } else null

            Surface(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    AsyncImage(
                        model = R.drawable.img_cyber_hero_1798720186456,
                        contentDescription = "Hacker Toolkit command center backdrop",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xBB080C12),
                                        Color(0xEE080C12)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "HACKER TOOLKIT",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Mini Computer & Authorized Security Suite",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { viewModel.refreshDashboardTelemetry() },
                                modifier = Modifier.testTag("dashboard_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val score = deviceAudit?.securityScore ?: 0
                            StatusBadge(
                                label = "SCORE $score/100",
                                status = when {
                                    score >= 80 -> CheckStatus.PASS
                                    score >= 60 -> CheckStatus.WARN
                                    else -> CheckStatus.INFO
                                }
                            )
                            battery?.let { b ->
                                StatusBadge(
                                    label = "BAT ${b.levelPercent}%",
                                    status = if (b.levelPercent >= 25) CheckStatus.PASS else CheckStatus.WARN
                                )
                            }
                            StatusBadge(
                                label = networkInfo?.transportType?.uppercase(Locale.US) ?: "PROBING",
                                status = if (networkInfo?.isConnected == true) CheckStatus.PASS else CheckStatus.WARN
                            )
                        }
                    }
                }
            }
        }

        // Real-time Telemetry Strip
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Live System & Network Posture",
                    subtitle = "Real-time telemetry from Android OS & Linux sandbox",
                    icon = Icons.Rounded.Security
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMiniTile(
                        label = "Device / API",
                        value = deviceAudit?.let { "${it.model} • API ${it.sdkInt}" } ?: "Scanning...",
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMiniTile(
                        label = "RAM Free / Total",
                        value = deviceAudit?.let { "${it.availableRamMb}/${it.totalRamMb} MB" } ?: "Reading...",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMiniTile(
                        label = "Local IPv4",
                        value = networkInfo?.ipv4Addresses?.firstOrNull()?.substringBefore("/") ?: "Offline",
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMiniTile(
                        label = "Linux Shell",
                        value = linuxStatus?.let { "${it.availableBinaries.size} binaries ready" } ?: "Initializing",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMiniTile(
                        label = "Wi-Fi Security",
                        value = wifiResult?.securityType ?: "Checking...",
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMiniTile(
                        label = "Battery / Temp",
                        value = battery?.let { "${it.levelPercent}% • ${it.temperatureCelsius}°C" } ?: "Checking...",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Mini PC Modules Grid
        item {
            CyberSectionHeader(
                title = "Mini Computer Tools",
                subtitle = "Browser, JS/Termux, Git, Server 8080, Socket Chat, Hardware & Media"
            )
        }
        items(miniPcModules.chunked(2).size) { rowIdx ->
            val pair = miniPcModules.chunked(2)[rowIdx]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { item ->
                    ModuleActionCard(item = item, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // Security Engine Grid
        item {
            CyberSectionHeader(
                title = "Security Engine & Net Lab",
                subtitle = "Real device, network, ping, HTTP, DNS, port, TLS, Wi-Fi & APK auditing"
            )
        }
        items(securityModules.chunked(2).size) { rowIdx ->
            val pair = securityModules.chunked(2)[rowIdx]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { item ->
                    ModuleActionCard(item = item, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // Core & Advanced Toolkit Grid
        item {
            CyberSectionHeader(
                title = "Shell, Workspace & Learning",
                subtitle = "Multi-session terminal, file manager, report export & diagnostics"
            )
        }
        items(toolkitModules.chunked(2).size) { rowIdx ->
            val pair = toolkitModules.chunked(2)[rowIdx]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { item ->
                    ModuleActionCard(item = item, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // Recent Scan History Preview
        item {
            CyberCard(onClick = { onOpenWorkspaceTab(WorkspaceTab.REPORTS) }) {
                CyberSectionHeader(
                    title = "Recent Scan Activity",
                    subtitle = "Tap to generate or export full security reports",
                    icon = Icons.Rounded.History
                )
                Spacer(Modifier.height(8.dp))
                if (scanHistory.isEmpty()) {
                    Text(
                        text = "No saved scans yet. Run any Security Engine module to automatically log findings here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
                    scanHistory.take(4).forEach { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${rec.scanType} • ${rec.target}",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = rec.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = sdf.format(Date(rec.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMiniTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ModuleActionCard(
    item: QuickModuleItem,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = item.onClick,
        modifier = modifier.testTag(item.tag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = item.tint.copy(alpha = 0.14f),
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = item.tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
