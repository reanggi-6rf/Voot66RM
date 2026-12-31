package com.example.ui.screens.workspace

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Note
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.FavoriteCommandEntity
import com.example.data.local.NoteEntity
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesAndDbPanel(
    viewModel: ToolkitViewModel,
    onRunCommandInTerminal: (String) -> Unit
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteCommands.collectAsStateWithLifecycle()
    val history by viewModel.commandHistory.collectAsStateWithLifecycle()

    var section by remember { mutableStateOf("NOTES") } // NOTES, FAVS, HISTORY
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var showNewNote by remember { mutableStateOf(false) }
    var editingFav by remember { mutableStateOf<FavoriteCommandEntity?>(null) }
    var showNewFav by remember { mutableStateOf(false) }
    var editingHistory by remember { mutableStateOf<CommandHistoryEntity?>(null) }

    val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "SQLite Database (Room)",
                    subtitle = "Catatan (${notes.size}) • Favorit (${favorites.size}) • Riwayat (${history.size})",
                    icon = Icons.Rounded.Storage
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = section == "NOTES", onClick = { section = "NOTES" }, label = { Text("Catatan") })
                    FilterChip(selected = section == "FAVS", onClick = { section = "FAVS" }, label = { Text("Favorit CLI") })
                    FilterChip(selected = section == "HISTORY", onClick = { section = "HISTORY" }, label = { Text("Riwayat") })
                }
            }
        }

        when (section) {
            "NOTES" -> {
                item {
                    Button(
                        onClick = { showNewNote = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("db_add_note_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Catatan Baru")
                    }
                }
                if (notes.isEmpty()) {
                    item {
                        CyberCard {
                            Text("Belum ada catatan di database SQLite.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    items(notes, key = { it.id }) { note ->
                        CyberCard(onClick = { editingNote = note }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Note, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(note.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        note.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                    Text(
                                        "${note.category} • ${sdf.format(Date(note.updatedAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { editingNote = note }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit catatan")
                                }
                                IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus catatan")
                                }
                            }
                        }
                    }
                }
            }

            "FAVS" -> {
                item {
                    Button(
                        onClick = { showNewFav = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("db_add_fav_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Perintah Favorit")
                    }
                }
                if (favorites.isEmpty()) {
                    item {
                        CyberCard {
                            Text("Belum ada perintah favorit tersimpan.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    items(favorites, key = { it.id }) { fav ->
                        CyberCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(fav.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        fav.command,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (fav.description.isNotBlank()) {
                                        Text(fav.description, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                IconButton(onClick = { onRunCommandInTerminal(fav.command) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Jalankan di Terminal")
                                }
                                IconButton(onClick = { editingFav = fav }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit favorit")
                                }
                                IconButton(onClick = { viewModel.deleteFavoriteCommand(fav.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus favorit")
                                }
                            }
                        }
                    }
                }
            }

            "HISTORY" -> {
                if (history.isEmpty()) {
                    item {
                        CyberCard {
                            Text("Riwayat terminal masih kosong.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    items(history, key = { it.id }) { h ->
                        CyberCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        h.command,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "${h.sessionName} • exit:${h.exitCode} • ${h.durationMs}ms • ${sdf.format(Date(h.timestamp))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onRunCommandInTerminal(h.command) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Run ulang")
                                }
                                IconButton(onClick = { editingHistory = h }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit riwayat")
                                }
                                IconButton(onClick = { viewModel.deleteCommandHistoryItem(h.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus riwayat")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewNote || editingNote != null) {
        val target = editingNote
        var title by remember(target?.id) { mutableStateOf(target?.title ?: "") }
        var category by remember(target?.id) { mutableStateOf(target?.category ?: "General") }
        var content by remember(target?.id) { mutableStateOf(target?.content ?: "") }
        AlertDialog(
            onDismissRequest = {
                showNewNote = false
                editingNote = null
            },
            title = { Text(if (target == null) "Catatan Baru" else "Edit Catatan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Isi Catatan") }, minLines = 4, maxLines = 8)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (target == null) viewModel.addNote(title, content, category)
                    else viewModel.updateNote(target.copy(title = title, content = content, category = category))
                    showNewNote = false
                    editingNote = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewNote = false
                    editingNote = null
                }) { Text("Batal") }
            }
        )
    }

    if (showNewFav || editingFav != null) {
        val target = editingFav
        var label by remember(target?.id) { mutableStateOf(target?.label ?: "") }
        var cmd by remember(target?.id) { mutableStateOf(target?.command ?: "") }
        var desc by remember(target?.id) { mutableStateOf(target?.description ?: "") }
        AlertDialog(
            onDismissRequest = {
                showNewFav = false
                editingFav = null
            },
            title = { Text(if (target == null) "Perintah Favorit Baru" else "Edit Perintah Favorit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, singleLine = true)
                    OutlinedTextField(
                        value = cmd,
                        onValueChange = { cmd = it },
                        label = { Text("Perintah Shell") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi (opsional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (cmd.isNotBlank()) {
                        if (target == null) viewModel.addFavoriteCommand(label, cmd, desc)
                        else viewModel.updateFavoriteCommand(target.copy(label = label, command = cmd, description = desc))
                    }
                    showNewFav = false
                    editingFav = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewFav = false
                    editingFav = null
                }) { Text("Batal") }
            }
        )
    }

    editingHistory?.let { h ->
        var cmdText by remember(h.id) { mutableStateOf(h.command) }
        AlertDialog(
            onDismissRequest = { editingHistory = null },
            title = { Text("Edit Riwayat Perintah") },
            text = {
                OutlinedTextField(
                    value = cmdText,
                    onValueChange = { cmdText = it },
                    label = { Text("Perintah") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (cmdText.isNotBlank()) {
                        viewModel.updateCommandHistoryItem(h.copy(command = cmdText))
                    }
                    editingHistory = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { editingHistory = null }) { Text("Batal") }
            }
        )
    }
}
