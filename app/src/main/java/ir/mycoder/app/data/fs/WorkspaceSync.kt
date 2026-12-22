package ir.mycoder.app.data.fs

import ir.mycoder.app.data.repo.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Keeps the Room index of files in step with what is really on disk in the sandbox
 * workspace. The agent writes through the FileSystemPort, so after every run we rescan.
 */
object WorkspaceSync {

    private val skip = setOf("build", ".git", "__pycache__", ".gradle", "node_modules")

    suspend fun sync(
        workspace: LocalWorkspace,
        fileRepo: FileRepository,
        projectId: String,
        maxFileBytes: Long = 512 * 1024,
        maxFiles: Int = 400,
    ) = withContext(Dispatchers.IO) {
        val root = File(workspace.rootPath)
        val seen = mutableSetOf<String>()
        root.walkTopDown()
            .onEnter { it.name !in skip }
            .filter { it.isFile && it.length() <= maxFileBytes }
            .take(maxFiles)
            .forEach { file ->
                val rel = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
                seen += rel
                val text = runCatching { file.readText() }.getOrNull() ?: return@forEach
                val known = fileRepo.read(projectId, rel)
                if (known != text) fileRepo.write(projectId, rel, text)
            }
        fileRepo.all(projectId).map { it.path }.filterNot { it in seen }.forEach { stale ->
            fileRepo.delete(projectId, stale)
        }
    }
}
