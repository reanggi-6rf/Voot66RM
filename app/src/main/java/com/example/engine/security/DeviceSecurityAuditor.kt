package com.example.engine.security

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.system.Os
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SecurityCheckItem(
    val title: String,
    val value: String,
    val status: CheckStatus,
    val detail: String
)

enum class CheckStatus { PASS, WARN, FAIL, INFO }

data class DeviceAuditResult(
    val manufacturer: String,
    val model: String,
    val brand: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val kernelVersion: String,
    val architecture: String,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val totalStorageGb: Double,
    val freeStorageGb: Double,
    val buildFingerprint: String,
    val buildTags: String,
    val selinuxStatus: String,
    val checks: List<SecurityCheckItem>,
    val securityScore: Int,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Device Security Audit")
        appendLine("- **Device**: $manufacturer $model ($brand)")
        appendLine("- **Android**: $androidVersion (API $sdkInt)")
        appendLine("- **Security Patch**: $securityPatch")
        appendLine("- **Kernel**: $kernelVersion")
        appendLine("- **Architecture**: $architecture ($cpuCores cores)")
        appendLine("- **RAM**: ${availableRamMb}MB free / ${totalRamMb}MB total")
        appendLine("- **Storage**: ${"%.2f".format(Locale.US, freeStorageGb)}GB free / ${"%.2f".format(Locale.US, totalStorageGb)}GB total")
        appendLine("- **SELinux**: $selinuxStatus")
        appendLine("- **Security Score**: $securityScore / 100")
        appendLine()
        appendLine("### Security Checks")
        checks.forEach {
            appendLine("- **[${it.status.name}] ${it.title}**: ${it.value} — ${it.detail}")
        }
    }
}

class DeviceSecurityAuditor(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    suspend fun runAudit(): DeviceAuditResult = withContext(Dispatchers.IO) {
        val uname = runCatching { Os.uname() }.getOrNull()
        val kernel = if (uname != null) "${uname.sysname} ${uname.release} (${uname.machine})" else "Unavailable"

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availRamMb = memInfo.availMem / (1024 * 1024)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorageGb = (statFs.blockCountLong * statFs.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val freeStorageGb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)

        val securityPatch = Build.VERSION.SECURITY_PATCH ?: "Unknown"
        val buildTags = Build.TAGS ?: "Unknown"
        val buildType = Build.TYPE ?: "Unknown"
        val selinux = readSeLinuxStatus()

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = keyguard?.isDeviceSecure == true

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val encryptionStatus = dpm?.storageEncryptionStatus ?: DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED
        val isEncrypted = encryptionStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE ||
            encryptionStatus == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER

        val adbEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)

        val devOptionsEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        }.getOrDefault(false)

        val isAppDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        val patchStatus = evaluatePatchFreshness(securityPatch)

        val checks = mutableListOf<SecurityCheckItem>()
        checks += SecurityCheckItem(
            title = "Screen Lock & Biometric Guard",
            value = if (isDeviceSecure) "Enabled" else "Not Set",
            status = if (isDeviceSecure) CheckStatus.PASS else CheckStatus.FAIL,
            detail = if (isDeviceSecure) "Device requires PIN, pattern, password, or biometric unlock."
            else "No secure lock screen detected; physical access exposes device data."
        )
        checks += SecurityCheckItem(
            title = "Storage Encryption",
            value = when (encryptionStatus) {
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE -> "Active (FDE/FBE)"
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> "Active (File-Based)"
                DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "Inactive"
                else -> "Status Code $encryptionStatus"
            },
            status = if (isEncrypted) CheckStatus.PASS else CheckStatus.WARN,
            detail = if (isEncrypted) "User data partition is hardware/OS encrypted at rest."
            else "Encryption status could not be confirmed active."
        )
        checks += SecurityCheckItem(
            title = "Android Security Patch",
            value = securityPatch,
            status = patchStatus,
            detail = when (patchStatus) {
                CheckStatus.PASS -> "Security patch level is recent."
                CheckStatus.WARN -> "Security patch may be older than 6 months; check system updates."
                else -> "Unable to parse security patch date."
            }
        )
        checks += SecurityCheckItem(
            title = "Build Integrity & Signing",
            value = "$buildType / $buildTags",
            status = if (buildTags.contains("release-keys") && buildType == "user") CheckStatus.PASS else CheckStatus.WARN,
            detail = if (buildTags.contains("release-keys")) "Official release-keys build signature."
            else "Non-release build tags ($buildTags) detected (common on emulators/custom ROMs)."
        )
        checks += SecurityCheckItem(
            title = "USB Debugging (ADB)",
            value = if (adbEnabled) "Enabled" else "Disabled",
            status = if (adbEnabled) CheckStatus.WARN else CheckStatus.PASS,
            detail = if (adbEnabled) "ADB is active; keep disabled when not actively debugging."
            else "ADB interface is disabled."
        )
        checks += SecurityCheckItem(
            title = "Developer Options",
            value = if (devOptionsEnabled) "Enabled" else "Disabled",
            status = if (devOptionsEnabled) CheckStatus.INFO else CheckStatus.PASS,
            detail = if (devOptionsEnabled) "Developer options menu is active on this device."
            else "Developer options menu is turned off."
        )
        checks += SecurityCheckItem(
            title = "SELinux Enforcement",
            value = selinux,
            status = when {
                selinux.equals("Enforcing", ignoreCase = true) -> CheckStatus.PASS
                selinux.equals("Permissive", ignoreCase = true) -> CheckStatus.FAIL
                else -> CheckStatus.INFO
            },
            detail = "Mandatory Access Control policy state reported by kernel/system."
        )
        checks += SecurityCheckItem(
            title = "Toolkit Binary Flags",
            value = if (isAppDebuggable) "Debug Build" else "Release Build",
            status = CheckStatus.INFO,
            detail = "Indicates whether this APK was compiled with android:debuggable=true."
        )

        var score = 100
        checks.forEach { item ->
            when (item.status) {
                CheckStatus.FAIL -> score -= 22
                CheckStatus.WARN -> score -= 10
                else -> Unit
            }
        }
        score = score.coerceIn(0, 100)

        repository.logInfo("DeviceAudit", "Completed device audit: score=$score, SDK=${Build.VERSION.SDK_INT}")

        DeviceAuditResult(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            brand = Build.BRAND,
            androidVersion = Build.VERSION.RELEASE ?: "10+",
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = securityPatch,
            kernelVersion = kernel,
            architecture = Build.SUPPORTED_ABIS.joinToString(", "),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            totalStorageGb = totalStorageGb,
            freeStorageGb = freeStorageGb,
            buildFingerprint = Build.FINGERPRINT,
            buildTags = buildTags,
            selinuxStatus = selinux,
            checks = checks,
            securityScore = score
        )
    }

    private fun readSeLinuxStatus(): String {
        runCatching {
            val file = File("/sys/fs/selinux/enforce")
            if (file.exists() && file.canRead()) {
                val raw = file.readText().trim()
                return when (raw) {
                    "1" -> "Enforcing"
                    "0" -> "Permissive"
                    else -> raw
                }
            }
        }
        return runCatching {
            val proc = ProcessBuilder("/system/bin/getenforce")
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            out.ifBlank { "Sandboxed (API Restricted)" }
        }.getOrDefault("Sandboxed (SELinux Isolates Apps)")
    }

    private fun evaluatePatchFreshness(patch: String): CheckStatus {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date: Date = sdf.parse(patch) ?: return CheckStatus.INFO
            val ageDays = (System.currentTimeMillis() - date.time) / (1000L * 60 * 60 * 24)
            if (ageDays <= 185) CheckStatus.PASS else CheckStatus.WARN
        }.getOrDefault(CheckStatus.INFO)
    }
}
