package com.example.di

import android.content.Context
import com.example.data.local.AppSettingsRepository
import com.example.data.local.ToolkitDatabase
import com.example.data.local.ToolkitRepository
import com.example.engine.files.WorkspaceFileManager
import com.example.engine.linux.LinuxWorkspaceEngine
import com.example.engine.report.ReportExporter
import com.example.engine.security.AppSecurityAnalyzer
import com.example.engine.security.DeviceSecurityAuditor
import com.example.engine.security.LocalNetworkScanner
import com.example.engine.security.NetworkDiagnosticsEngine
import com.example.engine.security.PortCheckerEngine
import com.example.engine.security.UrlSecurityChecker
import com.example.engine.security.WifiSecurityEngine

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

    val linuxEngine = LinuxWorkspaceEngine(
        context = appContext,
        repository = repository,
        deviceAuditor = deviceAuditor,
        networkEngine = networkEngine,
        wifiEngine = wifiEngine,
        portEngine = portEngine,
        urlChecker = urlChecker
    )

    val fileManager = WorkspaceFileManager(appContext, repository)
    val reportExporter = ReportExporter(appContext, repository)
}
