package com.example.engine.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class WorkspaceFileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val permissions: String,
    val childCount: Int = 0
)

data class FileInspectionDetails(
    val item: WorkspaceFileItem,
    val textPreview: String?,
    val isEditableText: Boolean,
    val sha256: String,
    val md5: String
)

class WorkspaceFileManager(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    val rootDir: File = context.filesDir
    val downloadsDir: File = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: File(context.filesDir, "linux_env/downloads").apply { mkdirs() }
    val publicDownloadsDir: File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val mediaPhotosDir: File = File(context.filesDir, "linux_env/media/photos").apply { mkdirs() }
    val mediaAudioDir: File = File(context.filesDir, "linux_env/media/audio").apply { mkdirs() }
    val mediaVideoDir: File = File(context.filesDir, "linux_env/media/video").apply { mkdirs() }
    val reposDir: File = File(context.filesDir, "linux_env/repos").apply { mkdirs() }
    val wwwDir: File = File(context.filesDir, "linux_env/www").apply { mkdirs() }
    val apkDir: File = File(context.filesDir, "linux_env/apks").apply { mkdirs() }

    init {
        listOf(downloadsDir, mediaPhotosDir, mediaAudioDir, mediaVideoDir, reposDir, wwwDir, apkDir).forEach {
            if (!it.exists()) it.mkdirs()
        }
        val defaultIndex = File(wwwDir, "index.html")
        if (!defaultIndex.exists()) {
            defaultIndex.writeText(
                """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>HackerToolkit Mini Server</title>
                  <style>
                    body { background:#080C12; color:#E2E8F0; font-family:monospace; padding:24px; }
                    .card { background:#0E141E; border:1px solid #28364A; border-radius:14px; padding:18px; max-width:680px; margin:auto; }
                    h1 { color:#00E5FF; margin-top:0; }
                    a { color:#10B981; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h1>HackerToolkit HTTP Server</h1>
                    <p>ServerSocket aktif langsung dari perangkat Android Anda.</p>
                    <p>Edit file <code>linux_env/www/index.html</code> menggunakan Editor Kode di aplikasi untuk mengubah halaman ini.</p>
                  </div>
                </body>
                </html>
                """.trimIndent() + "\n"
            )
        }
    }

    suspend fun listDirectory(dirPath: String): List<WorkspaceFileItem> = withContext(Dispatchers.IO) {
        val target = File(dirPath)
        if (!target.exists() || !target.isDirectory) return@withContext emptyList()
        target.listFiles().orEmpty()
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .map { f -> f.toWorkspaceItem() }
    }

    suspend fun listFilesByExtensions(extensions: Set<String>): List<WorkspaceFileItem> = withContext(Dispatchers.IO) {
        val roots = listOf(context.filesDir, downloadsDir, publicDownloadsDir)
        val result = linkedMapOf<String, WorkspaceFileItem>()
        roots.forEach { root ->
            if (root.exists() && root.canRead()) {
                runCatching {
                    root.walkTopDown()
                        .maxDepth(5)
                        .onFail { _, _ -> }
                        .filter { it.isFile && it.extension.lowercase() in extensions }
                        .forEach { f -> result[f.absolutePath] = f.toWorkspaceItem() }
                }
            }
        }
        result.values.sortedByDescending { it.lastModified }
    }

    suspend fun inspectFile(path: String): Result<FileInspectionDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            require(file.exists() && file.isFile) { "File tidak ditemukan: $path" }
            val bytes = if (file.length() <= 512 * 1024) file.readBytes() else file.inputStream().use {
                val buf = ByteArray(64 * 1024)
                val n = it.read(buf)
                if (n > 0) buf.copyOf(n) else ByteArray(0)
            }
            val isText = isLikelyText(file.name, bytes)
            val preview = if (isText) String(bytes, Charsets.UTF_8) else null
            val sha256 = computeDigest(file, "SHA-256")
            val md5 = computeDigest(file, "MD5")

            FileInspectionDetails(
                item = file.toWorkspaceItem(),
                textPreview = preview,
                isEditableText = isText && file.length() <= 512 * 1024,
                sha256 = sha256,
                md5 = md5
            )
        }.onFailure {
            repository.logError("FileManager", "Failed inspecting $path", it)
        }
    }

    suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = name.trim()
            require(clean.isNotEmpty() && !clean.contains("/")) { "Nama folder tidak valid" }
            val target = File(parentPath, clean)
            require(!target.exists()) { "Folder sudah ada" }
            check(target.mkdirs()) { "Gagal membuat folder (periksa izin penyimpanan)" }
            Unit
        }
    }

    suspend fun createOrSaveFile(parentPath: String, fileName: String, content: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = fileName.trim()
                require(clean.isNotEmpty() && !clean.contains("/")) { "Nama file tidak valid" }
                val target = File(parentPath, clean)
                target.writeText(content)
                target
            }
        }

    suspend fun saveExistingFile(path: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            require(file.exists() && file.isFile) { "File tidak ditemukan" }
            file.writeText(content)
        }
    }

    suspend fun renameItem(path: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = newName.trim()
            require(clean.isNotEmpty() && !clean.contains("/")) { "Nama baru tidak valid" }
            val src = File(path)
            val dst = File(src.parentFile, clean)
            require(!dst.exists()) { "Nama tujuan sudah digunakan" }
            check(src.renameTo(dst)) { "Rename gagal" }
            Unit
        }
    }

    suspend fun copyItem(sourcePath: String, targetDirPath: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(sourcePath)
            val targetDir = File(targetDirPath)
            require(src.exists()) { "Sumber tidak ditemukan" }
            require(targetDir.exists() && targetDir.isDirectory) { "Folder tujuan tidak valid" }

            var dst = File(targetDir, src.name)
            if (dst.exists()) {
                val base = src.nameWithoutExtension
                val ext = if (src.extension.isNotEmpty() && !src.isDirectory) ".${src.extension}" else ""
                var idx = 1
                while (dst.exists()) {
                    dst = File(targetDir, "${base}_copy${idx}$ext")
                    idx++
                }
            }
            if (src.isDirectory) {
                src.copyRecursively(dst, overwrite = false)
            } else {
                src.copyTo(dst, overwrite = false)
            }
            repository.logInfo("FileManager", "Copied ${src.name} -> ${dst.absolutePath}")
            dst
        }.onFailure {
            repository.logError("FileManager", "Copy failed", it)
        }
    }

    suspend fun zipItem(sourcePath: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(sourcePath)
            require(src.exists()) { "Item tidak ditemukan" }
            val zipFile = File(src.parentFile, "${src.name}.zip")
            var finalZip = zipFile
            var idx = 1
            while (finalZip.exists()) {
                finalZip = File(src.parentFile, "${src.name}_$idx.zip")
                idx++
            }
            ZipOutputStream(BufferedOutputStream(FileOutputStream(finalZip))).use { zos ->
                val basePath = src.parentFile?.absolutePath ?: src.absolutePath
                addFileToZip(zos, src, basePath)
            }
            repository.logInfo("FileManager", "Zipped ${src.name} -> ${finalZip.name} (${finalZip.length()}B)")
            finalZip
        }.onFailure {
            repository.logError("FileManager", "Zip failed for $sourcePath", it)
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, basePath: String) {
        val relative = file.absolutePath.removePrefix(basePath).trimStart(File.separatorChar)
        if (file.isDirectory) {
            val children = file.listFiles().orEmpty()
            if (children.isEmpty()) {
                zos.putNextEntry(ZipEntry("$relative/"))
                zos.closeEntry()
            } else {
                children.forEach { addFileToZip(zos, it, basePath) }
            }
        } else {
            BufferedInputStream(FileInputStream(file)).use { bis ->
                val entry = ZipEntry(relative.ifBlank { file.name })
                zos.putNextEntry(entry)
                val buf = ByteArray(8192)
                while (true) {
                    val count = bis.read(buf)
                    if (count == -1) break
                    zos.write(buf, 0, count)
                }
                zos.closeEntry()
            }
        }
    }

    suspend fun unzipFile(zipPath: String, destinationDirPath: String? = null): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val zipFile = File(zipPath)
                require(zipFile.exists() && zipFile.isFile) { "File ZIP tidak ditemukan" }
                val destDir = if (destinationDirPath != null) {
                    File(destinationDirPath)
                } else {
                    File(zipFile.parentFile, zipFile.nameWithoutExtension)
                }
                if (!destDir.exists()) destDir.mkdirs()
                val canonicalDest = destDir.canonicalPath + File.separator

                var count = 0
                ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                    var entry: ZipEntry? = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(destDir, entry.name)
                        // Zip-Slip protection
                        require(outFile.canonicalPath.startsWith(canonicalDest) || outFile.canonicalPath == destDir.canonicalPath) {
                            "Entry ZIP tidak aman (Zip-Slip): ${entry.name}"
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                            count++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                repository.logInfo("FileManager", "Unzipped ${zipFile.name}: $count files -> ${destDir.name}")
                destDir
            }.onFailure {
                repository.logError("FileManager", "Unzip failed for $zipPath", it)
            }
        }

    suspend fun deleteItem(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(path)
            require(target.absolutePath != rootDir.absolutePath) { "Tidak dapat menghapus root workspace" }
            val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
            check(ok) { "Hapus gagal (mungkin izin ditolak)" }
            Unit
        }
    }

    suspend fun importUriIntoDirectory(uri: Uri, targetDirPath: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.dat"
            val dst = File(targetDirPath, displayName.replace("/", "_"))
            context.contentResolver.openInputStream(uri)?.use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Tidak dapat membaca URI yang dipilih")
            repository.logInfo("FileManager", "Imported ${dst.name} (${dst.length()} bytes)")
            dst
        }.onFailure {
            repository.logError("FileManager", "Import URI failed", it)
        }
    }

    fun getUriForFile(file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun canInstallApks(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun createInstallUnknownAppsSettingsIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else null
    }

    fun createInstallApkIntent(apkFile: File): Result<Intent> {
        return runCatching {
            require(apkFile.exists() && apkFile.isFile) { "File APK tidak ditemukan: ${apkFile.name}" }
            val uri = getUriForFile(apkFile)
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun resolveDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    fun computeDigest(file: File, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun File.toWorkspaceItem(): WorkspaceFileItem {
        val perms = buildString {
            append(if (isDirectory) "d" else "-")
            append(if (canRead()) "r" else "-")
            append(if (canWrite()) "w" else "-")
            append(if (canExecute()) "x" else "-")
        }
        return WorkspaceFileItem(
            name = name,
            path = absolutePath,
            isDirectory = isDirectory,
            sizeBytes = if (isDirectory) 0L else length(),
            lastModified = lastModified(),
            permissions = perms,
            childCount = if (isDirectory) (runCatching { listFiles()?.size ?: 0 }.getOrDefault(0)) else 0
        )
    }

    companion object {
        val CODE_EXTENSIONS = setOf("txt", "py", "html", "htm", "kt", "kts", "json", "js", "sh", "md", "xml", "css", "csv", "log", "conf", "ini", "yaml", "yml")
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "aac", "flac", "3gp")
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")
    }

    private fun isLikelyText(name: String, sample: ByteArray): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in CODE_EXTENSIONS) return true
        if (sample.isEmpty()) return true
        val nonPrintable = sample.count { b ->
            val c = b.toInt() and 0xFF
            c < 0x09 || (c in 0x0E..0x1F)
        }
        return nonPrintable.toFloat() / sample.size < 0.05f
    }
}
