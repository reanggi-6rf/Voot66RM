package com.example.di

import android.content.Context
import com.example.data.local.AppSettingsRepository
import com.example.data.local.ToolkitDatabase
import com.example.data.local.ToolkitRepository
import com.example.engine.alarm.AlarmScheduler
import com.example.engine.files.WorkspaceFileManager
import com.example.engine.git.GitCloneEngine
import com.example.engine.hardware.HardwareTelemetryEngine
import com.example.engine.linux.LinuxWorkspaceEngine
import com.example.engine.report.ReportExporter
import com.example.engine.security.AppSecurityAnalyzer
import com.example.engine.security.DeviceSecurityAuditor
import com.example.engine.security.LocalNetworkScanner
import com.example.engine.security.NetLabEngine
import com.example.engine.security.NetworkDiagnosticsEngine
import com.example.engine.security.PortCheckerEngine
import com.example.engine.security.UrlSecurityChecker
import com.example.engine.security.WhoisLookupEngine
import com.example.engine.security.WifiSecurityEngine
import com.example.engine.server.MiniHttpServer
import com.example.engine.server.SocketChatClient
import com.example.engine.termux.TermuxIntegration

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = ToolkitDatabase.getInstance(appContext)
    val repository = ToolkitRepository(database)
    val settingsRepository = AppSettingsRepository(appContext)

    val deviceAuditor = DeviceSecurityAuditor(appContext, repository)
    val networkEngine = NetworkDiagnosticsEngine(appContext, repository)
    val wifiEngine = WifiSecurityEngine(appContext, repository)
    val portEngine = PortCheckerEngine(repository)
    val urlChecker = UrlSecurityChecker(repository)
    val appAnalyzer = AppSecurityAnalyzer(appContext, repository)
    val lanScanner = LocalNetworkScanner(appContext, repository)
    val netLabEngine = NetLabEngine(repository)
    val whoisEngine = WhoisLookupEngine(repository)

    val linuxEngine = LinuxWorkspaceEngine(
        context = appContext,
        repository = repository,
        deviceAuditor = deviceAuditor,
        networkEngine = networkEngine,
        wifiEngine = wifiEngine,
        portEngine = portEngine,
        urlChecker = urlChecker,
        netLabEngine = netLabEngine,
        whoisEngine = whoisEngine
    )

    val fileManager = WorkspaceFileManager(appContext, repository)
    val reportExporter = ReportExporter(appContext, repository)

    // Mini PC Engines
    val termux = TermuxIntegration(appContext, repository)
    val gitEngine = GitCloneEngine(repository)
    val hardware = HardwareTelemetryEngine(appContext, repository)
    val alarmScheduler = AlarmScheduler(appContext)
    val miniHttpServer = MiniHttpServer(appContext, repository)
    val socketChat = SocketChatClient(repository)
}
