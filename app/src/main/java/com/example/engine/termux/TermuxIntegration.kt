package com.example.engine.termux

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.local.ToolkitRepository

data class TermuxLaunchResult(
    val success: Boolean,
    val message: String
)

class TermuxIntegration(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    fun isTermuxInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo("com.termux", PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo("com.termux", 0)
            }
            true
        }.getOrDefault(false)
    }

    fun hasRunCommandPermission(): Boolean {
        return context.checkSelfPermission("com.termux.permission.RUN_COMMAND") ==
            PackageManager.PERMISSION_GRANTED
    }

    fun runInTermux(
        executablePath: String,
        arguments: Array<String> = emptyArray(),
        workDir: String? = null,
        background: Boolean = false
    ): TermuxLaunchResult {
        if (!isTermuxInstalled()) {
            val msg = "Termux (com.termux) tidak terpasang di perangkat ini. Install Termux dari F-Droid/GitHub untuk menjalankan Python/Bash penuh."
            repository.logWarn("Termux", msg)
            return TermuxLaunchResult(false, msg)
        }

        return try {
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", executablePath)
                if (arguments.isNotEmpty()) {
                    putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arguments)
                }
                if (!workDir.isNullOrBlank()) {
                    putExtra("com.termux.RUN_COMMAND_WORKDIR", workDir)
                }
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", background)
                putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && background) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            val msg = "Intent com.termux.RUN_COMMAND dikirim: $executablePath ${arguments.joinToString(" ")}"
            repository.logInfo("Termux", msg)
            TermuxLaunchResult(true, msg)
        } catch (e: SecurityException) {
            val msg = "Izin Termux ditolak: ${e.message}. Pastikan allow-external-apps=true di ~/.termux/termux.properties dan izin com.termux.permission.RUN_COMMAND diberikan."
            repository.logError("Termux", msg, e)
            TermuxLaunchResult(false, msg)
        } catch (e: Exception) {
            val msg = "Gagal menjalankan di Termux: ${e.javaClass.simpleName}: ${e.message}"
            repository.logError("Termux", msg, e)
            TermuxLaunchResult(false, msg)
        }
    }

    fun runPythonCode(code: String): TermuxLaunchResult {
        return runInTermux(
            executablePath = "/data/data/com.termux/files/usr/bin/python3",
            arguments = arrayOf("-c", code),
            background = false
        )
    }

    fun runBashCommand(command: String): TermuxLaunchResult {
        return runInTermux(
            executablePath = "/data/data/com.termux/files/usr/bin/bash",
            arguments = arrayOf("-c", command),
            background = false
        )
    }

    fun runScriptFile(scriptPath: String): TermuxLaunchResult {
        val ext = scriptPath.substringAfterLast('.', "").lowercase()
        val interp = if (ext == "py") {
            "/data/data/com.termux/files/usr/bin/python3"
        } else {
            "/data/data/com.termux/files/usr/bin/bash"
        }
        return runInTermux(
            executablePath = interp,
            arguments = arrayOf(scriptPath),
            background = false
        )
    }
}
