package ir.mycoder.app.data.fs

import ir.mycoder.app.domain.port.FileSystemPort
import ir.mycoder.app.domain.port.GrepHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The agent workspace is a real directory inside the app sandbox
 * (`filesDir/workspace`). That keeps three promises from the rewrite:
 *   1. no MANAGE_EXTERNAL_STORAGE / no broad storage permission,
 *   2. shell commands have a genuine working directory,
 *   3. user folders are reachable only through SAF import/export, never silently.
 */
class LocalWorkspace(
    private val root: File,
) : FileSystemPort {

    init {
        if (!root.exists()) root.mkdirs()
    }

    val rootPath: String get() = root.absolutePath

    override suspend fun workspaceRootName(): String = root.name

    override suspend fun ls(dir: String): List<String> = withContext(Dispatchers.IO) {
        val target = resolve(dir) ?: return@withContext emptyList()
        if (!target.isDirectory) return@withContext listOf("(not a directory: $dir)")
        (target.listFiles() ?: emptyArray())
            .sortedBy { it.name.lowercase() }
            .map { if (it.isDirectory) it.name + "/" else it.name }
    }

    override suspend fun read(path: String): String? = withContext(Dispatchers.IO) {
        val file = resolve(path) ?: return@withContext null
        if (!file.isFile || file.length() > MAX_FILE) return@withContext null
        runCatching { file.readText() }.getOrNull()
    }

    override suspend fun write(path: String, content: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolve(path) ?: return@withContext false
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content)
        }.isSuccess
    }

    override suspend fun edit(path: String, oldText: String, newText: String, replaceAll: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val file = resolve(path) ?: return@withContext false
            if (!file.isFile) return@withContext false
            val current = runCatching { file.readText() }.getOrNull() ?: return@withContext false
            if (!current.contains(oldText)) return@withContext false
            val updated = if (replaceAll) current.replace(oldText, newText) else current.replaceFirst(oldText, newText)
            runCatching { file.writeText(updated) }.isSuccess
        }

    override suspend fun delete(path: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolve(path) ?: return@withContext false
        runCatching { if (file.isDirectory) file.deleteRecursively() else file.delete() }.getOrDefault(false)
    }

    override suspend fun find(pattern: String, dir: String): List<String> = withContext(Dispatchers.IO) {
        val base = resolve(dir) ?: return@withContext emptyList()
        val raw = pattern.trim().lowercase()
        val ext = if (raw.startsWith("*.")) raw.removePrefix("*.") else null
        val needle = raw.removePrefix("*").removeSuffix("*")
        val out = mutableListOf<String>()
        base.walkTopDown()
            .onEnter { it.name != "build" && it.name != ".git" }
            .filter { it.isFile }
            .forEach { f ->
                val rel = relative(f)
                val hit = if (ext != null) rel.lowercase().endsWith(".$ext") else rel.lowercase().contains(needle)
                if (hit && out.size < 400) out += rel
            }
        out
    }

    override suspend fun grep(pattern: String, dir: String): List<GrepHit> = withContext(Dispatchers.IO) {
        val base = resolve(dir) ?: return@withContext emptyList()
        val needle = pattern.lowercase()
        val hits = mutableListOf<GrepHit>()
        base.walkTopDown()
            .onEnter { it.name != "build" && it.name != ".git" }
            .filter { it.isFile && it.length() <= MAX_FILE && !isBinary(it.name) }
            .take(400)
            .forEach { f ->
                val rel = relative(f)
                runCatching {
                    f.useLines { lines ->
                        var no = 0
                        for (line in lines) {
                            no++
                            if (line.lowercase().contains(needle)) {
                                hits += GrepHit(rel, no, line.trim())
                                if (hits.size >= 120) return@useLines
                            }
                        }
                    }
                }
            }
        hits
    }

    override suspend fun tree(maxEntries: Int): String = withContext(Dispatchers.IO) {
        val out = StringBuilder()
        var count = 0
        root.walkTopDown()
            .onEnter { it.name != "build" && it.name != ".git" }
            .forEach { f ->
                if (count >= maxEntries) return@withContext out.toString()
                count++
                val depth = relative(f).count { it == '/' }
                out.append("  ".repeat(depth)).append(relative(f)).append('\n')
            }
        out.toString()
    }

    private fun resolve(path: String): File? {
        val clean = path.trim().trimStart('/', '.').replace('\\', '/')
        if (clean.split('/').any { it == ".." }) return null
        val f = if (clean.isEmpty()) root else File(root, clean)
        return if (f.canonicalPath == root.canonicalPath || f.canonicalPath.startsWith(root.canonicalPath + File.separator)) f else null
    }

    private fun relative(file: File): String =
        file.absolutePath.removePrefix(root.absolutePath).trimStart(File.separatorChar).replace('\\', '/')

    private fun isBinary(name: String): Boolean =
        BINARY_EXT.any { name.lowercase().endsWith(it) }

    private companion object {
        const val MAX_FILE = 512L * 1024
        val BINARY_EXT = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".mp4", ".mp3", ".zip", ".apk", ".dex", ".so", ".aar", ".jar")
    }
}
