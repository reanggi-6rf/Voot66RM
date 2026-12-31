package com.example.ui.screens.minipc

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.alarm.ToolkitNotificationHelper
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlarmsPanel(viewModel: ToolkitViewModel) {
    val alarms by viewModel.scheduledAlarms.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var title by remember { mutableStateOf("Security Check Reminder") }
    var message by remember { mutableStateOf("Waktunya cek server & laporan harian.") }
    var delaySecStr by remember { mutableStateOf("15") }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            ToolkitNotificationHelper.showNotification(context, 1001, title, message)
                .onSuccess { viewModel.emitToast("Notifikasi dikirim") }
                .onFailure { viewModel.emitToast("Gagal: ${it.message}") }
        } else {
            viewModel.emitToast("Izin POST_NOTIFICATIONS ditolak.")
        }
    }

    val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Notifikasi & Alarm Terjadwal",
                    subtitle = "NotificationCompat & AlarmManager asli Android",
                    icon = Icons.Rounded.Alarm
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Pesan Notifikasi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = delaySecStr, onValueChange = { delaySecStr = it }, label = { Text("Timer / Delay (detik dari sekarang)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (ok) {
                                    ToolkitNotificationHelper.showNotification(context, (System.currentTimeMillis() % 10000).toInt(), title, message)
                                    viewModel.emitToast("Notifikasi dikirim")
                                } else {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                ToolkitNotificationHelper.showNotification(context, (System.currentTimeMillis() % 10000).toInt(), title, message)
                                viewModel.emitToast("Notifikasi dikirim")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Kirim Sekarang")
                    }
                    Button(
                        onClick = {
                            val sec = delaySecStr.toLongOrNull()?.coerceIn(3L, 86400L * 30) ?: 15L
                            val trigger = System.currentTimeMillis() + sec * 1000L
                            viewModel.scheduleAlarm(title, message, trigger)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("alarm_schedule_button")
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Set Alarm")
                    }
                }
            }
        }

        if (alarms.isEmpty()) {
            item {
                CyberCard {
                    Text("Belum ada alarm atau tugas terjadwal.", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(alarms, key = { it.id }) { alarm ->
                CyberCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alarm.title, style = MaterialTheme.typography.titleSmall)
                            Text(alarm.message, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Target: ${sdf.format(Date(alarm.triggerAtMillis))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { viewModel.cancelAndDeleteAlarm(alarm) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Batalkan alarm")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniServerPanel(
    viewModel: ToolkitViewModel,
    onOpenInBrowser: (String) -> Unit
) {
    val state by viewModel.miniServerState.collectAsStateWithLifecycle()
    var portStr by remember { mutableStateOf("8080") }
    val localIp = remember(state.isRunning) { viewModel.container.miniHttpServer.getLocalIpv4() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Mini HTTP Server (ServerSocket)",
                    subtitle = "Melayani file dari linux_env/www/ ke browser HP lain di Wi-Fi yang sama",
                    icon = Icons.Rounded.Dns
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = portStr,
                    onValueChange = { portStr = it },
                    label = { Text("Port TCP (default 8080)") },
                    singleLine = true,
                    enabled = !state.isRunning,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!state.isRunning) {
                        Button(
                            onClick = {
                                val p = portStr.toIntOrNull()?.takeIf { it in 1024..65535 } ?: 8080
                                viewModel.startMiniServer(p)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_start_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Start Server")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopMiniServer() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Stop Server")
                        }
                        OutlinedButton(
                            onClick = { onOpenInBrowser("http://127.0.0.1:${state.port}/") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Buka di Browser") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                StatusBadge(
                    label = if (state.isRunning) "LISTENING" else "STOPPED",
                    status = if (state.isRunning) CheckStatus.PASS else CheckStatus.INFO
                )
                Spacer(Modifier.height(6.dp))
                KeyValueRow("URL Lokal (Wi-Fi)", "http://$localIp:${if (state.isRunning) state.port else (portStr.toIntOrNull() ?: 8080)}/", true)
                KeyValueRow("Root Folder", viewModel.container.fileManager.wwwDir.absolutePath, true)
                state.error?.let {
                    Text("Error: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Log Request Masuk (${state.logs.size})", style = MaterialTheme.typography.titleMedium)
                if (state.logs.isNotEmpty()) {
                    OutlinedButton(onClick = { viewModel.clearMiniServerLogs() }) { Text("Clear") }
                }
            }
        }
        items(state.logs) { log ->
            CyberCard {
                Text(
                    "${log.timestamp}  [${log.statusCode}]  ${log.method} ${log.path}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.primary
                )
                Text("Client: ${log.clientIp}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun SocketChatPanel(viewModel: ToolkitViewModel) {
    val state by viewModel.socketChatState.collectAsStateWithLifecycle()
    val cyber = LocalCyberColors.current

    var mode by remember { mutableStateOf("TCP") } // TCP, HTTP
    var host by remember { mutableStateOf("127.0.0.1") }
    var portStr by remember { mutableStateOf("8080") }
    var httpUrl by remember { mutableStateOf("http://127.0.0.1:8080/") }
    var message by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Chat ke Server (Socket & HTTP)",
                    subtitle = "Koneksi TCP Socket mentah atau HttpURLConnection ke host & port pilihan Anda",
                    icon = Icons.Rounded.Chat
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == "TCP", onClick = { mode = "TCP" }, label = { Text("TCP Socket") })
                    FilterChip(selected = mode == "HTTP", onClick = { mode = "HTTP" }, label = { Text("HTTP Msg") })
                }
                Spacer(Modifier.height(6.dp))
                if (mode == "TCP") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host/IP") }, singleLine = true, modifier = Modifier.weight(0.7f))
                        OutlinedTextField(value = portStr, onValueChange = { portStr = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(0.3f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!state.isConnected) {
                            Button(
                                onClick = { viewModel.connectSocketTcp(host, portStr.toIntOrNull() ?: 8080) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Connect TCP") }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.disconnectSocketTcp() },
                                modifier = Modifier.weight(1f)
                            ) { Text("Disconnect") }
                        }
                        OutlinedButton(onClick = { viewModel.clearSocketMessages() }) { Text("Clear") }
                    }
                } else {
                    OutlinedTextField(value = httpUrl, onValueChange = { httpUrl = it }, label = { Text("Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Pesan / Payload") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (mode == "TCP") {
                                viewModel.sendSocketTcp(message)
                            } else {
                                viewModel.sendSocketHttp(httpUrl, if (message.isBlank()) "GET" else "POST", message)
                            }
                            message = ""
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }

        items(state.messages) { m ->
            CyberCard {
                val color = when (m.direction) {
                    "SENT" -> MaterialTheme.colorScheme.primary
                    "RECV" -> cyber.success
                    "ERR" -> cyber.danger
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    "${m.timestamp} [${m.direction}]",
                    style = MaterialTheme.typography.labelSmall,
                    color = color
                )
                Text(
                    m.text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun ApkInstallerPanel(viewModel: ToolkitViewModel) {
    val apkFiles by viewModel.apkFiles.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val canInstall = remember(apkFiles) { viewModel.container.fileManager.canInstallApks() }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importApkFromUri(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Install APK Asli",
                    subtitle = "Membuka installer resmi Android via FileProvider (user wajib konfirmasi sendiri)",
                    icon = Icons.Rounded.Android,
                    trailing = {
                        IconButton(onClick = { viewModel.refreshApkFiles() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh APK list")
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                StatusBadge(
                    label = if (canInstall) "IZIN INSTALL AKTIF" else "IZIN UNKNOWN APPS BELUM AKTIF",
                    status = if (canInstall) CheckStatus.PASS else CheckStatus.WARN
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Pilih File .APK")
                    }
                    if (!canInstall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        OutlinedButton(
                            onClick = {
                                viewModel.container.fileManager.createInstallUnknownAppsSettingsIntent()?.let {
                                    context.startActivity(it)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Buka Izin") }
                    }
                }
            }
        }

        if (apkFiles.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        "Belum ada file .apk di workspace/Download. Klik 'Pilih File .APK' atau download dari Net Lab.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            items(apkFiles, key = { it.path }) { apk ->
                CyberCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Android, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(apk.name, style = MaterialTheme.typography.titleSmall)
                            Text("${apk.sizeBytes / 1024} KB • ${apk.path}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        Button(onClick = {
                            if (!viewModel.container.fileManager.canInstallApks()) {
                                viewModel.container.fileManager.createInstallUnknownAppsSettingsIntent()?.let {
                                    context.startActivity(it)
                                }
                                viewModel.emitToast("Aktifkan izin 'Install unknown apps' untuk Hacker Toolkit terlebih dahulu.")
                            } else {
                                viewModel.container.fileManager.createInstallApkIntent(File(apk.path))
                                    .onSuccess { context.startActivity(it) }
                                    .onFailure { viewModel.emitToast("Error installer: ${it.message}") }
                            }
                        }) { Text("Install") }
                    }
                }
            }
        }
    }
}
