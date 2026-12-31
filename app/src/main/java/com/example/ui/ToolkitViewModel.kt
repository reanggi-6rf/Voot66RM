package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccentPreset
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.FavoriteCommandEntity
import com.example.data.local.NoteEntity
import com.example.data.local.ScanRecordEntity
import com.example.data.local.ScheduledAlarmEntity
import com.example.data.local.ToolkitSettings
import com.example.di.AppContainer
import com.example.engine.files.FileInspectionDetails
import com.example.engine.files.WorkspaceFileItem
import com.example.engine.git.ClonedRepoResult
import com.example.engine.hardware.BatteryTelemetry
import com.example.engine.linux.LinuxEnvironmentStatus
import com.example.engine.linux.TerminalSession
import com.example.engine.report.ReportFormat
import com.example.engine.security.AnalyzedAppInfo
import com.example.engine.security.DeviceAuditResult
import com.example.engine.security.DnsLookupResult
import com.example.engine.security.DownloadResult
import com.example.engine.security.HttpClientResponse
import com.example.engine.security.LanScanProgress
import com.example.engine.security.NetworkDiagnosticsResult
import com.example.engine.security.PingResult
import com.example.engine.security.PortCheckerEngine
import com.example.engine.security.PortScanProgress
import com.example.engine.security.UrlSecurityResult
import com.example.engine.security.WhoisResult
import com.example.engine.security.WifiDiagnosticsResult
import com.example.engine.server.MiniServerState
import com.example.engine.server.SocketChatState
import com.example.engine.termux.TermuxLaunchResult
import com.example.engine.tools.FileHashResult
import com.example.engine.tools.MathAndCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class SecurityToolTab(val label: String) {
    DEVICE("Device"),
    NETWORK("Network"),
    NET_LAB("Net Lab"),
    DNS("DNS"),
    PORTS("Ports"),
    URL("URL/TLS"),
    WIFI("Wi-Fi"),
    APPS("Apps"),
    LAN("LAN Scan"),
    HASH_PW("Hash/PW")
}

enum class WorkspaceTab(val label: String) {
    FILES("Files"),
    NOTES("Notes/DB"),
    REPORTS("Reports"),
    LEARN("Learn"),
    LOGS("Diagnostics"),
    SETTINGS("Settings")
}

enum class MiniPcTab(val label: String) {
    BROWSER("Browser"),
    RUNNERS("JS/Termux"),
    GIT("Git"),
    CALC_CRYPTO("Calc/Crypto"),
    HARDWARE("Cam/GPS/Sensor"),
    MEDIA("Media"),
    GALLERY("Gallery"),
    ALARMS("Alarms"),
    SERVER("HTTP Server"),
    SOCKET("Socket Chat"),
    APK("APK Install")
}

class ToolkitViewModel(val container: AppContainer) : ViewModel() {

    val settings: StateFlow<ToolkitSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ToolkitSettings())

    val commandHistory: StateFlow<List<CommandHistoryEntity>> = container.repository.commandHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanHistory: StateFlow<List<ScanRecordEntity>> = container.repository.scanHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val diagnosticLogs: StateFlow<List<DiagnosticLogEntity>> = container.repository.diagnosticLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = container.repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteCommands: StateFlow<List<FavoriteCommandEntity>> = container.repository.favoriteCommands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduledAlarms: StateFlow<List<ScheduledAlarmEntity>> = container.repository.scheduledAlarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<TerminalSession>> = container.linuxEngine.sessions
    val activeSessionId: StateFlow<String> = container.linuxEngine.activeSessionId
    val linuxEnvStatus: StateFlow<LinuxEnvironmentStatus?> = container.linuxEngine.envStatus

    val miniServerState: StateFlow<MiniServerState> = container.miniHttpServer.state
    val socketChatState: StateFlow<SocketChatState> = container.socketChat.state

    private val _selectedSecurityTab = MutableStateFlow(SecurityToolTab.DEVICE)
    val selectedSecurityTab: StateFlow<SecurityToolTab> = _selectedSecurityTab.asStateFlow()

    private val _selectedWorkspaceTab = MutableStateFlow(WorkspaceTab.FILES)
    val selectedWorkspaceTab: StateFlow<WorkspaceTab> = _selectedWorkspaceTab.asStateFlow()

    private val _selectedMiniPcTab = MutableStateFlow(MiniPcTab.BROWSER)
    val selectedMiniPcTab: StateFlow<MiniPcTab> = _selectedMiniPcTab.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    // Cross-screen pending payloads (e.g. open file in Browser / JS Runner / Media / Code Editor)
    private val _pendingBrowserUrl = MutableStateFlow<String?>(null)
    val pendingBrowserUrl: StateFlow<String?> = _pendingBrowserUrl.asStateFlow()

    private val _pendingJsCode = MutableStateFlow<String?>(null)
    val pendingJsCode: StateFlow<String?> = _pendingJsCode.asStateFlow()

    private val _pendingMediaPath = MutableStateFlow<String?>(null)
    val pendingMediaPath: StateFlow<String?> = _pendingMediaPath.asStateFlow()

    // Security Engine States
    private val _deviceAudit = MutableStateFlow<DeviceAuditResult?>(null)
    val deviceAudit: StateFlow<DeviceAuditResult?> = _deviceAudit.asStateFlow()
    private val _isDeviceLoading = MutableStateFlow(false)
    val isDeviceLoading: StateFlow<Boolean> = _isDeviceLoading.asStateFlow()
    private val _batteryTelemetry = MutableStateFlow<BatteryTelemetry?>(null)
    val batteryTelemetry: StateFlow<BatteryTelemetry?> = _batteryTelemetry.asStateFlow()

    private val _networkInfo = MutableStateFlow<NetworkDiagnosticsResult?>(null)
    val networkInfo: StateFlow<NetworkDiagnosticsResult?> = _networkInfo.asStateFlow()
    private val _isNetworkLoading = MutableStateFlow(false)
    val isNetworkLoading: StateFlow<Boolean> = _isNetworkLoading.asStateFlow()

    private val _dnsResult = MutableStateFlow<DnsLookupResult?>(null)
    val dnsResult: StateFlow<DnsLookupResult?> = _dnsResult.asStateFlow()
    private val _isDnsLoading = MutableStateFlow(false)
    val isDnsLoading: StateFlow<Boolean> = _isDnsLoading.asStateFlow()

    private val _portProgress = MutableStateFlow<PortScanProgress?>(null)
    val portProgress: StateFlow<PortScanProgress?> = _portProgress.asStateFlow()
    private var portScanJob: Job? = null

    private val _urlResult = MutableStateFlow<UrlSecurityResult?>(null)
    val urlResult: StateFlow<UrlSecurityResult?> = _urlResult.asStateFlow()
    private val _isUrlLoading = MutableStateFlow(false)
    val isUrlLoading: StateFlow<Boolean> = _isUrlLoading.asStateFlow()

    private val _wifiResult = MutableStateFlow<WifiDiagnosticsResult?>(null)
    val wifiResult: StateFlow<WifiDiagnosticsResult?> = _wifiResult.asStateFlow()
    private val _isWifiLoading = MutableStateFlow(false)
    val isWifiLoading: StateFlow<Boolean> = _isWifiLoading.asStateFlow()

    private val _analyzedApps = MutableStateFlow<List<AnalyzedAppInfo>>(emptyList())
    val analyzedApps: StateFlow<List<AnalyzedAppInfo>> = _analyzedApps.asStateFlow()
    private val _selectedApkAnalysis = MutableStateFlow<AnalyzedAppInfo?>(null)
    val selectedApkAnalysis: StateFlow<AnalyzedAppInfo?> = _selectedApkAnalysis.asStateFlow()
    private val _isAppsLoading = MutableStateFlow(false)
    val isAppsLoading: StateFlow<Boolean> = _isAppsLoading.asStateFlow()

    private val _lanProgress = MutableStateFlow<LanScanProgress?>(null)
    val lanProgress: StateFlow<LanScanProgress?> = _lanProgress.asStateFlow()
    private var lanScanJob: Job? = null

    private val _whoisResult = MutableStateFlow<WhoisResult?>(null)
    val whoisResult: StateFlow<WhoisResult?> = _whoisResult.asStateFlow()
    private val _isWhoisLoading = MutableStateFlow(false)
    val isWhoisLoading: StateFlow<Boolean> = _isWhoisLoading.asStateFlow()

    private val _fileHashResult = MutableStateFlow<Pair<String, FileHashResult>?>(null)
    val fileHashResult: StateFlow<Pair<String, FileHashResult>?> = _fileHashResult.asStateFlow()
    private val _isHashingFile = MutableStateFlow(false)
    val isHashingFile: StateFlow<Boolean> = _isHashingFile.asStateFlow()

    // NetLab States
    private val _pingResult = MutableStateFlow<PingResult?>(null)
    val pingResult: StateFlow<PingResult?> = _pingResult.asStateFlow()
    private val _publicIp = MutableStateFlow<String?>(null)
    val publicIp: StateFlow<String?> = _publicIp.asStateFlow()
    private val _httpResponse = MutableStateFlow<HttpClientResponse?>(null)
    val httpResponse: StateFlow<HttpClientResponse?> = _httpResponse.asStateFlow()
    private val _downloadResult = MutableStateFlow<DownloadResult?>(null)
    val downloadResult: StateFlow<DownloadResult?> = _downloadResult.asStateFlow()
    private val _isNetLabLoading = MutableStateFlow(false)
    val isNetLabLoading: StateFlow<Boolean> = _isNetLabLoading.asStateFlow()

    // Git States
    private val _gitStatus = MutableStateFlow("")
    val gitStatus: StateFlow<String> = _gitStatus.asStateFlow()
    private val _isGitBusy = MutableStateFlow(false)
    val isGitBusy: StateFlow<Boolean> = _isGitBusy.asStateFlow()
    private val _lastClonedRepo = MutableStateFlow<ClonedRepoResult?>(null)
    val lastClonedRepo: StateFlow<ClonedRepoResult?> = _lastClonedRepo.asStateFlow()
    private val _clonedRepos = MutableStateFlow<List<File>>(emptyList())
    val clonedRepos: StateFlow<List<File>> = _clonedRepos.asStateFlow()

    // File Manager State
    private val _currentDirPath = MutableStateFlow(container.linuxEngine.homeDir.absolutePath)
    val currentDirPath: StateFlow<String> = _currentDirPath.asStateFlow()
    private val _files = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val files: StateFlow<List<WorkspaceFileItem>> = _files.asStateFlow()
    private val _inspectedFile = MutableStateFlow<FileInspectionDetails?>(null)
    val inspectedFile: StateFlow<FileInspectionDetails?> = _inspectedFile.asStateFlow()
    private val _clipboardPath = MutableStateFlow<String?>(null)
    val clipboardPath: StateFlow<String?> = _clipboardPath.asStateFlow()

    // Media & Gallery & APK lists
    private val _galleryImages = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val galleryImages: StateFlow<List<WorkspaceFileItem>> = _galleryImages.asStateFlow()
    private val _mediaFiles = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val mediaFiles: StateFlow<List<WorkspaceFileItem>> = _mediaFiles.asStateFlow()
    private val _apkFiles = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val apkFiles: StateFlow<List<WorkspaceFileItem>> = _apkFiles.asStateFlow()

    init {
        refreshDashboardTelemetry()
        refreshLinuxEnv()
        refreshFiles()
        refreshClonedRepos()
        refreshBattery()
    }

    fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }

    fun selectSecurityTab(tab: SecurityToolTab) {
        _selectedSecurityTab.value = tab
    }

    fun selectWorkspaceTab(tab: WorkspaceTab) {
        _selectedWorkspaceTab.value = tab
        if (tab == WorkspaceTab.FILES) refreshFiles()
    }

    fun selectMiniPcTab(tab: MiniPcTab) {
        _selectedMiniPcTab.value = tab
        when (tab) {
            MiniPcTab.GIT -> refreshClonedRepos()
            MiniPcTab.GALLERY -> refreshGallery()
            MiniPcTab.MEDIA -> refreshMediaFiles()
            MiniPcTab.APK -> refreshApkFiles()
            MiniPcTab.HARDWARE -> refreshBattery()
            else -> Unit
        }
    }

    fun queueBrowserUrl(url: String) {
        _pendingBrowserUrl.value = url
    }

    fun consumeBrowserUrl(): String? {
        val v = _pendingBrowserUrl.value
        _pendingBrowserUrl.value = null
        return v
    }

    fun queueJsCode(code: String) {
        _pendingJsCode.value = code
    }

    fun consumeJsCode(): String? {
        val v = _pendingJsCode.value
        _pendingJsCode.value = null
        return v
    }

    fun queueMediaPath(path: String) {
        _pendingMediaPath.value = path
    }

    fun consumeMediaPath(): String? {
        val v = _pendingMediaPath.value
        _pendingMediaPath.value = null
        return v
    }

    fun refreshDashboardTelemetry() {
        runDeviceAudit(saveToHistory = false)
        runNetworkInspection(saveToHistory = false)
        refreshWifiInfo()
        refreshBattery()
    }

    fun refreshBattery() {
        _batteryTelemetry.value = runCatching { container.hardware.readBatteryTelemetry() }.getOrNull()
    }

    // --- Device Audit ---
    fun runDeviceAudit(saveToHistory: Boolean = settings.value.autoSaveScans) {
        viewModelScope.launch {
            _isDeviceLoading.value = true
            val t0 = System.currentTimeMillis()
            runCatching {
                val res = container.deviceAuditor.runAudit()
                _deviceAudit.value = res
                if (saveToHistory) {
                    container.repository.saveScanRecord(
                        scanType = "Device Audit",
                        target = "${res.manufacturer} ${res.model}",
                        summary = "Score ${res.securityScore}/100 | Android ${res.androidVersion} | SELinux: ${res.selinuxStatus}",
                        severity = if (res.securityScore >= 80) "SAFE" else if (res.securityScore >= 60) "WARN" else "HIGH",
                        rawReportMarkdown = res.toMarkdownReport(),
                        durationMs = System.currentTimeMillis() - t0
                    )
                }
            }.onFailure {
                container.repository.logError("ViewModel", "Device audit error", it)
                emitToast("Device audit error: ${it.message}")
            }
            _isDeviceLoading.value = false
        }
    }

    // --- Network Info ---
    fun runNetworkInspection(saveToHistory: Boolean = settings.value.autoSaveScans) {
        viewModelScope.launch {
            _isNetworkLoading.value = true
            val t0 = System.currentTimeMillis()
            runCatching {
                val res = container.networkEngine.inspectNetwork()
                _networkInfo.value = res
                if (saveToHistory) {
                    container.repository.saveScanRecord(
                        scanType = "Network Info",
                        target = res.interfaceName,
                        summary = "${res.transportType} | IPv4: ${res.ipv4Addresses.firstOrNull() ?: "None"} | VPN: ${res.isVpnActive}",
                        severity = if (res.isConnected) "INFO" else "WARN",
                        rawReportMarkdown = res.toMarkdownReport(),
                        durationMs = System.currentTimeMillis() - t0
                    )
                }
            }.onFailure {
                container.repository.logError("ViewModel", "Network inspection failed", it)
                emitToast("Network inspection failed: ${it.message}")
            }
            _isNetworkLoading.value = false
        }
    }

    // --- NetLab (Ping, Public IP, HTTP Client, File Downloader) ---
    fun runPing(host: String) {
        viewModelScope.launch {
            _isNetLabLoading.value = true
            val res = container.netLabEngine.runPing(host)
            _pingResult.value = res
            _isNetLabLoading.value = false
        }
    }

    fun fetchPublicIp() {
        viewModelScope.launch {
            _isNetLabLoading.value = true
            container.netLabEngine.fetchPublicIp()
                .onSuccess { _publicIp.value = it }
                .onFailure {
                    _publicIp.value = "Error: ${it.message}"
                    emitToast("Gagal ambil IP publik: ${it.message}")
                }
            _isNetLabLoading.value = false
        }
    }

    fun sendHttpRequest(url: String, method: String, headers: String, body: String) {
        viewModelScope.launch {
            _isNetLabLoading.value = true
            _httpResponse.value = container.netLabEngine.sendHttpRequest(url, method, headers, body)
            _isNetLabLoading.value = false
        }
    }

    fun downloadFile(url: String) {
        viewModelScope.launch {
            _isNetLabLoading.value = true
            container.netLabEngine.downloadFile(url, container.fileManager.downloadsDir)
                .onSuccess { res ->
                    _downloadResult.value = res
                    refreshFiles()
                    refreshGallery()
                    refreshMediaFiles()
                    refreshApkFiles()
                    emitToast("Downloaded ${res.savedFile.name} (${res.bytesDownloaded} B)")
                }
                .onFailure {
                    emitToast("Download error: ${it.message}")
                }
            _isNetLabLoading.value = false
        }
    }

    // --- DNS Lookup ---
    fun runDnsLookup(domain: String, recordTypes: List<String>, dnsServerOverride: String? = null) {
        viewModelScope.launch {
            _isDnsLoading.value = true
            val resolver = dnsServerOverride ?: settings.value.dnsServer
            val res = container.networkEngine.lookupDns(
                rawDomain = domain,
                recordTypes = recordTypes,
                dnsServer = resolver
            )
            _dnsResult.value = res
            if (settings.value.autoSaveScans && res.error == null) {
                container.repository.saveScanRecord(
                    scanType = "DNS Lookup",
                    target = res.domain,
                    summary = "${res.systemResolvedIps.size} IP sistem, ${res.dohRecords.size} record DoH",
                    severity = "INFO",
                    rawReportMarkdown = res.toMarkdownReport(),
                    durationMs = res.latencyMs
                )
            }
            _isDnsLoading.value = false
        }
    }

    // --- WHOIS / RDAP Lookup ---
    fun runWhoisLookup(target: String) {
        viewModelScope.launch {
            _isWhoisLoading.value = true
            val res = container.whoisEngine.lookup(target)
            _whoisResult.value = res
            if (settings.value.autoSaveScans && res.error == null) {
                container.repository.saveScanRecord(
                    scanType = "WHOIS / RDAP",
                    target = res.query,
                    summary = listOf(res.name, res.registrar, res.country).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { res.queryType },
                    severity = "INFO",
                    rawReportMarkdown = res.toMarkdownReport(),
                    durationMs = res.latencyMs
                )
            }
            _isWhoisLoading.value = false
        }
    }

    // --- File Hash (Streaming MD5 / SHA-1 / SHA-256) ---
    fun hashFileFromUri(context: android.content.Context, uri: Uri, displayName: String) {
        viewModelScope.launch {
            _isHashingFile.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Tidak dapat membuka file yang dipilih")
                    MathAndCryptoEngine.computeStreamHashes(stream)
                }
            }
            result.onSuccess { hashRes ->
                _fileHashResult.value = displayName to hashRes
                if (settings.value.autoSaveScans) {
                    container.repository.saveScanRecord(
                        scanType = "File Hash Audit",
                        target = displayName,
                        summary = "SHA-256: ${hashRes.sha256.take(16)}... (${hashRes.bytesProcessed} bytes)",
                        severity = "INFO",
                        rawReportMarkdown = buildString {
                            appendLine("## Verifikasi Hash File: $displayName")
                            appendLine("- **Ukuran**: ${hashRes.bytesProcessed} bytes")
                            appendLine("- **MD5**: `${hashRes.md5}`")
                            appendLine("- **SHA-1**: `${hashRes.sha1}`")
                            appendLine("- **SHA-256**: `${hashRes.sha256}`")
                        },
                        durationMs = 0
                    )
                }
                emitToast("Hash selesai: $displayName")
            }.onFailure { err ->
                emitToast("Gagal menghitung hash: ${err.message}")
            }
            _isHashingFile.value = false
        }
    }

    fun detectCurrentSubnet() = container.lanScanner.detectActiveSubnet()

    // --- Port Checker ---
    fun startPortScan(host: String, portSpec: String) {
        portScanJob?.cancel()
        val ports = PortCheckerEngine.parsePortSpec(portSpec)
        if (ports.isEmpty()) {
            emitToast("Masukkan port valid (contoh: 22,80,443 atau 8000-8020)")
            return
        }
        val timeout = settings.value.portTimeoutMs
        portScanJob = viewModelScope.launch {
            container.portEngine.scanPorts(host, ports, timeout).collect { prog ->
                _portProgress.value = prog
                if (prog.isFinished && prog.error == null && settings.value.autoSaveScans) {
                    container.repository.saveScanRecord(
                        scanType = "Port Check",
                        target = "${prog.targetHost} (${prog.resolvedIp})",
                        summary = "${prog.openPorts.size} open of ${prog.totalCount} ports checked",
                        severity = if (prog.openPorts.any { it.port in listOf(21, 23, 5555) }) "WARN" else "INFO",
                        rawReportMarkdown = prog.toMarkdownReport(),
                        durationMs = prog.durationMs
                    )
                }
            }
        }
    }

    fun stopPortScan() {
        portScanJob?.cancel()
        portScanJob = null
        _portProgress.value = _portProgress.value?.copy(isFinished = true, wasCancelled = true)
    }

    // --- URL Security Checker ---
    fun runUrlCheck(url: String) {
        viewModelScope.launch {
            _isUrlLoading.value = true
            val res = container.urlChecker.inspectUrl(url)
            _urlResult.value = res
            if (settings.value.autoSaveScans && res.error == null) {
                container.repository.saveScanRecord(
                    scanType = "URL/TLS Audit",
                    target = res.finalUrl,
                    summary = "HTTP ${res.httpStatusCode} | Grade ${res.grade} (${res.score}/100) | ${res.protocolVersion}",
                    severity = when {
                        res.score >= 80 -> "SAFE"
                        res.score >= 55 -> "WARN"
                        else -> "HIGH"
                    },
                    rawReportMarkdown = res.toMarkdownReport(),
                    durationMs = res.latencyMs
                )
            }
            _isUrlLoading.value = false
        }
    }

    // --- Wi-Fi Diagnostics ---
    fun refreshWifiInfo(saveToHistory: Boolean = false) {
        viewModelScope.launch {
            _isWifiLoading.value = true
            val t0 = System.currentTimeMillis()
            runCatching {
                val res = container.wifiEngine.inspectWifi()
                _wifiResult.value = res
                if (saveToHistory) {
                    container.repository.saveScanRecord(
                        scanType = "Wi-Fi Audit",
                        target = res.ssid,
                        summary = "${res.securityType} | ${res.bandLabel} | ${res.rssiDbm} dBm",
                        severity = when (res.securityRating) {
                            com.example.engine.security.CheckStatus.FAIL -> "HIGH"
                            com.example.engine.security.CheckStatus.WARN -> "WARN"
                            else -> "SAFE"
                        },
                        rawReportMarkdown = res.toMarkdownReport(),
                        durationMs = System.currentTimeMillis() - t0
                    )
                }
            }.onFailure {
                container.repository.logError("ViewModel", "Wi-Fi inspection failed", it)
            }
            _isWifiLoading.value = false
        }
    }

    // --- App Security Analyzer ---
    fun analyzeInstalledApps() {
        viewModelScope.launch {
            _isAppsLoading.value = true
            runCatching {
                val list = container.appAnalyzer.analyzeVisibleApps()
                _analyzedApps.value = list
                if (settings.value.autoSaveScans && list.isNotEmpty()) {
                    val high = list.count { it.riskLevel == "HIGH" }
                    val summaryReport = buildString {
                        appendLine("## Android Installed App Security Summary")
                        appendLine("- **Apps Analyzed**: ${list.size}")
                        appendLine("- **High Risk**: $high | **Medium**: ${list.count { it.riskLevel == "MEDIUM" }} | **Low**: ${list.count { it.riskLevel == "LOW" }}")
                        appendLine()
                        list.take(10).forEach {
                            appendLine("- **${it.appName}** (`${it.packageName}`): ${it.riskLevel} (${it.riskScore}/100)")
                        }
                    }
                    container.repository.saveScanRecord(
                        scanType = "App Security",
                        target = "${list.size} Launchable Apps",
                        summary = "High: $high | Medium: ${list.count { it.riskLevel == "MEDIUM" }}",
                        severity = if (high > 0) "WARN" else "SAFE",
                        rawReportMarkdown = summaryReport,
                        durationMs = 0
                    )
                }
            }.onFailure {
                container.repository.logError("ViewModel", "App analysis failed", it)
                emitToast("App scan error: ${it.message}")
            }
            _isAppsLoading.value = false
        }
    }

    fun analyzeExternalApk(uri: Uri) {
        viewModelScope.launch {
            _isAppsLoading.value = true
            val res = container.appAnalyzer.analyzeApkUri(uri)
            res.onSuccess { info ->
                _selectedApkAnalysis.value = info
                if (settings.value.autoSaveScans) {
                    container.repository.saveScanRecord(
                        scanType = "APK Audit",
                        target = info.packageName,
                        summary = "${info.appName} | Risk: ${info.riskLevel} (${info.riskScore}/100)",
                        severity = if (info.riskLevel == "HIGH") "HIGH" else if (info.riskLevel == "MEDIUM") "WARN" else "SAFE",
                        rawReportMarkdown = info.toMarkdownReport(),
                        durationMs = 0
                    )
                }
            }.onFailure {
                emitToast("APK inspect failed: ${it.message}")
            }
            _isAppsLoading.value = false
        }
    }

    fun clearSelectedApk() {
        _selectedApkAnalysis.value = null
    }

    // --- LAN Scanner ---
    fun startLanScan() {
        lanScanJob?.cancel()
        lanScanJob = viewModelScope.launch {
            container.lanScanner.scanLocalSubnet().collect { prog ->
                _lanProgress.value = prog
                if (prog.isFinished && prog.error == null && settings.value.autoSaveScans) {
                    container.repository.saveScanRecord(
                        scanType = "LAN Scan",
                        target = prog.subnetCidr,
                        summary = "${prog.discoveredHosts.size} live hosts discovered on ${prog.subnetCidr}",
                        severity = if (prog.discoveredHosts.any { 23 in it.openPorts || 5555 in it.openPorts }) "WARN" else "INFO",
                        rawReportMarkdown = prog.toMarkdownReport(),
                        durationMs = prog.durationMs
                    )
                }
            }
        }
    }

    fun stopLanScan() {
        lanScanJob?.cancel()
        lanScanJob = null
        _lanProgress.value = _lanProgress.value?.copy(isFinished = true, wasCancelled = true)
    }

    // --- Git Clone (JGit) ---
    fun cloneGitRepo(url: String) {
        viewModelScope.launch {
            _isGitBusy.value = true
            _gitStatus.value = "Menghubungkan ke remote repository..."
            val res = container.gitEngine.clonePublicRepo(
                repoUrl = url,
                reposRootDir = container.fileManager.reposDir,
                onProgress = { msg -> _gitStatus.value = msg }
            )
            res.onSuccess { cloned ->
                _lastClonedRepo.value = cloned
                _gitStatus.value = "Berhasil clone ${cloned.repoName} (${cloned.fileList.size} file)"
                refreshClonedRepos()
                refreshFiles()
                emitToast("Cloned ${cloned.repoName}")
            }.onFailure { err ->
                _gitStatus.value = "Error: ${err.javaClass.simpleName}: ${err.message}"
                emitToast("Git clone gagal: ${err.message}")
            }
            _isGitBusy.value = false
        }
    }

    fun refreshClonedRepos() {
        viewModelScope.launch {
            _clonedRepos.value = container.gitEngine.listClonedRepos(container.fileManager.reposDir)
        }
    }

    // --- Terminal & Linux Environment & Termux ---
    fun refreshLinuxEnv() {
        viewModelScope.launch {
            container.linuxEngine.inspectLinuxEnvironment()
        }
    }

    fun executeTerminalCommand(command: String) {
        val sid = activeSessionId.value
        if (sid.isBlank()) return
        viewModelScope.launch {
            container.linuxEngine.executeCommand(sid, command)
        }
    }

    fun stopTerminalCommand() {
        val sid = activeSessionId.value
        if (sid.isNotBlank()) container.linuxEngine.stopRunningCommand(sid)
    }

    fun createTerminalSession(name: String? = null) {
        container.linuxEngine.createSession(name)
    }

    fun selectTerminalSession(id: String) {
        container.linuxEngine.selectSession(id)
    }

    fun renameTerminalSession(id: String, name: String) {
        container.linuxEngine.renameSession(id, name)
    }

    fun closeTerminalSession(id: String) {
        container.linuxEngine.closeSession(id)
    }

    fun clearActiveTerminal() {
        container.linuxEngine.clearSessionOutput(activeSessionId.value)
    }

    fun runInTermuxBash(cmd: String): TermuxLaunchResult {
        return container.termux.runBashCommand(cmd)
    }

    fun runInTermuxPython(code: String): TermuxLaunchResult {
        return container.termux.runPythonCode(code)
    }

    fun runScriptInTermux(path: String): TermuxLaunchResult {
        return container.termux.runScriptFile(path)
    }

    // --- Notes & Favorites CRUD (Real SQLite/Room) ---
    fun addNote(title: String, content: String, category: String) {
        viewModelScope.launch {
            container.repository.addNote(title, content, category)
            emitToast("Catatan disimpan ke SQLite")
        }
    }

    fun updateNote(note: NoteEntity) {
        viewModelScope.launch {
            container.repository.updateNote(note)
            emitToast("Catatan diperbarui")
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            container.repository.deleteNote(id)
            emitToast("Catatan dihapus")
        }
    }

    fun addFavoriteCommand(label: String, command: String, description: String) {
        viewModelScope.launch {
            container.repository.addFavoriteCommand(label, command, description)
            emitToast("Perintah favorit ditambahkan")
        }
    }

    fun updateFavoriteCommand(cmd: FavoriteCommandEntity) {
        viewModelScope.launch {
            container.repository.updateFavoriteCommand(cmd)
            emitToast("Perintah favorit diperbarui")
        }
    }

    fun deleteFavoriteCommand(id: Long) {
        viewModelScope.launch {
            container.repository.deleteFavoriteCommand(id)
        }
    }

    fun updateCommandHistoryItem(entry: CommandHistoryEntity) {
        viewModelScope.launch {
            container.repository.updateCommandHistory(entry)
            emitToast("Riwayat diperbarui")
        }
    }

    fun deleteCommandHistoryItem(id: Long) {
        viewModelScope.launch { container.repository.deleteCommandHistory(id) }
    }

    fun clearCommandHistory() {
        viewModelScope.launch { container.repository.clearCommandHistory() }
    }

    // --- Scheduled Alarms ---
    fun scheduleAlarm(title: String, message: String, triggerAtMillis: Long) {
        viewModelScope.launch {
            val id = container.repository.insertAlarm(title, message, triggerAtMillis)
            val res = container.alarmScheduler.scheduleAlarm(id, title, message, triggerAtMillis)
            res.onSuccess { emitToast(it) }
                .onFailure {
                    container.repository.setAlarmActive(id, false)
                    emitToast("Alarm gagal: ${it.message}")
                }
        }
    }

    fun cancelAndDeleteAlarm(alarm: ScheduledAlarmEntity) {
        viewModelScope.launch {
            container.alarmScheduler.cancelAlarm(alarm.id)
            container.repository.deleteAlarm(alarm.id)
            emitToast("Alarm dibatalkan")
        }
    }

    // --- Mini HTTP Server ---
    fun startMiniServer(port: Int) {
        container.miniHttpServer.start(port, container.fileManager.wwwDir)
    }

    fun stopMiniServer() {
        container.miniHttpServer.stop()
    }

    fun clearMiniServerLogs() {
        container.miniHttpServer.clearLogs()
    }

    // --- Socket Chat ---
    fun connectSocketTcp(host: String, port: Int) {
        container.socketChat.connectTcp(host, port)
    }

    fun sendSocketTcp(msg: String) {
        container.socketChat.sendTcpMessage(msg)
    }

    fun sendSocketHttp(url: String, method: String, payload: String) {
        viewModelScope.launch {
            container.socketChat.sendHttpMessage(url, method, payload)
        }
    }

    fun disconnectSocketTcp() {
        container.socketChat.disconnect()
    }

    fun clearSocketMessages() {
        container.socketChat.clearMessages()
    }

    // --- File Manager ---
    fun getWorkspaceRoots(): List<Pair<String, String>> = listOf(
        "Home" to container.linuxEngine.homeDir.absolutePath,
        "Scripts" to container.linuxEngine.scriptsDir.absolutePath,
        "Repos" to container.fileManager.reposDir.absolutePath,
        "WWW" to container.fileManager.wwwDir.absolutePath,
        "Reports" to container.linuxEngine.reportsDir.absolutePath,
        "App DL" to container.fileManager.downloadsDir.absolutePath,
        "Phone DL" to container.fileManager.publicDownloadsDir.absolutePath,
        "Media" to container.fileManager.mediaPhotosDir.parentFile!!.absolutePath,
        "Root" to container.fileManager.rootDir.absolutePath
    )

    fun refreshFiles() {
        viewModelScope.launch {
            _files.value = container.fileManager.listDirectory(_currentDirPath.value)
        }
    }

    fun navigateToDirectory(path: String) {
        val f = File(path)
        if (!f.exists() || !f.canRead()) {
            emitToast("Folder tidak dapat diakses: ${f.path} (cek izin penyimpanan/scoped storage Android)")
            return
        }
        _currentDirPath.value = path
        refreshFiles()
    }

    fun navigateUpDirectory() {
        val curr = File(_currentDirPath.value)
        val parent = curr.parentFile
        if (parent != null && parent.canRead()) {
            _currentDirPath.value = parent.absolutePath
            refreshFiles()
        } else {
            emitToast("Sudah di batas direktori yang dapat dibaca")
        }
    }

    fun inspectFile(path: String) {
        viewModelScope.launch {
            container.fileManager.inspectFile(path)
                .onSuccess { _inspectedFile.value = it }
                .onFailure { emitToast("Gagal baca file: ${it.message}") }
        }
    }

    fun closeFileInspection() {
        _inspectedFile.value = null
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            container.fileManager.createFolder(_currentDirPath.value, name)
                .onSuccess {
                    refreshFiles()
                    emitToast("Folder dibuat")
                }
                .onFailure { emitToast(it.message ?: "Gagal") }
        }
    }

    fun createFile(name: String, content: String) {
        viewModelScope.launch {
            container.fileManager.createOrSaveFile(_currentDirPath.value, name, content)
                .onSuccess {
                    refreshFiles()
                    emitToast("Tersimpan: ${it.name}")
                }
                .onFailure { emitToast(it.message ?: "Gagal") }
        }
    }

    fun saveInspectedFile(path: String, content: String) {
        viewModelScope.launch {
            container.fileManager.saveExistingFile(path, content)
                .onSuccess {
                    inspectFile(path)
                    refreshFiles()
                    emitToast("Perubahan disimpan")
                }
                .onFailure { emitToast(it.message ?: "Gagal simpan") }
        }
    }

    fun renameFileItem(path: String, newName: String) {
        viewModelScope.launch {
            container.fileManager.renameItem(path, newName)
                .onSuccess {
                    refreshFiles()
                    emitToast("Berhasil rename")
                }
                .onFailure { emitToast(it.message ?: "Rename gagal") }
        }
    }

    fun copyToClipboard(path: String) {
        _clipboardPath.value = path
        emitToast("Disalin ke clipboard: ${File(path).name} (tekan Paste di folder tujuan)")
    }

    fun pasteClipboardHere() {
        val src = _clipboardPath.value ?: return
        viewModelScope.launch {
            container.fileManager.copyItem(src, _currentDirPath.value)
                .onSuccess {
                    refreshFiles()
                    emitToast("Berhasil copy -> ${it.name}")
                }
                .onFailure { emitToast("Copy gagal: ${it.message}") }
        }
    }

    fun zipFileItem(path: String) {
        viewModelScope.launch {
            container.fileManager.zipItem(path)
                .onSuccess {
                    refreshFiles()
                    emitToast("ZIP dibuat: ${it.name}")
                }
                .onFailure { emitToast("ZIP gagal: ${it.message}") }
        }
    }

    fun unzipFileItem(path: String) {
        viewModelScope.launch {
            container.fileManager.unzipFile(path)
                .onSuccess {
                    refreshFiles()
                    emitToast("Diekstrak ke: ${it.name}")
                }
                .onFailure { emitToast("Unzip gagal: ${it.message}") }
        }
    }

    fun deleteFileItem(path: String) {
        viewModelScope.launch {
            container.fileManager.deleteItem(path)
                .onSuccess {
                    if (_inspectedFile.value?.item?.path == path) _inspectedFile.value = null
                    refreshFiles()
                    refreshGallery()
                    refreshMediaFiles()
                    refreshApkFiles()
                    emitToast("Berhasil dihapus")
                }
                .onFailure { emitToast(it.message ?: "Hapus gagal") }
        }
    }

    fun importFileFromUri(uri: Uri) {
        viewModelScope.launch {
            container.fileManager.importUriIntoDirectory(uri, _currentDirPath.value)
                .onSuccess {
                    refreshFiles()
                    refreshGallery()
                    refreshMediaFiles()
                    refreshApkFiles()
                    emitToast("Diimpor: ${it.name}")
                }
                .onFailure { emitToast("Import error: ${it.message}") }
        }
    }

    fun importApkFromUri(uri: Uri) {
        viewModelScope.launch {
            container.fileManager.importUriIntoDirectory(uri, container.fileManager.apkDir.absolutePath)
                .onSuccess {
                    refreshApkFiles()
                    emitToast("APK ditambahkan: ${it.name}")
                }
                .onFailure { emitToast("Gagal impor APK: ${it.message}") }
        }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            _galleryImages.value = container.fileManager.listFilesByExtensions(
                com.example.engine.files.WorkspaceFileManager.IMAGE_EXTENSIONS
            )
        }
    }

    fun refreshMediaFiles() {
        viewModelScope.launch {
            _mediaFiles.value = container.fileManager.listFilesByExtensions(
                com.example.engine.files.WorkspaceFileManager.AUDIO_EXTENSIONS +
                    com.example.engine.files.WorkspaceFileManager.VIDEO_EXTENSIONS
            )
        }
    }

    fun refreshApkFiles() {
        viewModelScope.launch {
            _apkFiles.value = container.fileManager.listFilesByExtensions(setOf("apk"))
        }
    }

    // --- Reports & Scan History ---
    fun buildReport(records: List<ScanRecordEntity>, format: ReportFormat, note: String): String {
        return container.reportExporter.buildCombinedReport(records, format, note)
    }

    fun saveReportToWorkspace(content: String, format: ReportFormat) {
        viewModelScope.launch {
            container.reportExporter.saveReportToWorkspace(content, format)
                .onSuccess {
                    refreshFiles()
                    emitToast("Laporan disimpan di linux_env/reports/${it.name}")
                }
                .onFailure { emitToast("Save gagal: ${it.message}") }
        }
    }

    fun exportReportToUri(uri: Uri, content: String) {
        viewModelScope.launch {
            container.reportExporter.writeReportToUri(uri, content)
                .onSuccess { emitToast("Laporan berhasil diekspor") }
                .onFailure { emitToast("Export error: ${it.message}") }
        }
    }

    fun createShareReportIntent(content: String, format: ReportFormat): Intent {
        return container.reportExporter.createShareIntent(content, format)
    }

    fun deleteScanRecord(id: Long) {
        viewModelScope.launch { container.repository.deleteScanRecord(id) }
    }

    fun clearScanHistory() {
        viewModelScope.launch { container.repository.clearScanHistory() }
    }

    fun clearDiagnostics() {
        viewModelScope.launch { container.repository.clearDiagnostics() }
    }

    // --- Settings ---
    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDarkTheme(enabled) }
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { container.settingsRepository.setAccentPreset(preset) }
    }

    fun setTerminalFontSize(sp: Int) {
        viewModelScope.launch { container.settingsRepository.setTerminalFontSize(sp) }
    }

    fun setPortTimeoutMs(ms: Int) {
        viewModelScope.launch { container.settingsRepository.setPortTimeoutMs(ms) }
    }

    fun setDnsServer(dns: String) {
        viewModelScope.launch { container.settingsRepository.setDnsServer(dns) }
    }

    fun setAutoSaveScans(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAutoSaveScans(enabled) }
    }

    fun setVerboseDiagnostics(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setVerboseDiagnostics(enabled) }
    }

    fun setAuthorizationDefault(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAuthorizationDefault(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        container.miniHttpServer.stop()
        container.socketChat.disconnect()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ToolkitViewModel(container) as T
        }
    }
}
