package com.example.ui.screens.security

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Public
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetLabPanel(viewModel: ToolkitViewModel) {
    val pingResult by viewModel.pingResult.collectAsStateWithLifecycle()
    val publicIp by viewModel.publicIp.collectAsStateWithLifecycle()
    val httpResp by viewModel.httpResponse.collectAsStateWithLifecycle()
    val downloadRes by viewModel.downloadResult.collectAsStateWithLifecycle()
    val loading by viewModel.isNetLabLoading.collectAsStateWithLifecycle()

    var pingHost by remember { mutableStateOf("8.8.8.8") }
    var httpUrl by remember { mutableStateOf("https://httpbin.org/get") }
    var httpMethod by remember { mutableStateOf("GET") }
    var httpHeaders by remember { mutableStateOf("Accept: application/json") }
    var httpBody by remember { mutableStateOf("{\"hello\":\"hacker_toolkit\"}") }
    var downloadUrl by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (loading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // Public IP (api.ipify.org)
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "IP Publik Asli (api.ipify.org)",
                    subtitle = "Mengambil alamat IP publik nyata melalui HTTPS",
                    icon = Icons.Rounded.Public,
                    trailing = {
                        Button(
                            onClick = { viewModel.fetchPublicIp() },
                            enabled = !loading,
                            modifier = Modifier.testTag("netlab_public_ip_button")
                        ) { Text("Cek IP") }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = publicIp ?: "Tekan 'Cek IP' untuk mengambil IP publik dari https://api.ipify.org",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Real Ping
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Ping Asli (/system/bin/ping)",
                    subtitle = "Eksekusi ICMP asli dengan fallback InetAddress.isReachable",
                    icon = Icons.Rounded.NetworkPing
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = pingHost,
                        onValueChange = { pingHost = it },
                        label = { Text("Host / IP") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("netlab_ping_input")
                    )
                    Button(
                        onClick = { viewModel.runPing(pingHost) },
                        enabled = !loading && pingHost.isNotBlank(),
                        modifier = Modifier.testTag("netlab_ping_button")
                    ) { Text("Ping") }
                }
                pingResult?.let { r ->
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatusBadge(
                            label = "EXIT ${r.exitCode}",
                            status = if (r.exitCode == 0) CheckStatus.PASS else CheckStatus.WARN
                        )
                        Text("${r.methodUsed} • ${r.latencyMs}ms", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = r.output,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Real File Downloader
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Download File Asli dari URL",
                    subtitle = "Menyimpan file ke folder Download workspace aplikasi",
                    icon = Icons.Rounded.Download
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = downloadUrl,
                    onValueChange = { downloadUrl = it },
                    label = { Text("URL File (https://...)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.downloadFile(downloadUrl) },
                    enabled = !loading && downloadUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Download & Simpan")
                }
                downloadRes?.let { dl ->
                    Spacer(Modifier.height(6.dp))
                    KeyValueRow("File", dl.savedFile.absolutePath, true)
                    KeyValueRow("Ukuran", "${dl.bytesDownloaded} bytes (${dl.durationMs}ms)", true)
                    KeyValueRow("Content-Type", dl.contentType ?: "-", true)
                }
            }
        }

        // Real HTTP GET/POST Client
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "HTTP GET / POST Client Asli",
                    subtitle = "Kirim request HTTP/HTTPS nyata & tampilkan respon asli",
                    icon = Icons.Rounded.Http
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("GET", "POST", "PUT", "DELETE", "HEAD").forEach { m ->
                        FilterChip(
                            selected = httpMethod == m,
                            onClick = { httpMethod = m },
                            label = { Text(m) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = httpUrl,
                    onValueChange = { httpUrl = it },
                    label = { Text("URL Endpoint") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = httpHeaders,
                    onValueChange = { httpHeaders = it },
                    label = { Text("Headers (Key: Value per baris)") },
                    minLines = 2,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                if (httpMethod in listOf("POST", "PUT", "DELETE")) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = httpBody,
                        onValueChange = { httpBody = it },
                        label = { Text("Request Body") },
                        minLines = 2,
                        maxLines = 6,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.sendHttpRequest(httpUrl, httpMethod, httpHeaders, httpBody) },
                    enabled = !loading && httpUrl.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("netlab_http_send_button")
                ) { Text("Kirim $httpMethod Request") }

                httpResp?.let { resp ->
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            label = "HTTP ${resp.statusCode} ${resp.statusMessage}",
                            status = when (resp.statusCode) {
                                in 200..299 -> CheckStatus.PASS
                                in 300..399 -> CheckStatus.INFO
                                0 -> CheckStatus.FAIL
                                else -> CheckStatus.WARN
                            }
                        )
                        Text("${resp.latencyMs}ms", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (resp.error != null) {
                        Text(resp.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    } else {
                        if (resp.headers.isNotEmpty()) {
                            Text("Headers:", style = MaterialTheme.typography.labelMedium)
                            Text(
                                resp.headers.entries.take(10).joinToString("\n") { "${it.key}: ${it.value}" },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Text("Response Body:", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = resp.body.take(4000).ifBlank { "(empty body)" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
