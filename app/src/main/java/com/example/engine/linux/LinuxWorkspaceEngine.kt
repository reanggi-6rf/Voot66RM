package com.example.engine.linux

import android.content.Context
import android.os.Build
import android.system.Os
import com.example.data.local.ToolkitRepository
import com.example.engine.security.DeviceSecurityAuditor
import com.example.engine.security.NetLabEngine
import com.example.engine.security.NetworkDiagnosticsEngine
import com.example.engine.security.PortCheckerEngine
import com.example.engine.security.UrlSecurityChecker
import com.example.engine.security.WhoisLookupEngine
import com.example.engine.security.WifiSecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class LineKind { COMMAND, STDOUT, STDERR, SYSTEM, SUCCESS }

data class TerminalLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val kind: LineKind = LineKind.STDOUT
)

data class TerminalSession(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val workingDir: String,
    val envVars: Map<String, String>,
    val lines: List<TerminalLine>,
    val isRunning: Boolean = false,
    val lastExitCode: Int = 0
)

data class LinuxEnvironmentStatus(
    val shellBinary: String,
    val shellExists: Boolean,
    val toyboxAvailable: Boolean,
    val toyboxVersion: String,
    val kernelRelease: String,
    val architecture: String,
    val homeDir: String,
    val availableBinaries: List<String>,
    val sampleScripts: List<String>
)

class LinuxWorkspaceEngine(
    private val context: Context,
    private val repository: ToolkitRepository,
    private val deviceAuditor: DeviceSecurityAuditor,
    private val networkEngine: NetworkDiagnosticsEngine,
    private val wifiEngine: WifiSecurityEngine,
    private val portEngine: PortCheckerEngine,
    private val urlChecker: UrlSecurityChecker,
    private val netLabEngine: NetLabEngine,
    private val whoisEngine: WhoisLookupEngine
) {
    val rootWorkspaceDir: File = File(context.filesDir, "linux_env")
    val homeDir: File = File(rootWorkspaceDir, "home")
    val scriptsDir: File = File(rootWorkspaceDir, "scripts")
    val reportsDir: File = File(rootWorkspaceDir, "reports")
    val tmpDir: File = File(rootWorkspaceDir, "tmp")

    private val activeProcesses = ConcurrentHashMap<String, Process>()

    private val _sessions = MutableStateFlow<List<TerminalSession>>(emptyList())
    val sessions: StateFlow<List<TerminalSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _envStatus = MutableStateFlow<LinuxEnvironmentStatus?>(null)
    val envStatus: StateFlow<LinuxEnvironmentStatus?> = _envStatus.asStateFlow()

    init {
        initializeWorkspace()
        createSession("Session 1")
    }

    private fun initializeWorkspace() {
        listOf(rootWorkspaceDir, homeDir, scriptsDir, reportsDir, tmpDir).forEach {
            if (!it.exists()) it.mkdirs()
        }
        val readme = File(homeDir, "README.txt")
        if (!readme.exists()) {
            readme.writeText(
                """
                Hacker Toolkit — Android Linux Sandbox Workspace
                Home: ${homeDir.absolutePath}
                Scripts: ${scriptsDir.absolutePath}
                Reports: ${reportsDir.absolutePath}
                Type 'help' in Terminal for built-in toolkit & POSIX commands.
                """.trimIndent() + "\n"
            )
        }
        val sysScript = File(scriptsDir, "sys_check.sh")
        if (!sysScript.exists()) {
            sysScript.writeText(
                """
                #!/system/bin/sh
                echo "=== System Kernel & Identity ==="
                uname -a
                id
                echo "=== Storage Usage ==="
                df -h "${homeDir.absolutePath}"
                echo "=== Android SDK ==="
                getprop ro.build.version.release
                """.trimIndent() + "\n"
            )
        }
        val netScript = File(scriptsDir, "net_interfaces.sh")
        if (!netScript.exists()) {
            netScript.writeText(
                """
                #!/system/bin/sh
                echo "=== Active Interfaces ==="
                ip addr show 2>/dev/null || ifconfig 2>/dev/null
                echo "=== Routing Table ==="
                ip route 2>/dev/null || netstat -rn 2>/dev/null
                """.trimIndent() + "\n"
            )
        }
    }

    suspend fun inspectLinuxEnvironment(): LinuxEnvironmentStatus = withContext(Dispatchers.IO) {
        val shFile = File("/system/bin/sh")
        val toyboxFile = File("/system/bin/toybox")
        val toyboxVer = if (toyboxFile.exists()) {
            runCatching {
                val p = ProcessBuilder("/system/bin/toybox", "--version").redirectErrorStream(true).start()
                val out = p.inputStream.bufferedReader().readText().trim()
                p.waitFor()
                out.ifBlank { "Present" }
            }.getOrDefault("Present")
        } else "Not found"

        val commonBins = listOf(
            "sh", "toybox", "ls", "cat", "grep", "find", "ps", "df", "free",
            "uname", "id", "env", "ip", "ping", "netstat", "ss", "getprop",
            "sha256sum", "md5sum", "base64", "tar", "gzip", "awk", "sed", "chmod"
        )
        val detectedBins = mutableListOf<String>()
        commonBins.forEach { cmd ->
            if (File("/system/bin/$cmd").exists() || File("/system/xbin/$cmd").exists()) {
                detectedBins += cmd
            }
        }
        if (toyboxFile.exists()) {
            runCatching {
                val p = ProcessBuilder("/system/bin/toybox").redirectErrorStream(true).start()
                val toys = p.inputStream.bufferedReader().readText()
                    .split(Regex("\\s+"))
                    .filter { it.isNotBlank() }
                p.waitFor()
                toys.take(60).forEach { if (it !in detectedBins) detectedBins += it }
            }
        }

        val uname = runCatching { Os.uname() }.getOrNull()
        val scripts = scriptsDir.listFiles()?.map { it.name }?.sorted().orEmpty()

        val status = LinuxEnvironmentStatus(
            shellBinary = shFile.absolutePath,
            shellExists = shFile.exists(),
            toyboxAvailable = toyboxFile.exists(),
            toyboxVersion = toyboxVer,
            kernelRelease = uname?.let { "${it.sysname} ${it.release}" } ?: "Linux (Android)",
            architecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            homeDir = homeDir.absolutePath,
            availableBinaries = detectedBins.distinct().sorted(),
            sampleScripts = scripts
        )
        _envStatus.value = status
        status
    }

    fun createSession(customName: String? = null): TerminalSession {
        val nextNum = _sessions.value.size + 1
        val name = customName?.takeIf { it.isNotBlank() } ?: "Session $nextNum"
        val defaultEnv = linkedMapOf(
            "HOME" to homeDir.absolutePath,
            "TMPDIR" to tmpDir.absolutePath,
            "TERM" to "xterm-256color",
            "PATH" to "/system/bin:/system/xbin:${scriptsDir.absolutePath}",
            "USER" to "toolkit",
            "SHELL" to "/system/bin/sh"
        )
        val banner = listOf(
            TerminalLine(text = "Hacker Toolkit Shell — $name", kind = LineKind.SUCCESS),
            TerminalLine(text = "Workspace: ${homeDir.absolutePath}", kind = LineKind.SYSTEM),
            TerminalLine(text = "Type 'help' for built-in security commands or run Linux/Toybox utilities.", kind = LineKind.SYSTEM)
        )
        val session = TerminalSession(
            name = name,
            workingDir = homeDir.absolutePath,
            envVars = defaultEnv,
            lines = banner
        )
        _sessions.update { it + session }
        _activeSessionId.value = session.id
        return session
    }

    fun selectSession(sessionId: String) {
        if (_sessions.value.any { it.id == sessionId }) {
            _activeSessionId.value = sessionId
        }
    }

    fun renameSession(sessionId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(name = clean) else it }
        }
    }

    fun closeSession(sessionId: String) {
        activeProcesses.remove(sessionId)?.destroyForcibly()
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        if (remaining.isEmpty()) {
            _sessions.value = emptyList()
            createSession("Session 1")
        } else {
            _sessions.value = remaining
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = remaining.last().id
            }
        }
    }

    fun clearSessionOutput(sessionId: String) {
        _sessions.update { list ->
            list.map {
                if (it.id == sessionId) {
                    it.copy(lines = listOf(TerminalLine(text = "Terminal buffer cleared.", kind = LineKind.SYSTEM)))
                } else it
            }
        }
    }

    fun stopRunningCommand(sessionId: String) {
        val proc = activeProcesses.remove(sessionId)
        if (proc != null) {
            proc.destroyForcibly()
            appendLine(sessionId, "^C Process terminated by user.", LineKind.STDERR)
            setRunning(sessionId, false, 130)
        }
    }

    suspend fun executeCommand(sessionId: String, rawCommand: String) = withContext(Dispatchers.IO) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return@withContext

        val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return@withContext
        appendLine(sessionId, "${shortPromptPath(session.workingDir)} $ $cmd", LineKind.COMMAND)
        setRunning(sessionId, true, session.lastExitCode)

        val t0 = System.currentTimeMillis()
        var exitCode = 0

        try {
            val tokens = cmd.split(Regex("\\s+"))
            val head = tokens.firstOrNull()?.lowercase().orEmpty()

            when (head) {
                "clear" -> {
                    clearSessionOutput(sessionId)
                }
                "help" -> {
                    appendLines(
                        sessionId,
                        listOf(
                            "Built-in Security & Workspace Commands:",
                            "  help                    Show this command reference",
                            "  tools                   List detected Linux/Toybox binaries",
                            "  sysinfo                 Audit keamanan perangkat & OS asli",
                            "  netinfo                 Info interface jaringan, IP, DNS & VPN",
                            "  wifi                    Audit Wi-Fi (SSID, BSSID, channel, keamanan)",
                            "  ping <host>             Ping ICMP asli (4 paket) / fallback reachable",
                            "  dns <domain>            DNS lookup asli + DoH (A/AAAA/MX/TXT/CNAME)",
                            "  whois <domain|ip>       WHOIS/RDAP lookup via API HTTPS resmi",
                            "  urlcheck <url>          Audit sertifikat TLS & HTTP security headers",
                            "  portcheck <host> [list] Cek port TCP (hanya perangkat/jaringan sendiri)",
                            "  cd <dir> | pwd | env    Pindah folder / lihat env",
                            "  export KEY=VAL          Atur variabel environment sesi",
                            "  clear                   Bersihkan layar terminal",
                            "Perintah POSIX / Android Shell:",
                            "  ls, cat, uname -a, id, df -h, ps, getprop, sh <script>"
                        ),
                        LineKind.SYSTEM
                    )
                }
                "pwd" -> {
                    appendLine(sessionId, session.workingDir, LineKind.STDOUT)
                }
                "cd" -> {
                    val targetArg = cmd.removePrefix("cd").trim()
                    val newDir = when {
                        targetArg.isEmpty() || targetArg == "~" -> homeDir
                        targetArg == "-" -> homeDir
                        targetArg.startsWith("/") -> File(targetArg)
                        else -> File(session.workingDir, targetArg)
                    }.canonicalFile

                    if (newDir.exists() && newDir.isDirectory) {
                        updateSessionDir(sessionId, newDir.absolutePath)
                    } else {
                        exitCode = 1
                        appendLine(sessionId, "cd: ${newDir.path}: No such directory", LineKind.STDERR)
                    }
                }
                "env" -> {
                    session.envVars.forEach { (k, v) ->
                        appendLine(sessionId, "$k=$v", LineKind.STDOUT)
                    }
                }
                "export" -> {
                    val assignment = cmd.removePrefix("export").trim()
                    val idx = assignment.indexOf('=')
                    if (idx > 0) {
                        val k = assignment.substring(0, idx).trim()
                        val v = assignment.substring(idx + 1).trim().trim('"', '\'')
                        updateSessionEnv(sessionId, k, v)
                        appendLine(sessionId, "Set $k=$v", LineKind.SUCCESS)
                    } else {
                        exitCode = 1
                        appendLine(sessionId, "Usage: export KEY=VALUE", LineKind.STDERR)
                    }
                }
                "tools" -> {
                    val status = inspectLinuxEnvironment()
                    appendLine(sessionId, "Shell: ${status.shellBinary} | Toybox: ${status.toyboxVersion}", LineKind.SUCCESS)
                    appendLine(sessionId, "Detected binaries (${status.availableBinaries.size}): ${status.availableBinaries.joinToString(", ")}", LineKind.STDOUT)
                }
                "sysinfo" -> {
                    val res = deviceAuditor.runAudit()
                    appendLine(sessionId, res.toMarkdownReport(), LineKind.STDOUT)
                }
                "netinfo" -> {
                    val res = networkEngine.inspectNetwork()
                    appendLine(sessionId, res.toMarkdownReport(), LineKind.STDOUT)
                }
                "wifi" -> {
                    val res = wifiEngine.inspectWifi()
                    appendLine(sessionId, res.toMarkdownReport(), LineKind.STDOUT)
                }
                "ping" -> {
                    if (tokens.size == 2 && !tokens[1].startsWith("-")) {
                        val res = netLabEngine.runPing(tokens[1], count = 4)
                        appendLine(sessionId, "[${res.methodUsed}] (${res.latencyMs}ms)", LineKind.SYSTEM)
                        appendLine(sessionId, res.output, if (res.exitCode == 0) LineKind.STDOUT else LineKind.STDERR)
                        exitCode = res.exitCode
                    } else {
                        exitCode = runNativeShellCommand(sessionId, cmd, session.workingDir, session.envVars)
                    }
                }
                "whois" -> {
                    val target = tokens.getOrNull(1)
                    if (target.isNullOrBlank()) {
                        exitCode = 1
                        appendLine(sessionId, "Penggunaan: whois <domain atau IP>", LineKind.STDERR)
                    } else {
                        appendLine(sessionId, "Mengambil data WHOIS/RDAP asli untuk $target...", LineKind.SYSTEM)
                        val res = whoisEngine.lookup(target)
                        appendLine(sessionId, res.toMarkdownReport(), if (res.error == null) LineKind.STDOUT else LineKind.STDERR)
                        if (res.error != null) exitCode = 1
                    }
                }
                "dns" -> {
                    val domain = tokens.getOrNull(1)
                    if (domain.isNullOrBlank()) {
                        exitCode = 1
                        appendLine(sessionId, "Penggunaan: dns <domain>", LineKind.STDERR)
                    } else {
                        val res = networkEngine.lookupDns(domain)
                        appendLine(sessionId, res.toMarkdownReport(), if (res.error == null) LineKind.STDOUT else LineKind.STDERR)
                        if (res.error != null) exitCode = 1
                    }
                }
                "urlcheck" -> {
                    val targetUrl = tokens.getOrNull(1)
                    if (targetUrl.isNullOrBlank()) {
                        exitCode = 1
                        appendLine(sessionId, "Penggunaan: urlcheck <https://example.com>", LineKind.STDERR)
                    } else {
                        val res = urlChecker.inspectUrl(targetUrl)
                        appendLine(sessionId, res.toMarkdownReport(), if (res.error == null) LineKind.STDOUT else LineKind.STDERR)
                        if (res.error != null) exitCode = 1
                    }
                }
                "portcheck" -> {
                    val host = tokens.getOrNull(1)
                    if (host.isNullOrBlank()) {
                        exitCode = 1
                        appendLine(sessionId, "Penggunaan: portcheck <host_milik_sendiri> [port, mis. 22,80,443]", LineKind.STDERR)
                    } else {
                        appendLine(sessionId, "Peringatan: Gunakan portcheck hanya pada perangkat/jaringan milik sendiri atau berizin.", LineKind.SYSTEM)
                        val portSpec = tokens.getOrNull(2) ?: "common"
                        val ports = PortCheckerEngine.parsePortSpec(portSpec)
                        portEngine.scanPorts(host, ports, 600).collect { prog ->
                            if (prog.isFinished) {
                                if (prog.error != null) {
                                    exitCode = 1
                                    appendLine(sessionId, prog.error, LineKind.STDERR)
                                } else {
                                    appendLine(sessionId, prog.toMarkdownReport(), LineKind.STDOUT)
                                }
                            }
                        }
                    }
                }
                else -> {
                    exitCode = runNativeShellCommand(sessionId, cmd, session.workingDir, session.envVars)
                }
            }
        } catch (e: Exception) {
            exitCode = 1
            repository.logError("Terminal", "Command failed: $cmd", e)
            appendLine(sessionId, "Error: ${e.message ?: "Execution failed"}", LineKind.STDERR)
        } finally {
            val duration = System.currentTimeMillis() - t0
            setRunning(sessionId, false, exitCode)
            repository.recordCommand(
                sessionName = session.name,
                command = cmd,
                workingDir = session.workingDir,
                exitCode = exitCode,
                durationMs = duration
            )
        }
    }

    private fun runNativeShellCommand(
        sessionId: String,
        command: String,
        workingDir: String,
        envVars: Map<String, String>
    ): Int {
        val pb = ProcessBuilder("/system/bin/sh", "-c", command)
        val dirFile = File(workingDir)
        if (dirFile.exists() && dirFile.isDirectory) {
            pb.directory(dirFile)
        }
        val env = pb.environment()
        envVars.forEach { (k, v) -> env[k] = v }

        val process = pb.start()
        activeProcesses[sessionId] = process

        val stdoutThread = Thread {
            runCatching {
                process.inputStream.bufferedReader().forEachLine { line ->
                    appendLine(sessionId, line, LineKind.STDOUT)
                }
            }
        }
        val stderrThread = Thread {
            runCatching {
                process.errorStream.bufferedReader().forEachLine { line ->
                    appendLine(sessionId, line, LineKind.STDERR)
                }
            }
        }
        stdoutThread.start()
        stderrThread.start()

        val code = process.waitFor()
        stdoutThread.join(1000)
        stderrThread.join(1000)
        activeProcesses.remove(sessionId)

        if (code != 0) {
            appendLine(sessionId, "[exit $code]", LineKind.STDERR)
        }
        return code
    }

    private fun shortPromptPath(path: String): String {
        val home = homeDir.absolutePath
        return if (path.startsWith(home)) "~" + path.removePrefix(home) else path
    }

    private fun appendLine(sessionId: String, text: String, kind: LineKind) {
        val splitLines = text.split("\n").map { TerminalLine(text = it, kind = kind) }
        _sessions.update { list ->
            list.map { s ->
                if (s.id == sessionId) {
                    s.copy(lines = (s.lines + splitLines).takeLast(500))
                } else s
            }
        }
    }

    private fun appendLines(sessionId: String, lines: List<String>, kind: LineKind) {
        val mapped = lines.map { TerminalLine(text = it, kind = kind) }
        _sessions.update { list ->
            list.map { s ->
                if (s.id == sessionId) {
                    s.copy(lines = (s.lines + mapped).takeLast(500))
                } else s
            }
        }
    }

    private fun updateSessionDir(sessionId: String, newDir: String) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(workingDir = newDir) else it }
        }
    }

    private fun updateSessionEnv(sessionId: String, key: String, value: String) {
        _sessions.update { list ->
            list.map {
                if (it.id == sessionId) it.copy(envVars = it.envVars + (key to value)) else it
            }
        }
    }

    private fun setRunning(sessionId: String, running: Boolean, exitCode: Int) {
        _sessions.update { list ->
            list.map {
                if (it.id == sessionId) it.copy(isRunning = running, lastExitCode = exitCode) else it
            }
        }
    }
}
