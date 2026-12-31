package com.example.ui.screens.minipc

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.tools.MathAndCryptoEngine
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GitClonePanel(
    viewModel: ToolkitViewModel,
    onOpenRepoInFiles: (String) -> Unit
) {
    val status by viewModel.gitStatus.collectAsStateWithLifecycle()
    val busy by viewModel.isGitBusy.collectAsStateWithLifecycle()
    val lastCloned by viewModel.lastClonedRepo.collectAsStateWithLifecycle()
    val repos by viewModel.clonedRepos.collectAsStateWithLifecycle()

    var repoUrl by remember { mutableStateOf("https://github.com/octocat/Hello-World.git") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Git Clone (JGit Asli)",
                    subtitle = "Clone repository publik GitHub/HTTPS langsung ke workspace aplikasi",
                    icon = Icons.Rounded.CloudDownload
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    label = { Text("URL Repository Git Publik") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("git_url_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.cloneGitRepo(repoUrl) },
                    enabled = !busy && repoUrl.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("git_clone_button")
                ) {
                    Text(if (busy) "Cloning..." else "Clone Repository")
                }
                if (busy) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = if (status.startsWith("Error")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        lastCloned?.let { cloned ->
            item {
                CyberCard(onClick = { onOpenRepoInFiles(cloned.localPath) }) {
                    Text("Hasil Clone: ${cloned.repoName}", style = MaterialTheme.typography.titleMedium)
                    KeyValueRow("Branch", cloned.branch, true)
                    KeyValueRow("Commit", cloned.latestCommit, true)
                    KeyValueRow("Folder", cloned.localPath, true)
                    Spacer(Modifier.height(6.dp))
                    Text("Daftar File (${cloned.fileList.size}):", style = MaterialTheme.typography.labelMedium)
                    cloned.fileList.take(25).forEach { f ->
                        Text("• $f", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily))
                    }
                }
            }
        }

        item {
            Text("Repository Tersimpan (${repos.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(repos, key = { it.absolutePath }) { repoDir ->
            CyberCard(onClick = { onOpenRepoInFiles(repoDir.absolutePath) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(repoDir.name, style = MaterialTheme.typography.titleSmall)
                        Text(repoDir.absolutePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalcAndCryptoPanel(viewModel: ToolkitViewModel) {
    val clipboard = LocalClipboardManager.current
    var tab by remember { mutableStateOf("CALC") } // CALC, CONVERT, CRYPTO

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "Kalkulator, Converter & Kriptografi",
                    subtitle = "Parser matematika asli, konversi satuan/kurs manual, MD5/SHA-256, Base64, SecureRandom",
                    icon = Icons.Rounded.Calculate
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == "CALC", onClick = { tab = "CALC" }, label = { Text("Kalkulator") })
                    FilterChip(selected = tab == "CONVERT", onClick = { tab = "CONVERT" }, label = { Text("Converter") })
                    FilterChip(selected = tab == "CRYPTO", onClick = { tab = "CRYPTO" }, label = { Text("Hash/Crypto") })
                }
            }
        }

        when (tab) {
            "CALC" -> item {
                var expr by remember { mutableStateOf("(125 * 4) + sqrt(144)") }
                var calcOut by remember { mutableStateOf("") }
                CyberCard {
                    OutlinedTextField(
                        value = expr,
                        onValueChange = { expr = it },
                        label = { Text("Ekspresi (+ - * / % ^ sqrt sin cos tan log ln pi e)") },
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_expr_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("+", "-", "*", "/", "^", "(", ")", "sqrt(", "sin(", "pi").forEach { sym ->
                            FilterChip(selected = false, onClick = { expr += sym }, label = { Text(sym) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            MathAndCryptoEngine.evaluateExpression(expr)
                                .onSuccess { v ->
                                    calcOut = if (v == v.toLong().toDouble()) v.toLong().toString()
                                    else String.format(Locale.US, "%.8f", v).trimEnd('0').trimEnd('.')
                                }
                                .onFailure { calcOut = "Error: ${it.message}" }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_eval_button")
                    ) { Text("Hitung (=)") }
                    if (calcOut.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "= $calcOut",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            "CONVERT" -> item {
                var cat by remember { mutableStateOf(MathAndCryptoEngine.UnitCategory.LENGTH) }
                var amountStr by remember { mutableStateOf("10") }
                var fromUnit by remember(cat) { mutableStateOf(cat.units.first().first) }
                var toUnit by remember(cat) { mutableStateOf(cat.units.last().first) }

                var tempStr by remember { mutableStateOf("25") }
                var tempFrom by remember { mutableStateOf("C") }
                var tempTo by remember { mutableStateOf("F") }

                var curAmount by remember { mutableStateOf("100") }
                var curRate by remember { mutableStateOf("") }

                CyberCard {
                    Text("Konversi Satuan", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MathAndCryptoEngine.UnitCategory.entries.forEach { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
                        }
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Nilai") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Dari:", style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cat.units.forEach { (u, _) ->
                            FilterChip(selected = fromUnit == u, onClick = { fromUnit = u }, label = { Text(u) })
                        }
                    }
                    Text("Ke:", style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cat.units.forEach { (u, _) ->
                            FilterChip(selected = toUnit == u, onClick = { toUnit = u }, label = { Text(u) })
                        }
                    }
                    val valNum = amountStr.toDoubleOrNull()
                    if (valNum != null) {
                        val res = MathAndCryptoEngine.convertUnit(valNum, cat, fromUnit, toUnit)
                        Text(
                            text = "$valNum $fromUnit = ${String.format(Locale.US, "%.6f", res).trimEnd('0').trimEnd('.')} $toUnit",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                CyberCard {
                    Text("Konversi Suhu", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = tempStr, onValueChange = { tempStr = it }, label = { Text("Suhu") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("C", "F", "K").forEach { u -> FilterChip(selected = tempFrom == u, onClick = { tempFrom = u }, label = { Text("Dari $u") }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("C", "F", "K").forEach { u -> FilterChip(selected = tempTo == u, onClick = { tempTo = u }, label = { Text("Ke $u") }) }
                    }
                    tempStr.toDoubleOrNull()?.let { tv ->
                        val res = MathAndCryptoEngine.convertTemperature(tv, tempFrom, tempTo)
                        Text(
                            "$tv °$tempFrom = ${String.format(Locale.US, "%.2f", res)} °$tempTo",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                CyberCard {
                    Text("Konversi Mata Uang (Kurs Manual)", style = MaterialTheme.typography.titleMedium)
                    Text("Tanpa angka karangan — masukkan kurs real pilihan Anda.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = curAmount, onValueChange = { curAmount = it }, label = { Text("Jumlah") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = curRate, onValueChange = { curRate = it }, label = { Text("Kurs Manual (mis. 16250)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val a = curAmount.toDoubleOrNull()
                    val r = curRate.toDoubleOrNull()
                    if (a != null && r != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Hasil: ${String.format(Locale.US, "%,.2f", a * r)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            "CRYPTO" -> item {
                var inputText by remember { mutableStateOf("HackerToolkit") }
                var b64Output by remember { mutableStateOf("") }
                var pwLen by remember { mutableFloatStateOf(20f) }
                var useUpper by remember { mutableStateOf(true) }
                var useDigits by remember { mutableStateOf(true) }
                var useSymbols by remember { mutableStateOf(true) }
                var generatedPw by remember { mutableStateOf("") }

                CyberCard {
                    CyberSectionHeader(title = "MessageDigest Hash & Base64", icon = Icons.Rounded.Lock)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("Teks Input") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    val md5 = remember(inputText) { MathAndCryptoEngine.computeHash(inputText, "MD5") }
                    val sha1 = remember(inputText) { MathAndCryptoEngine.computeHash(inputText, "SHA-1") }
                    val sha256 = remember(inputText) { MathAndCryptoEngine.computeHash(inputText, "SHA-256") }
                    KeyValueRow("MD5", md5, true)
                    KeyValueRow("SHA-1", sha1, true)
                    KeyValueRow("SHA-256", sha256, true)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { b64Output = MathAndCryptoEngine.base64Encode(inputText) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Base64 Encode") }
                        OutlinedButton(
                            onClick = {
                                MathAndCryptoEngine.base64Decode(inputText)
                                    .onSuccess { b64Output = it }
                                    .onFailure { b64Output = "Error: ${it.message}" }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Base64 Decode") }
                    }
                    if (b64Output.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                b64Output,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(b64Output))
                                viewModel.emitToast("Disalin")
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                CyberCard {
                    CyberSectionHeader(title = "Password Generator (SecureRandom)", icon = Icons.Rounded.Key)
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
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("crypto_gen_password_button")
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
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy password")
                            }
                        }
                    }
                }
            }
        }
    }
}
