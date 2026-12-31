package com.example.engine.security

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class AppSecurityFinding(
    val title: String,
    val severity: CheckStatus,
    val detail: String
)

data class AnalyzedAppInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val isSystemApp: Boolean,
    val isDebuggable: Boolean,
    val allowsBackup: Boolean,
    val usesCleartextTraffic: Boolean,
    val exportedUnprotectedCount: Int,
    val dangerousPermissions: List<String>,
    val signingSha256: String,
    val riskScore: Int,
    val riskLevel: String, // LOW, MEDIUM, HIGH
    val findings: List<AppSecurityFinding>
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Android App Security Analysis: $appName")
        appendLine("- **Package**: `$packageName`")
        appendLine("- **Version**: $versionName ($versionCode)")
        appendLine("- **SDKs**: targetSdk=$targetSdk, minSdk=$minSdk")
        appendLine("- **Risk Level**: $riskLevel (Score: $riskScore/100)")
        appendLine("- **Signing SHA-256**: `$signingSha256`")
        appendLine("- **Debuggable**: $isDebuggable | **AllowBackup**: $allowsBackup | **Cleartext**: $usesCleartextTraffic")
        appendLine("- **Unprotected Exported Components**: $exportedUnprotectedCount")
        if (dangerousPermissions.isNotEmpty()) {
            appendLine("- **Sensitive Permissions (${dangerousPermissions.size})**: ${dangerousPermissions.joinToString(", ")}")
        }
        appendLine()
        appendLine("### Security Findings")
        findings.forEach {
            appendLine("- **[${it.severity.name}] ${it.title}**: ${it.detail}")
        }
    }
}

class AppSecurityAnalyzer(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    private val sensitivePermissions = setOf(
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
        "android.permission.READ_CONTACTS",
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.READ_CALL_LOG",
        "android.permission.READ_PHONE_STATE",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.REQUEST_INSTALL_PACKAGES"
    )

    suspend fun analyzeVisibleApps(): List<AnalyzedAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)

        val resolvedPackages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }.mapNotNull { it.activityInfo?.packageName }.distinct().toMutableSet()

        resolvedPackages += context.packageName

        val flags = buildPackageFlags()
        val list = resolvedPackages.mapNotNull { pkg ->
            runCatching {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, flags)
                }
                analyzePackageInfo(pm, info)
            }.getOrNull()
        }.sortedByDescending { it.riskScore }

        repository.logInfo("AppAnalyzer", "Analyzed ${list.size} visible applications")
        list
    }

    suspend fun analyzeApkUri(uri: Uri): Result<AnalyzedAppInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val pm = context.packageManager
            val tempFile = File(context.cacheDir, "inspect_target.apk")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Cannot open selected APK file")

            val flags = buildPackageFlags()
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(tempFile.absolutePath, flags)
            } ?: error("Invalid or corrupted APK archive")

            pkgInfo.applicationInfo?.apply {
                sourceDir = tempFile.absolutePath
                publicSourceDir = tempFile.absolutePath
            }

            val analyzed = analyzePackageInfo(pm, pkgInfo)
            tempFile.delete()
            repository.logInfo("AppAnalyzer", "Analyzed external APK: ${analyzed.packageName}")
            analyzed
        }.onFailure {
            repository.logError("AppAnalyzer", "APK inspection failed", it)
        }
    }

    @Suppress("DEPRECATION")
    private fun buildPackageFlags(): Int {
        var flags = PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            PackageManager.GET_PERMISSIONS
        flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            flags or PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            flags or PackageManager.GET_SIGNATURES
        }
        return flags
    }

    @Suppress("DEPRECATION")
    private fun analyzePackageInfo(pm: PackageManager, pkgInfo: PackageInfo): AnalyzedAppInfo {
        val appInfo = pkgInfo.applicationInfo
        val appName = appInfo?.loadLabel(pm)?.toString().orEmpty().ifBlank { pkgInfo.packageName }
        val versionName = pkgInfo.versionName ?: "N/A"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            pkgInfo.versionCode.toLong()
        }
        val targetSdk = appInfo?.targetSdkVersion ?: 0
        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            appInfo?.minSdkVersion ?: 0
        } else 0

        val appFlags = appInfo?.flags ?: 0
        val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isDebuggable = (appFlags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val allowsBackup = (appFlags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        val usesCleartext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            (appFlags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
        } else false

        var unprotectedExported = 0
        pkgInfo.activities?.forEach { if (it.exported && it.permission == null) unprotectedExported++ }
        pkgInfo.services?.forEach { if (it.exported && it.permission == null) unprotectedExported++ }
        pkgInfo.receivers?.forEach { if (it.exported && it.permission == null) unprotectedExported++ }
        pkgInfo.providers?.forEach {
            if (it.exported && it.readPermission == null && it.writePermission == null) {
                unprotectedExported++
            }
        }

        val requestedPerms = pkgInfo.requestedPermissions?.toList().orEmpty()
        val dangerous = requestedPerms.filter { it in sensitivePermissions }
            .map { it.substringAfterLast(".") }

        val sha256 = extractSigningSha256(pkgInfo)

        val findings = mutableListOf<AppSecurityFinding>()
        var riskScore = 0

        if (isDebuggable) {
            riskScore += 35
            findings += AppSecurityFinding("Debuggable Flag Enabled", CheckStatus.FAIL, "App permits JDWP debugger attachment and memory inspection.")
        }
        if (usesCleartext) {
            riskScore += 20
            findings += AppSecurityFinding("Cleartext HTTP Permitted", CheckStatus.WARN, "FLAG_USES_CLEARTEXT_TRAFFIC is enabled in manifest.")
        }
        if (allowsBackup) {
            riskScore += 12
            findings += AppSecurityFinding("ADB/Cloud Backup Enabled", CheckStatus.WARN, "allowBackup=true may expose app sandbox data via backup.")
        }
        if (targetSdk in 1..28) {
            riskScore += 15
            findings += AppSecurityFinding("Outdated Target SDK ($targetSdk)", CheckStatus.WARN, "Targets older Android API level missing modern runtime hardening.")
        }
        if (unprotectedExported > 2) {
            riskScore += 15
            findings += AppSecurityFinding("Multiple Exported Components ($unprotectedExported)", CheckStatus.WARN, "Exported components without permission guards increase IPC attack surface.")
        } else if (unprotectedExported > 0) {
            findings += AppSecurityFinding("Exported Components ($unprotectedExported)", CheckStatus.INFO, "Includes launcher or public intent components without custom permission.")
        }
        if (dangerous.size >= 4) {
            riskScore += 15
            findings += AppSecurityFinding("High Sensitive Permission Footprint (${dangerous.size})", CheckStatus.WARN, dangerous.joinToString(", "))
        } else if (dangerous.isNotEmpty()) {
            findings += AppSecurityFinding("Sensitive Permissions (${dangerous.size})", CheckStatus.INFO, dangerous.joinToString(", "))
        }

        if (findings.none { it.severity == CheckStatus.FAIL || it.severity == CheckStatus.WARN }) {
            findings += AppSecurityFinding("Hardened Manifest Baseline", CheckStatus.PASS, "No debuggable, cleartext, or backup flags detected.")
        }

        riskScore = riskScore.coerceIn(0, 100)
        val riskLevel = when {
            riskScore >= 45 -> "HIGH"
            riskScore >= 20 -> "MEDIUM"
            else -> "LOW"
        }

        return AnalyzedAppInfo(
            appName = appName,
            packageName = pkgInfo.packageName,
            versionName = versionName,
            versionCode = versionCode,
            targetSdk = targetSdk,
            minSdk = minSdk,
            isSystemApp = isSystem,
            isDebuggable = isDebuggable,
            allowsBackup = allowsBackup,
            usesCleartextTraffic = usesCleartext,
            exportedUnprotectedCount = unprotectedExported,
            dangerousPermissions = dangerous,
            signingSha256 = sha256,
            riskScore = riskScore,
            riskLevel = riskLevel,
            findings = findings
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSigningSha256(pkgInfo: PackageInfo): String {
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                ?: pkgInfo.signingInfo?.signingCertificateHistory?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return "Unavailable"

        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }.take(35) + "..."
        }.getOrDefault("Unavailable")
    }
}
