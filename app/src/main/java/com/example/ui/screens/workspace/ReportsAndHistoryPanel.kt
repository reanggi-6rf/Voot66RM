package com.example.ui.screens.workspace

import android.content.Intent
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ScanRecordEntity
import com.example.engine.report.ReportFormat
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsAndHistoryPanel(viewModel: ToolkitViewModel) {
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedIds by remember(scanHistory) {
        mutableStateOf(scanHistory.map { it.id }.toSet())
    }
    var selectedFormat by remember { mutableStateOf(ReportFormat.MARKDOWN) }
    var auditorNote by remember { mutableStateOf("") }
    var previewReport by remember { mutableStateOf<String?>(null) }
    var inspectedRecord by remember { mutableStateOf<ScanRecordEntity?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            val chosen = scanHistory.filter { it.id in selectedIds }
            val text = viewModel.buildReport(chosen, selectedFormat, auditorNote)
            viewModel.exportReportToUri(uri, text)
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
                    title = "Security Report Generator & Export",
                    subtitle = "Combine saved audit results into Markdown, Text, or JSON reports",
                    icon = Icons.Rounded.Description
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = auditorNote,
                    onValueChange = { auditorNote = it },
                    label = { Text("Auditor / Engagement Note (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val chosenRecords = scanHistory.filter { it.id in selectedIds }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            previewReport = viewModel.buildReport(chosenRecords, selectedFormat, auditorNote)
                        },
                        enabled = scanHistory.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_generate_button")
                    ) {
                        Text("Preview (${chosenRecords.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            val text = viewModel.buildReport(chosenRecords, selectedFormat, auditorNote)
                            viewModel.saveReportToWorkspace(text, selectedFormat)
                        },
                        enabled = chosenRecords.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Save Local")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            createDocumentLauncher.launch("hacker_toolkit_report_$stamp.${selectedFormat.extension}")
                        },
                        enabled = chosenRecords.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_export_saf_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Export File")
                    }
                    OutlinedButton(
                        onClick = {
                            val text = viewModel.buildReport(chosenRecords, selectedFormat, auditorNote)
                            val shareIntent = viewModel.createShareReportIntent(text, selectedFormat)
                            context.startActivity(Intent.createChooser(shareIntent, "Share Security Report"))
                        },
                        enabled = chosenRecords.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("report_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Riwayat Audit (${scanHistory.size})", style = MaterialTheme.typography.titleMedium)
                if (scanHistory.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == scanHistory.size) emptySet()
                                else scanHistory.map { it.id }.toSet()
                            }
                        ) {
                            Text(if (selectedIds.size == scanHistory.size) "Batal Semua" else "Pilih Semua")
                        }
                        TextButton(onClick = { viewModel.clearScanHistory() }) {
                            Text("Hapus")
                        }
                    }
                }
            }
        }

        if (scanHistory.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        "No scan records yet. Run Device Audit, DNS Lookup, Port Check, URL Checker, Wi-Fi Scan, App Analyzer, or LAN Scan to record history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            items(scanHistory, key = { it.id }) { rec ->
                CyberCard(onClick = { inspectedRecord = rec }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rec.id in selectedIds,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + rec.id else selectedIds - rec.id
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(rec.scanType, style = MaterialTheme.typography.titleSmall)
                                StatusBadge(
                                    label = rec.severity,
                                    status = when (rec.severity) {
                                        "SAFE" -> CheckStatus.PASS
                                        "WARN" -> CheckStatus.WARN
                                        "HIGH" -> CheckStatus.FAIL
                                        else -> CheckStatus.INFO
                                    }
                                )
                            }
                            Text(
                                rec.target,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(rec.summary, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${sdf.format(Date(rec.timestamp))} • ${rec.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.deleteScanRecord(rec.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete record")
                        }
                    }
                }
            }
        }
    }

    previewReport?.let { content ->
        AlertDialog(
            onDismissRequest = { previewReport = null },
            title = { Text("Report Preview (${selectedFormat.label})") },
            text = {
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    item {
                        Text(
                            text = content,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val shareIntent = viewModel.createShareReportIntent(content, selectedFormat)
                    context.startActivity(Intent.createChooser(shareIntent, "Share Security Report"))
                }) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { previewReport = null }) { Text("Close") }
            }
        )
    }

    inspectedRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { inspectedRecord = null },
            title = { Text("${rec.scanType}: ${rec.target}") },
            text = {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    item {
                        Text(
                            text = rec.rawReportMarkdown,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedRecord = null }) { Text("Close") }
            }
        )
    }
}
