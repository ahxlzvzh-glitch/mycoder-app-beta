package ir.mycoder.app.data.fs

import android.content.Context
import androidx.core.content.FileProvider
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Zips the sandbox workspace for export/sharing (no external storage permission needed). */
class WorkspaceZipper(private val context: Context, private val workspace: LocalWorkspace) {

    suspend fun zip(): File? = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(outDir, "mycoder-workspace.zip")
        if (out.exists()) out.delete()
        try {
            ZipOutputStream(out.outputStream().buffered()).use { zip ->
                File(workspace.rootPath).walkTopDown()
                    .onEnter { it.name != "build" && it.name != ".git" }
                    .filter { it.isFile }
                    .take(600)
                    .forEach { file ->
                        val rel = file.absolutePath.removePrefix(workspace.rootPath).trimStart('/')
                        zip.putNextEntry(ZipEntry(rel))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
            out
        } catch (t: Throwable) {
            null
        }
    }

    fun shareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
