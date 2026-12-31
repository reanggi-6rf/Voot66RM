package com.example.ui.screens.workspace

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.engine.files.WorkspaceFileItem
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CodeEditorDialog
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FileManagerPanel(
    viewModel: ToolkitViewModel,
    onOpenBrowserUrl: (String) -> Unit = {},
    onOpenJsRunner: (String) -> Unit = {}
) {
    val currentDir by viewModel.currentDirPath.collectAsStateWithLifecycle()
    val files by viewModel.files.collectAsStateWithLifecycle()
    val inspected by viewModel.inspectedFile.collectAsStateWithLifecycle()
    val clipboardPath by viewModel.clipboardPath.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WorkspaceFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkspaceFileItem?>(null) }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importFileFromUri(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "File Manager & Archive",
                    subtitle = currentDir,
                    icon = Icons.Rounded.Folder,
                    trailing = {
                        Row {
                            if (clipboardPath != null) {
                                IconButton(
                                    onClick = { viewModel.pasteClipboardHere() },
                                    modifier = Modifier.testTag("files_paste_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentPaste,
                                        contentDescription = "Paste copied item",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.navigateUpDirectory() },
                                modifier = Modifier.testTag("files_up_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up directory")
                            }
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    viewModel.getWorkspaceRoots().forEach { (label, path) ->
                        AssistChip(
                            onClick = { viewModel.navigateToDirectory(path) },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showNewFolderDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("files_new_folder_button")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Folder")
                    }
                    OutlinedButton(
                        onClick = { showNewFileDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("files_new_file_button")
                    ) {
                        Icon(Icons.Rounded.NoteAdd, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("File")
                    }
                    OutlinedButton(
                        onClick = { importPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("files_import_button")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                }
                if (clipboardPath != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Clipboard: ${File(clipboardPath!!).name} — pindah folder lalu tekan Paste",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (files.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        text = "Folder kosong. Buat file/skrip, impor file, atau gunakan fitur Clone Git / Downloader.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            items(files, key = { it.path }) { item ->
                val ext = item.name.substringAfterLast('.', "").lowercase()
                var menuExpanded by remember { mutableStateOf(false) }

                CyberCard(
                    onClick = {
                        when {
                            item.isDirectory -> viewModel.navigateToDirectory(item.path)
                            ext == "zip" -> viewModel.unzipFileItem(item.path)
                            ext == "apk" -> {
                                if (!viewModel.container.fileManager.canInstallApks()) {
                                    viewModel.container.fileManager.createInstallUnknownAppsSettingsIntent()?.let {
                                        context.startActivity(it)
                                    }
                                    viewModel.emitToast("Izinkan 'Install unknown apps' untuk Hacker Toolkit lalu coba lagi.")
                                } else {
                                    viewModel.container.fileManager.createInstallApkIntent(File(item.path))
                                        .onSuccess { context.startActivity(it) }
                                        .onFailure { viewModel.emitToast("Gagal buka installer: ${it.message}") }
                                }
                            }
                            else -> viewModel.inspectFile(item.path)
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val icon = when {
                            item.isDirectory -> Icons.Rounded.Folder
                            ext == "zip" -> Icons.Rounded.FolderZip
                            ext == "apk" -> Icons.Rounded.Android
                            else -> Icons.Rounded.Description
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = when {
                                item.isDirectory -> MaterialTheme.colorScheme.primary
                                ext == "apk" -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            val meta = if (item.isDirectory) {
                                "${item.permissions} • ${item.childCount} item"
                            } else {
                                "${item.permissions} • ${formatBytes(item.sizeBytes)} • ${sdf.format(Date(item.lastModified))}"
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Opsi file")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (!item.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Buka di Editor") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.inspectFile(item.path)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Copy") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.copyToClipboard(item.path)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    renameTarget = item
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Compress (.zip)") },
                                leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.zipFileItem(item.path)
                                }
                            )
                            if (ext == "zip" && !item.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Extract ZIP") },
                                    leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.unzipFileItem(item.path)
                                    }
                                )
                            }
                            if (!item.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        runCatching {
                                            val uri = viewModel.container.fileManager.getUriForFile(File(item.path))
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "*/*"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(send, "Share ${item.name}"))
                                        }.onFailure {
                                            viewModel.emitToast("Share gagal: ${it.message}")
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Hapus") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    deleteTarget = item
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Buat Folder Baru") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Folder") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createFolder(name)
                    showNewFolderDialog = false
                }) { Text("Buat") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showNewFileDialog) {
        var name by remember { mutableStateOf("script.py") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Buat File / Kode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama file (.txt .py .html .kt .json .js .sh)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Isi") },
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createFile(name, body)
                    showNewFileDialog = false
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Batal") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.path) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nama Baru") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameFileItem(target.path, newName)
                    renameTarget = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Batal") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus ${target.name}?") },
            text = { Text("Item ini akan dihapus permanen dari penyimpanan.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteFileItem(target.path)
                    deleteTarget = null
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Batal") }
            }
        )
    }

    inspected?.let { details ->
        CodeEditorDialog(
            details = details,
            onDismiss = { viewModel.closeFileInspection() },
            onSave = { content -> viewModel.saveInspectedFile(details.item.path, content) },
            onRunInTermux = { path ->
                val res = viewModel.runScriptInTermux(path)
                viewModel.emitToast(res.message)
            },
            onRunInJsRunner = { code ->
                viewModel.closeFileInspection()
                onOpenJsRunner(code)
            },
            onPreviewHtmlInBrowser = { fileUrl ->
                viewModel.closeFileInspection()
                onOpenBrowserUrl(fileUrl)
            }
        )
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
