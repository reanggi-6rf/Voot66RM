package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Javascript
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.files.FileInspectionDetails
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors

private class CyberCodeHighlightTransformation(private val ext: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val annotated = buildAnnotatedString {
            append(raw)
            val kwColor = Color(0xFF38BDF8)
            val strColor = Color(0xFF34D399)
            val commentColor = Color(0xFF64748B)
            val numColor = Color(0xFFFBBF24)
            val keyColor = Color(0xFFA78BFA)

            val keywords = when (ext) {
                "py" -> listOf("def", "class", "import", "from", "return", "if", "elif", "else", "for", "while", "in", "try", "except", "with", "as", "True", "False", "None", "print")
                "kt", "kts" -> listOf("package", "import", "fun", "val", "var", "class", "object", "data", "return", "if", "else", "when", "for", "while", "try", "catch", "null", "true", "false", "override", "private", "suspend")
                "js" -> listOf("function", "const", "let", "var", "return", "if", "else", "for", "while", "try", "catch", "async", "await", "true", "false", "null", "console", "new")
                "sh" -> listOf("echo", "if", "then", "else", "fi", "for", "do", "done", "while", "case", "esac", "export", "cd", "exit")
                else -> emptyList()
            }

            if (keywords.isNotEmpty()) {
                val pattern = Regex("\\b(${keywords.joinToString("|")})\\b")
                pattern.findAll(raw).forEach { m ->
                    addStyle(SpanStyle(color = kwColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
                }
            }

            if (ext == "html" || ext == "htm" || ext == "xml") {
                Regex("</?[a-zA-Z0-9-]+|\\s*/?>").findAll(raw).forEach { m ->
                    addStyle(SpanStyle(color = kwColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
                }
            }

            if (ext == "json") {
                Regex("\"[^\"]+\"\\s*:").findAll(raw).forEach { m ->
                    addStyle(SpanStyle(color = keyColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last)
                }
            }

            Regex("\\b\\d+(\\.\\d+)?\\b").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = numColor), m.range.first, m.range.last + 1)
            }

            Regex("\"[^\"\\n]*\"|'[^'\\n]*'").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = strColor), m.range.first, m.range.last + 1)
            }

            val commentRegex = when (ext) {
                "py", "sh" -> Regex("#[^\\n]*")
                "html", "htm", "xml" -> Regex("<!--[\\s\\S]*?-->")
                else -> Regex("//[^\\n]*|/\\*[\\s\\S]*?\\*/")
            }
            commentRegex.findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = commentColor), m.range.first, m.range.last + 1)
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

@Composable
fun CodeEditorDialog(
    details: FileInspectionDetails,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onRunInTermux: (String) -> Unit,
    onRunInJsRunner: (String) -> Unit,
    onPreviewHtmlInBrowser: (String) -> Unit
) {
    val ext = details.item.name.substringAfterLast('.', "").lowercase()
    var code by remember(details.item.path, details.textPreview) {
        mutableStateOf(details.textPreview ?: "")
    }
    val hasChanges = code != (details.textPreview ?: "")
    val cyber = LocalCyberColors.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${details.item.name}${if (hasChanges) " *" else ""}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${ext.uppercase().ifBlank { "FILE" }} • ${details.item.sizeBytes} B • SHA256: ${details.sha256.take(14)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                    }
                }

                // Quick action bar for runnable formats
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onSave(code) },
                        enabled = details.isEditableText
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan")
                    }
                    if (ext == "py" || ext == "sh") {
                        AssistChip(
                            onClick = {
                                onSave(code)
                                onRunInTermux(details.item.path)
                            },
                            leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                            label = { Text("Run di Termux") }
                        )
                    }
                    if (ext == "js") {
                        AssistChip(
                            onClick = { onRunInJsRunner(code) },
                            leadingIcon = { Icon(Icons.Rounded.Javascript, contentDescription = null) },
                            label = { Text("Run JS (WebView)") }
                        )
                    }
                    if (ext == "html" || ext == "htm") {
                        AssistChip(
                            onClick = {
                                onSave(code)
                                onPreviewHtmlInBrowser("file://${details.item.path}")
                            },
                            leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                            label = { Text("Buka di Browser") }
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Code surface with line numbers
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = cyber.terminalBg,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    if (!details.isEditableText) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("File biner atau terlalu besar (>512 KB).", style = MaterialTheme.typography.titleSmall)
                            KeyValueRow("Path", details.item.path, true)
                            KeyValueRow("MD5", details.md5, true)
                            KeyValueRow("SHA-256", details.sha256, true)
                        }
                    } else {
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        val lineCount = remember(code) { code.count { it == '\n' } + 1 }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(vScroll)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = (1..lineCount).joinToString("\n"),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                lineHeight = 19.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            BasicTextField(
                                value = code,
                                onValueChange = { code = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(hScroll),
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    lineHeight = 19.sp,
                                    color = cyber.terminalText
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                visualTransformation = remember(ext) { CyberCodeHighlightTransformation(ext) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
