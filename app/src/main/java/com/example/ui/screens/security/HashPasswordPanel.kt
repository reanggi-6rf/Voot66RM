package com.example.ui.screens.security

import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.security.CheckStatus
import com.example.engine.tools.MathAndCryptoEngine
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HashPasswordPanel(viewModel: ToolkitViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cyber = LocalCyberColors.current

    val fileHashResult by viewModel.fileHashResult.collectAsStateWithLifecycle()
    val isHashingFile by viewModel.isHashingFile.collectAsStateWithLifecycle()

    var expectedHash by remember { mutableStateOf("") }
    var textToHash by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }

    var pwLen by remember { mutableFloatStateOf(20f) }
    var useUpper by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var generatedPw by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "file_audit"
            viewModel.hashFileFromUri(context, uri, name)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Real File Hash MD5 / SHA-1 / SHA-256
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Hash File Asli (MD5 / SHA-1 / SHA-256)",
                    subtitle = "Verifikasi integritas file APK, dokumen, atau archive secara streaming",
                    icon = Icons.Rounded.Fingerprint
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    enabled = !isHashingFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hash_pick_file_button")
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHashingFile) "Menghitung Hash..." else "Pilih File untuk di-Hash")
                }
                if (isHashingFile) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                fileHashResult?.let { (name, res) ->
                    Spacer(Modifier.height(10.dp))
                    Text("File: $name (${res.bytesProcessed} bytes)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    KeyValueRow("MD5", res.md5, true)
                    KeyValueRow("SHA-1", res.sha1, true)
                    KeyValueRow("SHA-256", res.sha256, true)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = expectedHash,
                        onValueChange = { expectedHash = it },
                        label = { Text("Bandingkan dengan hash referensi (opsional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (expectedHash.isNotBlank()) {
                        val clean = expectedHash.trim().lowercase(Locale.US)
                        val matchAlgo = when (clean) {
                            res.md5 -> "COCOK (MD5)"
                            res.sha1 -> "COCOK (SHA-1)"
                            res.sha256 -> "COCOK (SHA-256)"
                            else -> null
                        }
                        Spacer(Modifier.height(6.dp))
                        StatusBadge(
                            label = matchAlgo ?: "TIDAK COCOK!",
                            status = if (matchAlgo != null) CheckStatus.PASS else CheckStatus.FAIL
                        )
                    }
                }
            }
        }

        // Quick Text Hash
        item {
            CyberCard {
                Text("Hash Teks Cepat", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = textToHash,
                    onValueChange = { textToHash = it },
                    label = { Text("Masukkan teks") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (textToHash.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    val md5 = remember(textToHash) { MathAndCryptoEngine.computeHash(textToHash, "MD5") }
                    val sha256 = remember(textToHash) { MathAndCryptoEngine.computeHash(textToHash, "SHA-256") }
                    KeyValueRow("MD5", md5, true)
                    KeyValueRow("SHA-256", sha256, true)
                }
            }
        }

        // Password Strength & Entropy Calculator
        item {
            val strength = remember(passwordInput) { MathAndCryptoEngine.analyzePasswordStrength(passwordInput) }
            CyberCard {
                CyberSectionHeader(
                    title = "Cek Kekuatan Password (Entropi)",
                    subtitle = "Dihitung lokal menggunakan Shannon & pool entropy — tidak dikirim ke server",
                    icon = Icons.Rounded.Password
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Uji password Anda (lokal)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pw_strength_input")
                )
                if (passwordInput.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Skor: ${strength.scorePercent}%", style = MaterialTheme.typography.titleSmall)
                        StatusBadge(
                            label = strength.label,
                            status = when {
                                strength.scorePercent >= 75 -> CheckStatus.PASS
                                strength.scorePercent >= 45 -> CheckStatus.WARN
                                else -> CheckStatus.FAIL
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { strength.scorePercent / 100f },
                        color = when {
                            strength.scorePercent >= 75 -> cyber.success
                            strength.scorePercent >= 45 -> cyber.warning
                            else -> cyber.danger
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("Panjang / Pool", "${strength.length} kar / ${strength.poolSize} simbol", true)
                    KeyValueRow("Pool Entropy", "${"%.1f".format(Locale.US, strength.poolEntropyBits)} bit", true)
                    KeyValueRow("Shannon Entropy", "${"%.1f".format(Locale.US, strength.shannonEntropyBits)} bit", true)
                    KeyValueRow("Estimasi Offline (10^10/dtk)", strength.estimatedCrackTimeOffline, false)
                    Spacer(Modifier.height(6.dp))
                    strength.suggestions.forEach { tip ->
                        Text("• $tip", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // SecureRandom Password Generator
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Generator Password (SecureRandom)",
                    subtitle = "Acak kriptografis CSPRNG bawaan Java/Android",
                    icon = Icons.Rounded.Key
                )
                Spacer(Modifier.height(6.dp))
                Text("Panjang: ${pwLen.roundToInt()} karakter", style = MaterialTheme.typography.bodySmall)
                Slider(value = pwLen, onValueChange = { pwLen = it }, valueRange = 8f..64f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useUpper, onCheckedChange = { useUpper = it })
                    Text("A-Z")
                    Checkbox(checked = useDigits, onCheckedChange = { useDigits = it })
                    Text("0-9")
                    Checkbox(checked = useSymbols, onCheckedChange = { useSymbols = it })
                    Text("!@#")
                }
                Button(
                    onClick = {
                        generatedPw = MathAndCryptoEngine.generatePassword(
                            length = pwLen.roundToInt(),
                            useUpper = useUpper,
                            useLower = true,
                            useDigits = useDigits,
                            useSymbols = useSymbols
                        )
                        passwordInput = generatedPw
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("security_gen_password_button")
                ) { Text("Generate Password Aman") }
                if (generatedPw.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            generatedPw,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(generatedPw))
                            viewModel.emitToast("Password disalin")
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin password")
                        }
                    }
                }
            }
        }
    }
}
