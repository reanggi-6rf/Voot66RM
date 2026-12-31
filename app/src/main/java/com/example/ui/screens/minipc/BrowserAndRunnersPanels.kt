package com.example.ui.screens.minipc

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Javascript
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.security.CheckStatus
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalCyberColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniBrowserPanel(viewModel: ToolkitViewModel) {
    val pendingUrl by viewModel.pendingBrowserUrl.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var urlBar by remember { mutableStateOf("https://example.com") }
    var currentUrl by remember { mutableStateOf("https://example.com") }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isLoading = true
                    errorMsg = null
                    url?.let {
                        currentUrl = it
                        urlBar = it
                    }
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    url?.let {
                        currentUrl = it
                        urlBar = it
                    }
                }
                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        errorMsg = "Error ${error?.errorCode}: ${error?.description}"
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = newProgress
                }
            }
            loadUrl("https://example.com")
        }
    }

    LaunchedEffect(pendingUrl) {
        val next = viewModel.consumeBrowserUrl()
        if (!next.isNullOrBlank()) {
            urlBar = next
            webView.loadUrl(next)
        }
    }

    DisposableEffect(Unit) {
        onDispose { webView.destroy() }
    }

    fun navigate(raw: String) {
        val clean = raw.trim()
        val normalized = when {
            clean.startsWith("http://", true) || clean.startsWith("https://", true) || clean.startsWith("file://", true) -> clean
            else -> "https://$clean"
        }
        errorMsg = null
        webView.loadUrl(normalized)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (webView.canGoBack()) webView.goBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            IconButton(onClick = { if (webView.canGoForward()) webView.goForward() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
            }
            OutlinedTextField(
                value = urlBar,
                onValueChange = { urlBar = it },
                modifier = Modifier
                    .weight(1f)
                    .testTag("browser_url_input"),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    if (currentUrl.startsWith("https://")) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "HTTPS",
                            tint = LocalCyberColors.current.success
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigate(urlBar) })
            )
            IconButton(onClick = { if (isLoading) webView.stopLoading() else webView.reload() }) {
                Icon(
                    if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    contentDescription = if (isLoading) "Stop" else "Refresh"
                )
            }
        }

        if (isLoading && progress < 100) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }
        errorMsg?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        AndroidView(
            factory = { webView },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RunnersPanel(viewModel: ToolkitViewModel) {
    val pendingJs by viewModel.pendingJsCode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val cyber = LocalCyberColors.current

    var mode by remember { mutableStateOf("JS") } // JS, PYTHON, BASH
    var jsCode by remember {
        mutableStateOf(
            """
            const nums = [12, 24, 36, 48];
            const sum = nums.reduce((a, b) => a + b, 0);
            console.log("Sum:", sum);
            "Hasil JS: " + sum + " (Date: " + new Date().toISOString() + ")";
            """.trimIndent()
        )
    }
    var pyCode by remember { mutableStateOf("import platform, sys\nprint('Python:', sys.version)\nprint('OS:', platform.platform())") }
    var bashCode by remember { mutableStateOf("uname -a && ls -la") }

    val jsLogs = remember { mutableStateListOf<String>() }
    var jsResult by remember { mutableStateOf("") }
    var termuxFeedback by remember { mutableStateOf<String?>(null) }

    val hiddenWebView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(cm: ConsoleMessage): Boolean {
                    jsLogs += "[${cm.messageLevel()}] ${cm.message()}"
                    return true
                }
            }
            loadData("<html><body></body></html>", "text/html", "UTF-8")
        }
    }

    LaunchedEffect(pendingJs) {
        val code = viewModel.consumeJsCode()
        if (!code.isNullOrBlank()) {
            mode = "JS"
            jsCode = code
        }
    }

    DisposableEffect(Unit) {
        onDispose { hiddenWebView.destroy() }
    }

    val termuxInstalled = remember { viewModel.container.termux.isTermuxInstalled() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard {
                CyberSectionHeader(
                    title = "JavaScript, Python & Bash Runners",
                    subtitle = "JS asli via WebView evaluateJavascript • Python/Bash via Intent Termux",
                    icon = Icons.Rounded.Code
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == "JS", onClick = { mode = "JS" }, label = { Text("JavaScript") })
                    FilterChip(selected = mode == "PYTHON", onClick = { mode = "PYTHON" }, label = { Text("Python (Termux)") })
                    FilterChip(selected = mode == "BASH", onClick = { mode = "BASH" }, label = { Text("Bash (Termux)") })
                }
            }
        }

        if (mode == "JS") {
            item {
                CyberCard {
                    OutlinedTextField(
                        value = jsCode,
                        onValueChange = { jsCode = it },
                        label = { Text("Kode JavaScript") },
                        minLines = 6,
                        maxLines = 14,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("js_runner_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            jsLogs.clear()
                            val wrapped = "(function(){ try { return String(eval(${org.json.JSONObject.quote(jsCode)})); } catch(e) { return 'Error: ' + e.toString(); } })();"
                            hiddenWebView.evaluateJavascript(wrapped) { ret ->
                                jsResult = ret?.trim('"')
                                    ?.replace("\\n", "\n")
                                    ?.replace("\\\"", "\"")
                                    ?: "null"
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("js_runner_execute_button")
                    ) {
                        Icon(Icons.Rounded.Javascript, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Jalankan JavaScript Asli")
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cyber.terminalBg,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Console & Return Output:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            jsLogs.forEach { log ->
                                Text(log, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = cyber.success)
                            }
                            if (jsResult.isNotBlank()) {
                                Text("=> $jsResult", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = cyber.terminalText)
                            }
                        }
                    }
                }
            }
        } else {
            item {
                CyberCard {
                    StatusBadge(
                        label = if (termuxInstalled) "TERMUX TERDETEKSI" else "TERMUX TIDAK TERPASANG",
                        status = if (termuxInstalled) CheckStatus.PASS else CheckStatus.FAIL
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Catatan jujur: Python/Bash penuh memerlukan aplikasi Termux (com.termux) terpasang dengan konfigurasi allow-external-apps=true di ~/.termux/termux.properties.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    if (mode == "PYTHON") {
                        OutlinedTextField(
                            value = pyCode,
                            onValueChange = { pyCode = it },
                            label = { Text("Kode Python 3") },
                            minLines = 5,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val res = viewModel.runInTermuxPython(pyCode)
                                termuxFeedback = res.message
                                viewModel.emitToast(res.message)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Jalankan Python di Termux")
                        }
                    } else {
                        OutlinedTextField(
                            value = bashCode,
                            onValueChange = { bashCode = it },
                            label = { Text("Perintah Bash") },
                            minLines = 3,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val res = viewModel.runInTermuxBash(bashCode)
                                    termuxFeedback = res.message
                                    viewModel.emitToast(res.message)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Run di Termux")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.executeTerminalCommand(bashCode)
                                    viewModel.emitToast("Dijalankan di Terminal internal (/system/bin/sh)")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Run Lokal (/sh)")
                            }
                        }
                    }
                    termuxFeedback?.let { msg ->
                        Spacer(Modifier.height(8.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
