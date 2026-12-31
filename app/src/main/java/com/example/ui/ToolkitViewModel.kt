package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccentPreset
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.ScanRecordEntity
import com.example.data.local.ToolkitSettings
import com.example.di.AppContainer
import com.example.engine.files.FileInspectionDetails
import com.example.engine.files.WorkspaceFileItem
import com.example.engine.linux.LinuxEnvironmentStatus
import com.example.engine.linux.TerminalSession
import com.example.engine.report.ReportFormat
import com.example.engine.security.AnalyzedAppInfo
import com.example.engine.security.DeviceAuditResult
import com.example.engine.security.DnsLookupResult
import com.example.engine.security.LanScanProgress
import com.example.engine.security.NetworkDiagnosticsResult
import com.example.engine.security.PortCheckerEngine
import com.example.engine.security.PortScanProgress
import com.example.engine.security.UrlSecurityResult
import com.example.engine.security.WifiDiagnosticsResult
import kotlinx.coroutines.Job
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
    DNS("DNS"),
    PORTS("Ports"),
    URL("URL/TLS"),
    WIFI("Wi-Fi"),
    APPS("Apps"),
    LAN("LAN Scan")
}

enum class WorkspaceTab(val label: String) {
    FILES("Files"),
    REPORTS("Reports"),
    LEARN("Learn"),
    LOGS("Diagnostics"),
    SETTINGS("Settings")
}

class ToolkitViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<ToolkitSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ToolkitSettings())

    val commandHistory: StateFlow<List<CommandHistoryEntity>> = container.repository.commandHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanHistory: StateFlow<List<ScanRecordEntity>> = container.repository.scanHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val diagnosticLogs: StateFlow<List<DiagnosticLogEntity>> = container.repository.diagnosticLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<TerminalSession>> = container.linuxEngine.sessions
    val activeSessionId: StateFlow<String> = container.linuxEngine.activeSessionId
    val linuxEnvStatus: StateFlow<LinuxEnvironmentStatus?> = container.linuxEngine.envStatus

    private val _selectedSecurityTab = MutableStateFlow(SecurityToolTab.DEVICE)
    val selectedSecurityTab: StateFlow<SecurityToolTab> = _selectedSecurityTab.asStateFlow()

    private val _selectedWorkspaceTab = MutableStateFlow(WorkspaceTab.FILES)
    val selectedWorkspaceTab: StateFlow<WorkspaceTab> = _selectedWorkspaceTab.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    // Security Engine States
    private val _deviceAudit = MutableStateFlow<DeviceAuditResult?>(null)
    val deviceAudit: StateFlow<DeviceAuditResult?> = _deviceAudit.asStateFlow()
    private val _isDeviceLoading = MutableStateFlow(false)
    val isDeviceLoading: StateFlow<Boolean> = _isDeviceLoading.asStateFlow()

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

    // File Manager State
    private val _currentDirPath = MutableStateFlow(container.linuxEngine.homeDir.absolutePath)
    val currentDirPath: StateFlow<String> = _currentDirPath.asStateFlow()
    private val _files = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val files: StateFlow<List<WorkspaceFileItem>> = _files.asStateFlow()
    private val _inspectedFile = MutableStateFlow<FileInspectionDetails?>(null)
    val inspectedFile: StateFlow<FileInspectionDetails?> = _inspectedFile.asStateFlow()

    init {
        refreshDashboardTelemetry()
        refreshLinuxEnv()
        refreshFiles()
    }

    fun selectSecurityTab(tab: SecurityToolTab) {
        _selectedSecurityTab.value = tab
    }

    fun selectWorkspaceTab(tab: WorkspaceTab) {
        _selectedWorkspaceTab.value = tab
        if (tab == WorkspaceTab.FILES) refreshFiles()
    }

    fun refreshDashboardTelemetry() {
        runDeviceAudit(saveToHistory = false)
        runNetworkInspection(saveToHistory = false)
        refreshWifiInfo()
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
                _toastMessages.tryEmit("Device audit error: ${it.message}")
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
                _toastMessages.tryEmit("Network inspection failed: ${it.message}")
            }
            _isNetworkLoading.value = false
        }
    }

    // --- DNS Lookup ---
    fun runDnsLookup(domain: String, recordTypes: List<String>) {
        viewModelScope.launch {
            _isDnsLoading.value = true
            val res = container.networkEngine.lookupDns(
                rawDomain = domain,
                recordTypes = recordTypes,
                dnsServer = settings.value.dnsServer
            )
            _dnsResult.value = res
            if (settings.value.autoSaveScans && res.error == null) {
                container.repository.saveScanRecord(
                    scanType = "DNS Lookup",
                    target = res.domain,
                    summary = "${res.systemResolvedIps.size} system IPs, ${res.dohRecords.size} DoH records",
                    severity = "INFO",
                    rawReportMarkdown = res.toMarkdownReport(),
                    durationMs = res.latencyMs
                )
            }
            _isDnsLoading.value = false
        }
    }

    // --- Port Checker ---
    fun startPortScan(host: String, portSpec: String) {
        portScanJob?.cancel()
        val ports = PortCheckerEngine.parsePortSpec(portSpec)
        if (ports.isEmpty()) {
            _toastMessages.tryEmit("Enter valid ports (e.g. 22,80,443 or 8000-8020)")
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
        _portProgress.value = _portProgress.value?.copy(isFinished = true)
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
                _toastMessages.tryEmit("App scan error: ${it.message}")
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
                _toastMessages.tryEmit("APK inspect failed: ${it.message}")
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
        _lanProgress.value = _lanProgress.value?.copy(isFinished = true)
    }

    // --- Terminal & Linux Environment ---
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

    fun deleteCommandHistoryItem(id: Long) {
        viewModelScope.launch { container.repository.deleteCommandHistory(id) }
    }

    fun clearCommandHistory() {
        viewModelScope.launch { container.repository.clearCommandHistory() }
    }

    // --- File Manager ---
    fun getWorkspaceRoots(): List<Pair<String, String>> = listOf(
        "Home" to container.linuxEngine.homeDir.absolutePath,
        "Scripts" to container.linuxEngine.scriptsDir.absolutePath,
        "Reports" to container.linuxEngine.reportsDir.absolutePath,
        "App Root" to container.fileManager.rootDir.absolutePath
    )

    fun refreshFiles() {
        viewModelScope.launch {
            _files.value = container.fileManager.listDirectory(_currentDirPath.value)
        }
    }

    fun navigateToDirectory(path: String) {
        _currentDirPath.value = path
        refreshFiles()
    }

    fun navigateUpDirectory() {
        val curr = File(_currentDirPath.value)
        val root = container.fileManager.rootDir
        if (curr.absolutePath != root.absolutePath && curr.parentFile != null) {
            _currentDirPath.value = curr.parentFile!!.absolutePath
            refreshFiles()
        }
    }

    fun inspectFile(path: String) {
        viewModelScope.launch {
            container.fileManager.inspectFile(path)
                .onSuccess { _inspectedFile.value = it }
                .onFailure { _toastMessages.tryEmit("Read failed: ${it.message}") }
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
                    _toastMessages.tryEmit("Folder created")
                }
                .onFailure { _toastMessages.tryEmit(it.message ?: "Failed") }
        }
    }

    fun createFile(name: String, content: String) {
        viewModelScope.launch {
            container.fileManager.createOrSaveFile(_currentDirPath.value, name, content)
                .onSuccess {
                    refreshFiles()
                    _toastMessages.tryEmit("Saved ${it.name}")
                }
                .onFailure { _toastMessages.tryEmit(it.message ?: "Failed") }
        }
    }

    fun saveInspectedFile(path: String, content: String) {
        viewModelScope.launch {
            container.fileManager.saveExistingFile(path, content)
                .onSuccess {
                    inspectFile(path)
                    refreshFiles()
                    _toastMessages.tryEmit("File updated")
                }
                .onFailure { _toastMessages.tryEmit(it.message ?: "Save failed") }
        }
    }

    fun renameFileItem(path: String, newName: String) {
        viewModelScope.launch {
            container.fileManager.renameItem(path, newName)
                .onSuccess {
                    refreshFiles()
                    _toastMessages.tryEmit("Renamed")
                }
                .onFailure { _toastMessages.tryEmit(it.message ?: "Rename failed") }
        }
    }

    fun deleteFileItem(path: String) {
        viewModelScope.launch {
            container.fileManager.deleteItem(path)
                .onSuccess {
                    if (_inspectedFile.value?.item?.path == path) _inspectedFile.value = null
                    refreshFiles()
                    _toastMessages.tryEmit("Deleted")
                }
                .onFailure { _toastMessages.tryEmit(it.message ?: "Delete failed") }
        }
    }

    fun importFileFromUri(uri: Uri) {
        viewModelScope.launch {
            container.fileManager.importUriIntoDirectory(uri, _currentDirPath.value)
                .onSuccess {
                    refreshFiles()
                    _toastMessages.tryEmit("Imported ${it.name}")
                }
                .onFailure { _toastMessages.tryEmit("Import error: ${it.message}") }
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
                    _toastMessages.tryEmit("Report saved to linux_env/reports/${it.name}")
                }
                .onFailure { _toastMessages.tryEmit("Save failed: ${it.message}") }
        }
    }

    fun exportReportToUri(uri: Uri, content: String) {
        viewModelScope.launch {
            container.reportExporter.writeReportToUri(uri, content)
                .onSuccess { _toastMessages.tryEmit("Report exported successfully") }
                .onFailure { _toastMessages.tryEmit("Export error: ${it.message}") }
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

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ToolkitViewModel(container) as T
        }
    }
}
