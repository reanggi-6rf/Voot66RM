package com.example.engine.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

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

    suspend fun listDirectory(dirPath: String): List<WorkspaceFileItem> = withContext(Dispatchers.IO) {
        val target = File(dirPath)
        if (!target.exists() || !target.isDirectory) return@withContext emptyList()
        target.listFiles().orEmpty()
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .map { f ->
                val perms = buildString {
                    append(if (f.isDirectory) "d" else "-")
                    append(if (f.canRead()) "r" else "-")
                    append(if (f.canWrite()) "w" else "-")
                    append(if (f.canExecute()) "x" else "-")
                }
                WorkspaceFileItem(
                    name = f.name,
                    path = f.absolutePath,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isDirectory) 0L else f.length(),
                    lastModified = f.lastModified(),
                    permissions = perms,
                    childCount = if (f.isDirectory) (f.listFiles()?.size ?: 0) else 0
                )
            }
    }

    suspend fun inspectFile(path: String): Result<FileInspectionDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            require(file.exists() && file.isFile) { "File not found: $path" }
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
                item = WorkspaceFileItem(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = false,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    permissions = "${if (file.canRead()) "r" else "-"}${if (file.canWrite()) "w" else "-"}${if (file.canExecute()) "x" else "-"}"
                ),
                textPreview = preview,
                isEditableText = isText && file.length() <= 256 * 1024,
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
            require(clean.isNotEmpty() && !clean.contains("/")) { "Invalid folder name" }
            val target = File(parentPath, clean)
            require(!target.exists()) { "Folder already exists" }
            check(target.mkdirs()) { "Unable to create directory" }
            Unit
        }
    }

    suspend fun createOrSaveFile(parentPath: String, fileName: String, content: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = fileName.trim()
                require(clean.isNotEmpty() && !clean.contains("/")) { "Invalid file name" }
                val target = File(parentPath, clean)
                target.writeText(content)
                target
            }
        }

    suspend fun saveExistingFile(path: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            require(file.exists() && file.isFile) { "File not found" }
            file.writeText(content)
        }
    }

    suspend fun renameItem(path: String, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = newName.trim()
            require(clean.isNotEmpty() && !clean.contains("/")) { "Invalid name" }
            val src = File(path)
            val dst = File(src.parentFile, clean)
            require(!dst.exists()) { "Target name already exists" }
            check(src.renameTo(dst)) { "Rename failed" }
            Unit
        }
    }

    suspend fun deleteItem(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(path)
            require(target.absolutePath != rootDir.absolutePath) { "Cannot delete root workspace" }
            val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
            check(ok) { "Delete failed" }
            Unit
        }
    }

    suspend fun importUriIntoDirectory(uri: Uri, targetDirPath: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.dat"
            val dst = File(targetDirPath, displayName.replace("/", "_"))
            context.contentResolver.openInputStream(uri)?.use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected URI")
            repository.logInfo("FileManager", "Imported ${dst.name} (${dst.length()} bytes)")
            dst
        }.onFailure {
            repository.logError("FileManager", "Import URI failed", it)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private fun computeDigest(file: File, algorithm: String): String {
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

    private fun isLikelyText(name: String, sample: ByteArray): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in setOf("txt", "sh", "md", "json", "xml", "log", "conf", "ini", "csv", "py", "kt", "yaml", "yml")) {
            return true
        }
        if (sample.isEmpty()) return true
        val nonPrintable = sample.count { b ->
            val c = b.toInt() and 0xFF
            c < 0x09 || (c in 0x0E..0x1F)
        }
        return nonPrintable.toFloat() / sample.size < 0.05f
    }
}
