package com.example.ui.screens.workspace

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AccentPreset
import com.example.engine.learn.LearningCenterData
import com.example.engine.learn.LearningModule
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LearningCenterPanel(
    onRunCommandInTerminal: (String) -> Unit
) {
    var activeModule by remember { mutableStateOf<LearningModule?>(null) }
    var completedIds by remember { mutableStateOf(setOf<String>()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Cybersecurity Learning Center",
                    subtitle = "${completedIds.size}/${LearningCenterData.modules.size} modules completed • Defensive & ethical guides",
                    icon = Icons.Rounded.School
                )
            }
        }

        items(LearningCenterData.modules, key = { it.id }) { mod ->
            val done = mod.id in completedIds
            CyberCard(onClick = { activeModule = mod }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(
                        label = mod.category,
                        status = if (done) CheckStatus.PASS else CheckStatus.INFO
                    )
                    Text("${mod.readMinutes} min read", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(mod.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (done) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Completed",
                            tint = LocalCyberColors.current.success
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    mod.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    activeModule?.let { mod ->
        var selectedOption by remember(mod.id) { mutableIntStateOf(-1) }
        var submitted by remember(mod.id) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { activeModule = null },
            title = { Text(mod.title) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(mod.summary, style = MaterialTheme.typography.bodySmall)
                    }
                    item {
                        Text("Key Concepts", style = MaterialTheme.typography.titleSmall)
                        mod.keyConcepts.forEach { c ->
                            Text("• $c", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    item {
                        Text("Hands-On Checklist", style = MaterialTheme.typography.titleSmall)
                        mod.practicalChecklist.forEach { c ->
                            Text("✓ $c", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    mod.recommendedCommand?.let { cmd ->
                        item {
                            OutlinedButton(
                                onClick = {
                                    activeModule = null
                                    onRunCommandInTerminal(cmd)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Run '$cmd' in Terminal")
                            }
                        }
                    }
                    item {
                        Text("Knowledge Check", style = MaterialTheme.typography.titleSmall)
                        Text(mod.quiz.question, style = MaterialTheme.typography.bodySmall)
                        mod.quiz.options.forEachIndexed { idx, opt ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedOption == idx,
                                    onClick = {
                                        selectedOption = idx
                                        submitted = false
                                    }
                                )
                                Text(opt, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                        }
                        if (selectedOption >= 0) {
                            Button(
                                onClick = {
                                    submitted = true
                                    if (selectedOption == mod.quiz.correctIndex) {
                                        completedIds = completedIds + mod.id
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Check Answer")
                            }
                        }
                        if (submitted) {
                            val correct = selectedOption == mod.quiz.correctIndex
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (correct) "Correct! ${mod.quiz.explanation}" else "Try again: ${mod.quiz.explanation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (correct) LocalCyberColors.current.success else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeModule = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun DiagnosticsPanel(viewModel: ToolkitViewModel) {
    val logs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var levelFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(logs, levelFilter) {
        if (levelFilter == "ALL") logs else logs.filter { it.level == levelFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Diagnostics & Error Logging",
                    subtitle = "Structured runtime events, exceptions & audit traces (${logs.size} entries)",
                    icon = Icons.Rounded.BugReport
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL", "INFO", "WARN", "ERROR").forEach { lvl ->
                        FilterChip(
                            selected = levelFilter == lvl,
                            onClick = { levelFilter = lvl },
                            label = { Text(lvl) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val dump = filtered.joinToString("\n") {
                                "[${it.level}] ${it.tag}: ${it.message}" + (it.stackTrace?.let { st -> "\n$st" } ?: "")
                            }.ifBlank { "No diagnostic logs recorded." }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Hacker Toolkit Diagnostics Log")
                                putExtra(Intent.EXTRA_TEXT, dump)
                            }
                            context.startActivity(Intent.createChooser(send, "Share Diagnostics Log"))
                        },
                        enabled = filtered.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Share Logs")
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearDiagnostics() },
                        enabled = logs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostics_clear_button")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Logs")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        "No diagnostic events matching filter '$levelFilter'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
            items(filtered, key = { it.id }) { log ->
                CyberCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[${log.tag}]",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatusBadge(
                            label = log.level,
                            status = when (log.level) {
                                "ERROR" -> CheckStatus.FAIL
                                "WARN" -> CheckStatus.WARN
                                else -> CheckStatus.INFO
                            }
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(log.message, style = MaterialTheme.typography.bodySmall)
                    if (!log.stackTrace.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = log.stackTrace.take(300),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        sdf.format(Date(log.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPanel(viewModel: ToolkitViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Appearance & Theme",
                    subtitle = "Dark Cyber Premium palette and accent configuration",
                    icon = Icons.Rounded.Settings
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "Dark Cyber Mode",
                    subtitle = "Deep obsidian dark theme optimized for console & security telemetry",
                    checked = settings.darkTheme,
                    testTag = "settings_dark_theme_switch",
                    onCheckedChange = { viewModel.setDarkTheme(it) }
                )
                Spacer(Modifier.height(8.dp))
                Text("Accent Color Preset", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.accentPreset == preset,
                            onClick = { viewModel.setAccentPreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }
        }

        item {
            CyberCard {
                Text("Terminal & Engine Tuning", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Terminal Font Size: ${settings.terminalFontSizeSp} sp",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = settings.terminalFontSizeSp.toFloat(),
                    onValueChange = { viewModel.setTerminalFontSize(it.roundToInt()) },
                    valueRange = 10f..20f,
                    steps = 9
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "TCP Port Probe Timeout: ${settings.portTimeoutMs} ms",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = settings.portTimeoutMs.toFloat(),
                    onValueChange = { viewModel.setPortTimeoutMs((it / 50f).roundToInt() * 50) },
                    valueRange = 200f..2500f
                )
                Spacer(Modifier.height(6.dp))
                Text("DNS-over-HTTPS Provider", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.dnsServer == "1.1.1.1",
                        onClick = { viewModel.setDnsServer("1.1.1.1") },
                        label = { Text("Cloudflare (1.1.1.1)") }
                    )
                    FilterChip(
                        selected = settings.dnsServer == "8.8.8.8",
                        onClick = { viewModel.setDnsServer("8.8.8.8") },
                        label = { Text("Google (8.8.8.8)") }
                    )
                }
            }
        }

        item {
            CyberCard {
                Text("Workflow & Persistence", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Auto-Save Scan History",
                    subtitle = "Automatically store completed security audits in local database",
                    checked = settings.autoSaveScans,
                    testTag = "settings_autosave_switch",
                    onCheckedChange = { viewModel.setAutoSaveScans(it) }
                )
                SettingToggleRow(
                    title = "Verbose Diagnostic Logging",
                    subtitle = "Capture info and warning events for troubleshooting",
                    checked = settings.verboseDiagnostics,
                    testTag = "settings_verbose_switch",
                    onCheckedChange = { viewModel.setVerboseDiagnostics(it) }
                )
                SettingToggleRow(
                    title = "Pre-check Authorized Scope",
                    subtitle = "Pre-select authorization confirmation in Port & LAN tools (only for owned/lab assets)",
                    checked = settings.authorizationConfirmedDefault,
                    testTag = "settings_auth_default_switch",
                    onCheckedChange = { viewModel.setAuthorizationDefault(it) }
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
