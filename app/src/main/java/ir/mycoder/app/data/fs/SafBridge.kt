package ir.mycoder.app.data.fs

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Storage Access Framework bridge. The user picks a folder once (OpenDocumentTree) and we
 * may read from / write to exactly that folder. This replaces the old
 * MANAGE_EXTERNAL_STORAGE + hard-coded `/sdcard` assumptions.
 */
class SafBridge(private val context: Context, private val workspace: LocalWorkspace) {

    /** Copies everything in the picked folder into the sandbox workspace. */
    suspend fun importFrom(treeUri: Uri, maxFiles: Int = 500): Int = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        var count = 0
        fun walk(dir: DocumentFile, prefix: String) {
            if (count >= maxFiles) return
            dir.listFiles().forEach { doc ->
                if (count >= maxFiles) return
                val name = doc.name ?: return@forEach
                val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                if (doc.isDirectory) {
                    walk(doc, rel)
                } else {
                    runCatching {
                        val text = context.contentResolver.openInputStream(doc.uri)?.use { it.readBytes() }
                        text?.let {
                            val file = File(workspace.rootPath, rel)
                            file.parentFile?.mkdirs()
                            file.writeBytes(it)
                            count++
                        }
                    }
                }
            }
        }
        walk(root, "")
        count
    }

    /** Writes the whole sandbox workspace into the picked folder. */
    suspend fun exportTo(treeUri: Uri, maxFiles: Int = 500): Int = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        var count = 0
        fun ensure(dir: DocumentFile, name: String): DocumentFile =
            dir.findFile(name) ?: dir.createDirectory(name) ?: dir

        fun walk(src: File, dir: DocumentFile) {
            if (count >= maxFiles) return
            src.listFiles()?.sortedBy { it.name }?.forEach { f ->
                if (count >= maxFiles) return@forEach
                if (f.isDirectory) {
                    walk(f, ensure(dir, f.name))
                } else {
                    runCatching {
                        val existing = dir.findFile(f.name)?.takeIf { it.isFile }
                        val target = existing ?: dir.createFile(mimeOf(f.name), f.name) ?: return@forEach
                        context.contentResolver.openOutputStream(target.uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                        count++
                    }
                }
            }
        }
        walk(File(workspace.rootPath), root)
        count
    }

    private fun mimeOf(name: String): String = when {
        name.endsWith(".kt") || name.endsWith(".txt") || name.endsWith(".md") -> "text/plain"
        name.endsWith(".json") -> "application/json"
        name.endsWith(".zip") -> "application/zip"
        name.endsWith(".png") -> "image/png"
        else -> "application/octet-stream"
    }
}
