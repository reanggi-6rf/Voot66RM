package com.example.data.local

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class ToolkitRepository(private val database: ToolkitDatabase) {

    private val logScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val commandHistory: Flow<List<CommandHistoryEntity>> = database.commandHistoryDao().observeAll()
    val scanHistory: Flow<List<ScanRecordEntity>> = database.scanRecordDao().observeAll()
    val diagnosticLogs: Flow<List<DiagnosticLogEntity>> = database.diagnosticLogDao().observeAll()

    suspend fun recordCommand(
        sessionName: String,
        command: String,
        workingDir: String,
        exitCode: Int,
        durationMs: Long
    ) {
        database.commandHistoryDao().insert(
            CommandHistoryEntity(
                sessionName = sessionName,
                command = command,
                workingDir = workingDir,
                exitCode = exitCode,
                durationMs = durationMs
            )
        )
    }

    suspend fun deleteCommandHistory(id: Long) {
        database.commandHistoryDao().deleteById(id)
    }

    suspend fun clearCommandHistory() {
        database.commandHistoryDao().clearAll()
    }

    suspend fun saveScanRecord(
        scanType: String,
        target: String,
        summary: String,
        severity: String,
        rawReportMarkdown: String,
        durationMs: Long
    ): Long {
        return database.scanRecordDao().insert(
            ScanRecordEntity(
                scanType = scanType,
                target = target,
                summary = summary,
                severity = severity,
                rawReportMarkdown = rawReportMarkdown,
                durationMs = durationMs
            )
        )
    }

    suspend fun deleteScanRecord(id: Long) {
        database.scanRecordDao().deleteById(id)
    }

    suspend fun clearScanHistory() {
        database.scanRecordDao().clearAll()
    }

    fun logInfo(tag: String, message: String) {
        Log.i(tag, message)
        logScope.launch {
            database.diagnosticLogDao().insert(
                DiagnosticLogEntity(level = "INFO", tag = tag, message = message)
            )
        }
    }

    fun logWarn(tag: String, message: String) {
        Log.w(tag, message)
        logScope.launch {
            database.diagnosticLogDao().insert(
                DiagnosticLogEntity(level = "WARN", tag = tag, message = message)
            )
        }
    }

    fun logError(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
        logScope.launch {
            database.diagnosticLogDao().insert(
                DiagnosticLogEntity(
                    level = "ERROR",
                    tag = tag,
                    message = message,
                    stackTrace = throwable?.stackTraceToString()?.take(2000)
                )
            )
        }
    }

    suspend fun clearDiagnostics() {
        database.diagnosticLogDao().clearAll()
    }
}
