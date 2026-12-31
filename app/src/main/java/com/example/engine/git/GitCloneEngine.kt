package com.example.engine.git

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.ProgressMonitor
import java.io.File

data class ClonedRepoResult(
    val repoName: String,
    val repoUrl: String,
    val localPath: String,
    val branch: String,
    val latestCommit: String,
    val fileList: List<String>
)

class GitCloneEngine(private val repository: ToolkitRepository) {

    suspend fun clonePublicRepo(
        repoUrl: String,
        reposRootDir: File,
        onProgress: (String) -> Unit
    ): Result<ClonedRepoResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = repoUrl.trim()
            require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                "URL Git harus diawali https:// atau http://"
            }
            if (!reposRootDir.exists()) reposRootDir.mkdirs()

            val baseName = cleanUrl.trimEnd('/')
                .substringAfterLast('/')
                .removeSuffix(".git")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "repo_${System.currentTimeMillis()}" }

            var targetDir = File(reposRootDir, baseName)
            var idx = 1
            while (targetDir.exists()) {
                targetDir = File(reposRootDir, "${baseName}_$idx")
                idx++
            }

            onProgress("Menyiapkan clone $cleanUrl ...")

            val git = Git.cloneRepository()
                .setURI(cleanUrl)
                .setDirectory(targetDir)
                .setDepth(1)
                .setProgressMonitor(object : ProgressMonitor {
                    override fun start(totalTasks: Int) = Unit
                    override fun beginTask(title: String?, totalWork: Int) {
                        if (!title.isNullOrBlank()) onProgress("$title...")
                    }
                    override fun update(completed: Int) = Unit
                    override fun endTask() = Unit
                    override fun isCancelled(): Boolean = false
                    override fun showDuration(enabled: Boolean) = Unit
                })
                .call()

            git.use { g ->
                val branch = runCatching { g.repository.branch ?: "HEAD" }.getOrDefault("HEAD")
                val latest = runCatching {
                    g.log().setMaxCount(1).call().firstOrNull()?.let { c ->
                        "${c.name.take(7)} — ${c.shortMessage}"
                    } ?: "No commits"
                }.getOrDefault("Unavailable")

                val files = targetDir.walkTopDown()
                    .filter { it.isFile && !it.absolutePath.contains("${File.separator}.git${File.separator}") }
                    .map { it.relativeTo(targetDir).path }
                    .sorted()
                    .take(200)
                    .toList()

                repository.logInfo("GitClone", "Cloned $cleanUrl -> ${targetDir.name} (${files.size} files)")

                ClonedRepoResult(
                    repoName = targetDir.name,
                    repoUrl = cleanUrl,
                    localPath = targetDir.absolutePath,
                    branch = branch,
                    latestCommit = latest,
                    fileList = files
                )
            }
        }.onFailure {
            repository.logError("GitClone", "Clone failed for $repoUrl", it)
        }
    }

    suspend fun listClonedRepos(reposRootDir: File): List<File> = withContext(Dispatchers.IO) {
        reposRootDir.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }.orEmpty()
    }
}
