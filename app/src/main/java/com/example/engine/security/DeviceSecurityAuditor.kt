package com.example.engine.security

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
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

data class RootDetectionResult(
    val isRootIndicated: Boolean,
    val indicators: List<String>
)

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
    val verifiedBootState: String,
    val rootDetected: Boolean,
    val rootIndicators: List<String>,
    val checks: List<SecurityCheckItem>,
    val securityScore: Int,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Audit Keamanan Perangkat (Device Audit)")
        appendLine("- **Perangkat**: $manufacturer $model ($brand)")
        appendLine("- **Android**: $androidVersion (API $sdkInt)")
        appendLine("- **Security Patch**: $securityPatch")
        appendLine("- **Kernel**: $kernelVersion")
        appendLine("- **Arsitektur**: $architecture ($cpuCores core)")
        appendLine("- **RAM**: ${availableRamMb}MB bebas / ${totalRamMb}MB total")
        appendLine("- **Penyimpanan**: ${"%.2f".format(Locale.US, freeStorageGb)}GB bebas / ${"%.2f".format(Locale.US, totalStorageGb)}GB total")
        appendLine("- **SELinux**: $selinuxStatus")
        appendLine("- **Verified Boot**: $verifiedBootState")
        appendLine("- **Indikasi Root**: ${if (rootDetected) "TERDETEKSI (${rootIndicators.joinToString(", ")})" else "Tidak terdeteksi"}")
        appendLine("- **Skor Keamanan**: $securityScore / 100")
        appendLine()
        appendLine("### Hasil Pemeriksaan")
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
        val kernel = if (uname != null) "${uname.sysname} ${uname.release} (${uname.machine})" else "Tidak tersedia"

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availRamMb = memInfo.availMem / (1024 * 1024)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorageGb = (statFs.blockCountLong * statFs.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val freeStorageGb = (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)

        val securityPatch = Build.VERSION.SECURITY_PATCH ?: "Tidak diketahui"
        val buildTags = Build.TAGS ?: "Tidak diketahui"
        val buildType = Build.TYPE ?: "Tidak diketahui"
        val selinux = readSeLinuxStatus()
        val verifiedBoot = readSystemProperty("ro.boot.verifiedbootstate").ifBlank { "Dibatasi OS" }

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

        val hasStrongBox = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
        } else false
        val hasFingerprint = context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)

        val isAppDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val rootCheck = detectRootIndicators()
        val patchStatus = evaluatePatchFreshness(securityPatch)

        val checks = mutableListOf<SecurityCheckItem>()
        checks += SecurityCheckItem(
            title = "Kunci Layar Aman",
            value = if (isDeviceSecure) "Aktif (PIN/Pola/Sandi/Biometrik)" else "Belum Diatur",
            status = if (isDeviceSecure) CheckStatus.PASS else CheckStatus.FAIL,
            detail = if (isDeviceSecure) "Perangkat dilindungi autentikasi layar kunci."
            else "Belum ada kunci layar aman; akses fisik dapat langsung membuka data."
        )
        checks += SecurityCheckItem(
            title = "Enkripsi Penyimpanan",
            value = when (encryptionStatus) {
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE -> "Aktif (FDE/FBE)"
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> "Aktif (File-Based / FBE)"
                DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "Tidak Aktif"
                else -> "Kode Status $encryptionStatus"
            },
            status = if (isEncrypted) CheckStatus.PASS else CheckStatus.WARN,
            detail = if (isEncrypted) "Partisi data pengguna dienkripsi oleh OS/perangkat keras."
            else "Status enkripsi belum dapat dipastikan aktif."
        )
        checks += SecurityCheckItem(
            title = "Deteksi Indikasi Root (Pasif)",
            value = if (rootCheck.isRootIndicated) "Terdeteksi (${rootCheck.indicators.size} indikator)" else "Tidak Terdeteksi",
            status = if (rootCheck.isRootIndicated) CheckStatus.WARN else CheckStatus.PASS,
            detail = if (rootCheck.isRootIndicated) {
                "Indikator: ${rootCheck.indicators.joinToString("; ")}. Pemeriksaan dilakukan pasif tanpa eskalasi hak akses."
            } else {
                "Tidak ditemukan binary 'su', test-keys, atau paket root umum yang terlihat dari sandbox aplikasi."
            }
        )
        checks += SecurityCheckItem(
            title = "Patch Keamanan Android",
            value = securityPatch,
            status = patchStatus,
            detail = when (patchStatus) {
                CheckStatus.PASS -> "Tingkat patch keamanan tergolong mutakhir (<= 6 bulan)."
                CheckStatus.WARN -> "Patch keamanan lebih dari 6 bulan; disarankan cek pembaruan sistem."
                else -> "Tanggal patch keamanan tidak dapat diurai."
            }
        )
        checks += SecurityCheckItem(
            title = "SELinux Enforcement",
            value = selinux,
            status = when {
                selinux.equals("Enforcing", ignoreCase = true) -> CheckStatus.PASS
                selinux.equals("Permissive", ignoreCase = true) -> CheckStatus.FAIL
                else -> CheckStatus.INFO
            },
            detail = "Status Mandatory Access Control (MAC) kernel. Pada Android non-root akses baca langsung bisa dibatasi."
        )
        checks += SecurityCheckItem(
            title = "Verified Boot State",
            value = verifiedBoot,
            status = when (verifiedBoot.lowercase(Locale.US)) {
                "green" -> CheckStatus.PASS
                "yellow" -> CheckStatus.WARN
                "orange", "red" -> CheckStatus.FAIL
                else -> CheckStatus.INFO
            },
            detail = "Status verifikasi integritas bootloader ('green' = terkunci & resmi)."
        )
        checks += SecurityCheckItem(
            title = "Integritas Build & Signature",
            value = "$buildType / $buildTags",
            status = if (buildTags.contains("release-keys") && buildType == "user") CheckStatus.PASS else CheckStatus.WARN,
            detail = if (buildTags.contains("release-keys")) "Tanda tangan build resmi (release-keys)."
            else "Build non-rilis ($buildTags) terdeteksi (umum pada emulator/custom ROM)."
        )
        checks += SecurityCheckItem(
            title = "USB Debugging (ADB)",
            value = if (adbEnabled) "Aktif" else "Nonaktif",
            status = if (adbEnabled) CheckStatus.WARN else CheckStatus.PASS,
            detail = if (adbEnabled) "ADB aktif; matikan kembali bila sedang tidak melakukan debugging."
            else "Antarmuka ADB nonaktif."
        )
        checks += SecurityCheckItem(
            title = "Opsi Pengembang",
            value = if (devOptionsEnabled) "Aktif" else "Nonaktif",
            status = if (devOptionsEnabled) CheckStatus.INFO else CheckStatus.PASS,
            detail = if (devOptionsEnabled) "Menu opsi pengembang aktif di perangkat ini."
            else "Menu opsi pengembang nonaktif."
        )
        checks += SecurityCheckItem(
            title = "Keamanan Perangkat Keras",
            value = buildString {
                append(if (hasStrongBox) "StrongBox: Ada" else "StrongBox: Tidak")
                append(" | ")
                append(if (hasFingerprint) "Biometrik: Ada" else "Biometrik: Tidak")
            },
            status = if (hasStrongBox || hasFingerprint) CheckStatus.PASS else CheckStatus.INFO,
            detail = "Fitur chip keamanan keystore keras dan sensor biometrik."
        )
        checks += SecurityCheckItem(
            title = "Flag Build Aplikasi Ini",
            value = if (isAppDebuggable) "Debug Build" else "Release Build",
            status = CheckStatus.INFO,
            detail = "Menunjukkan apakah APK Hacker Toolkit ini dikompilasi dengan mode debuggable."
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

        repository.logInfo("DeviceAudit", "Completed device audit: score=$score, root=${rootCheck.isRootIndicated}, SDK=${Build.VERSION.SDK_INT}")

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
            verifiedBootState = verifiedBoot,
            rootDetected = rootCheck.isRootIndicated,
            rootIndicators = rootCheck.indicators,
            checks = checks,
            securityScore = score
        )
    }

    private fun detectRootIndicators(): RootDetectionResult {
        val indicators = mutableListOf<String>()

        if (Build.TAGS?.contains("test-keys") == true) {
            indicators += "Build TAGS mengandung test-keys"
        }

        val suPaths = listOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/su/bin/su",
            "/system/xbin/daemonsu"
        )
        suPaths.forEach { path ->
            if (runCatching { File(path).exists() }.getOrDefault(false)) {
                indicators += "File ditemukan: $path"
            }
        }

        val magiskPaths = listOf("/sbin/.magisk", "/data/adb/magisk", "/data/adb/ksu")
        magiskPaths.forEach { path ->
            if (runCatching { File(path).exists() }.getOrDefault(false)) {
                indicators += "Jejak root manager: $path"
            }
        }

        val rootPackages = listOf(
            "com.topjohnwu.magisk",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.noshufou.android.su",
            "me.weishu.kernelsu"
        )
        val pm = context.packageManager
        rootPackages.forEach { pkg ->
            val exists = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            }.getOrDefault(false)
            if (exists) indicators += "Paket root terpasang: $pkg"
        }

        val sysWritable = runCatching { File("/system").canWrite() }.getOrDefault(false)
        if (sysWritable) indicators += "Partisi /system dapat ditulis (rw)"

        return RootDetectionResult(
            isRootIndicated = indicators.isNotEmpty(),
            indicators = indicators.distinct()
        )
    }

    private fun readSystemProperty(prop: String): String {
        return runCatching {
            val proc = ProcessBuilder("/system/bin/getprop", prop)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            out
        }.getOrDefault("")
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
            out.ifBlank { "Sandboxed (dibatasi Android non-root)" }
        }.getOrDefault("Sandboxed (SELinux aktif & membatasi akses)")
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
