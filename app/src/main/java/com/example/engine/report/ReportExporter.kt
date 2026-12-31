package com.example.engine.report

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.local.ScanRecordEntity
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportFormat(val label: String, val extension: String, val mimeType: String) {
    MARKDOWN("Markdown (.md)", "md", "text/markdown"),
    TEXT("Plain Text (.txt)", "txt", "text/plain"),
    JSON("Structured JSON (.json)", "json", "application/json")
}

class ReportExporter(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    fun buildCombinedReport(
        records: List<ScanRecordEntity>,
        format: ReportFormat,
        auditorNote: String = ""
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        val generatedAt = sdf.format(Date())

        return when (format) {
            ReportFormat.JSON -> {
                val root = JSONObject()
                root.put("generator", "Hacker Toolkit Android")
                root.put("generatedAt", generatedAt)
                root.put("device", "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
                root.put("auditorNote", auditorNote)
                val arr = JSONArray()
                records.forEach { rec ->
                    arr.put(
                        JSONObject().apply {
                            put("id", rec.id)
                            put("scanType", rec.scanType)
                            put("target", rec.target)
                            put("severity", rec.severity)
                            put("summary", rec.summary)
                            put("durationMs", rec.durationMs)
                            put("timestamp", sdf.format(Date(rec.timestamp)))
                            put("details", rec.rawReportMarkdown)
                        }
                    )
                }
                root.put("scans", arr)
                root.toString(2)
            }
            ReportFormat.MARKDOWN, ReportFormat.TEXT -> buildString {
                appendLine("# HACKER TOOLKIT — SECURITY AUDIT REPORT")
                appendLine("Generated: $generatedAt")
                appendLine("Host Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                if (auditorNote.isNotBlank()) {
                    appendLine("Auditor Note: $auditorNote")
                }
                appendLine("Total Included Records: ${records.size}")
                appendLine()
                appendLine("---")
                appendLine()
                if (records.isEmpty()) {
                    appendLine("No scan records selected or recorded yet.")
                } else {
                    records.forEachIndexed { index, rec ->
                        appendLine("### ${index + 1}. [${rec.severity}] ${rec.scanType} — ${rec.target}")
                        appendLine("Timestamp: ${sdf.format(Date(rec.timestamp))} | Duration: ${rec.durationMs}ms")
                        appendLine("Summary: ${rec.summary}")
                        appendLine()
                        appendLine(rec.rawReportMarkdown)
                        appendLine()
                        appendLine("---")
                        appendLine()
                    }
                }
            }
        }
    }

    suspend fun saveReportToWorkspace(content: String, format: ReportFormat): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val reportsDir = File(context.filesDir, "linux_env/reports").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val file = File(reportsDir, "security_report_$stamp.${format.extension}")
                file.writeText(content)
                repository.logInfo("ReportExporter", "Saved report to ${file.name}")
                file
            }
        }

    suspend fun writeReportToUri(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Could not open destination URI for writing")
            repository.logInfo("ReportExporter", "Exported report via SAF to $uri")
        }.onFailure {
            repository.logError("ReportExporter", "Export to URI failed", it)
        }
    }

    fun createShareIntent(content: String, format: ReportFormat): Intent {
        val cacheReports = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tempFile = File(cacheReports, "hacker_toolkit_report_$stamp.${format.extension}")
        tempFile.writeText(content)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_SUBJECT, "Hacker Toolkit Security Audit Report")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
