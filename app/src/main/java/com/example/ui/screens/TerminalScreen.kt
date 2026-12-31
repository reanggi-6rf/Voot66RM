package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.linux.LineKind
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TerminalScreen(
    viewModel: ToolkitViewModel
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val commandHistory by viewModel.commandHistory.collectAsStateWithLifecycle()
    val linuxEnv by viewModel.linuxEnvStatus.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val activeSession = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
    val cyber = LocalCyberColors.current

    var commandInput by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showLinuxSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    LaunchedEffect(activeSession?.lines?.size) {
        val count = activeSession?.lines?.size ?: 0
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Session Manager Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                sessions.forEach { session ->
                    val selected = session.id == activeSession?.id
                    InputChip(
                        selected = selected,
                        onClick = { viewModel.selectTerminalSession(session.id) },
                        label = {
                            Text(
                                text = session.name,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        trailingIcon = if (sessions.size > 1) {
                            {
                                IconButton(
                                    onClick = { viewModel.closeTerminalSession(session.id) },
                                    modifier = Modifier
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close ${session.name}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null,
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
                IconButton(
                    onClick = { viewModel.createTerminalSession() },
                    modifier = Modifier.testTag("terminal_new_session_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "New terminal session")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        renameText = activeSession?.name ?: ""
                        showRenameDialog = true
                    },
                    modifier = Modifier.testTag("terminal_rename_session_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename session")
                }
                IconButton(
                    onClick = {
                        viewModel.refreshLinuxEnv()
                        showLinuxSheet = true
                    },
                    modifier = Modifier.testTag("terminal_linux_env_button")
                ) {
                    Icon(Icons.Rounded.DeveloperBoard, contentDescription = "Linux environment")
                }
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.testTag("terminal_history_button")
                ) {
                    Icon(Icons.Rounded.History, contentDescription = "Command history")
                }
                IconButton(
                    onClick = { viewModel.clearActiveTerminal() },
                    modifier = Modifier.testTag("terminal_clear_button")
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = "Clear terminal")
                }
            }
        }

        // Terminal Working Dir & Exit Status Bar
        if (activeSession != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "cwd: ${activeSession.workingDir}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                Text(
                    text = if (activeSession.isRunning) "RUNNING..." else "exit:${activeSession.lastExitCode}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (activeSession.isRunning) cyber.warning
                    else if (activeSession.lastExitCode == 0) cyber.success else cyber.danger
                )
            }
        }

        // Interactive Terminal Output Buffer
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = cyber.terminalBg,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(activeSession?.lines.orEmpty(), key = { it.id }) { line ->
                        val color = when (line.kind) {
                            LineKind.COMMAND -> MaterialTheme.colorScheme.primary
                            LineKind.STDERR -> cyber.danger
                            LineKind.SUCCESS -> cyber.success
                            LineKind.SYSTEM -> Color(0xFF94A3B8)
                            LineKind.STDOUT -> cyber.terminalText
                        }
                        Text(
                            text = line.text,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = settings.terminalFontSizeSp.sp,
                            lineHeight = (settings.terminalFontSizeSp + 5).sp,
                            color = color
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Quick Command & Favorite Commands Chips
        val favorites by viewModel.favoriteCommands.collectAsStateWithLifecycle()
        val quickCmds = listOf("help", "sysinfo", "netinfo", "ping 8.8.8.8", "dns example.com", "whois example.com", "portcheck 127.0.0.1 80,443,8080", "wifi", "tools", "ls -la")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(
                onClick = {
                    val toRun = commandInput.trim().ifBlank { "uname -a" }
                    val res = viewModel.runInTermuxBash(toRun)
                    viewModel.emitToast(res.message)
                },
                label = {
                    Text(
                        text = "Termux",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            )
            favorites.forEach { fav ->
                AssistChip(
                    onClick = { viewModel.executeTerminalCommand(fav.command) },
                    label = {
                        Text(
                            text = "★ ${fav.label}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                )
            }
            quickCmds.forEach { q ->
                AssistChip(
                    onClick = { viewModel.executeTerminalCommand(q) },
                    label = {
                        Text(
                            text = q,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Command Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input"),
                placeholder = {
                    Text(
                        "Enter command (e.g. uname -a, ls, sysinfo)...",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        val toRun = commandInput.trim()
                        if (toRun.isNotEmpty()) {
                            commandInput = ""
                            viewModel.executeTerminalCommand(toRun)
                        }
                    }
                )
            )

            if (activeSession?.isRunning == true) {
                FilledIconButton(
                    onClick = { viewModel.stopTerminalCommand() },
                    modifier = Modifier.testTag("terminal_stop_button")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop running command")
                }
            } else {
                FilledIconButton(
                    onClick = {
                        val toRun = commandInput.trim()
                        if (toRun.isNotEmpty()) {
                            commandInput = ""
                            viewModel.executeTerminalCommand(toRun)
                        }
                    },
                    modifier = Modifier.testTag("terminal_execute_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Execute command")
                }
            }
        }
    }

    // Rename Session Dialog
    if (showRenameDialog && activeSession != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Terminal Session") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Session Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameTerminalSession(activeSession.id, renameText)
                        showRenameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Command History Bottom Sheet
    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Command History (${commandHistory.size})", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { viewModel.clearCommandHistory() }) {
                        Text("Clear All")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (commandHistory.isEmpty()) {
                    Text(
                        "No commands executed yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    val sdf = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
                    LazyColumn(
                        modifier = Modifier.height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(commandHistory, key = { it.id }) { item ->
                            CyberCard(
                                onClick = {
                                    commandInput = item.command
                                    showHistorySheet = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.command,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${item.sessionName} • exit:${item.exitCode} • ${item.durationMs}ms • ${sdf.format(Date(item.timestamp))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        showHistorySheet = false
                                        viewModel.executeTerminalCommand(item.command)
                                    }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Re-run command")
                                    }
                                    IconButton(onClick = { viewModel.deleteCommandHistoryItem(item.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete history entry")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Linux Environment Bottom Sheet
    if (showLinuxSheet) {
        ModalBottomSheet(onDismissRequest = { showLinuxSheet = false }) {
            val env = linuxEnv
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Android Linux Environment", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Native /system/bin/sh & Toybox sandboxed POSIX runtime",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (env != null) {
                    item {
                        CyberCard {
                            KeyValueRow("Shell Binary", "${env.shellBinary} (${if (env.shellExists) "Ready" else "Missing"})", true)
                            KeyValueRow("Toybox", env.toyboxVersion, true)
                            KeyValueRow("Kernel", env.kernelRelease, true)
                            KeyValueRow("Architecture", env.architecture, true)
                            KeyValueRow("Home Dir", env.homeDir, true)
                        }
                    }
                    item {
                        Text("Workspace Shell Scripts", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            env.sampleScripts.forEach { script ->
                                AssistChip(
                                    onClick = {
                                        showLinuxSheet = false
                                        viewModel.executeTerminalCommand("sh ../scripts/$script")
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text(script, fontFamily = JetBrainsMonoFamily) }
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            "Detected POSIX / Toybox Utilities (${env.availableBinaries.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = env.availableBinaries.joinToString("  •  "),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}
