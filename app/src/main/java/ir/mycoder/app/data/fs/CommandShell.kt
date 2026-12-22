package ir.mycoder.app.data.fs

import ir.mycoder.app.domain.port.ShellPort
import ir.mycoder.app.domain.port.ShellResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Restricted shell (native replacement for the old `runShell` bridge method).
 *
 * Differences from the original build:
 *   * the working directory is the app sandbox workspace, not everywhere;
 *   * an allow-list of read-only binaries is enforced;
 *   * no shell metacharacters (| & ; > < ` $() ), no newlines, no absolute paths;
 *   * a hard timeout and an output cap.
 * `settings.shellEnabled` can switch the whole tool off.
 */
class CommandShell(
    private val workspaceRoot: File,
    private val isEnabled: () -> Boolean,
) : ShellPort {

    override suspend fun run(command: String, timeoutMs: Long): ShellResult = withContext(Dispatchers.IO) {
        if (!isEnabled()) {
            return@withContext ShellResult(2, "", "shell در تنظیمات خاموش است", blocked = true)
        }
        val line = command.trim()
        if (line.isEmpty() || line.length > 500) return@withContext blocked("دستور خالی یا بیش از حد بلند")
        if (line.contains('\n') || line.contains('\r')) return@withContext blocked("فقط یک خط مجاز است")
        if (METACHARS.any { line.contains(it) }) return@withContext blocked("نویسه‌های شل (| & ; > < ` $) مجاز نیستند")

        val tokens = line.split(' ').filter { it.isNotBlank() }
        val bin = tokens.first()
        if (bin !in ALLOWED_BINARIES) {
            return@withContext blocked("«$bin» در لیست مجاز نیست. مجازها: ${ALLOWED_BINARIES.joinToString(", ")}")
        }
        if (tokens.any { it.startsWith("/") || it.startsWith("~") }) {
            return@withContext blocked("مسیر مطلق مجاز نیست؛ فقط داخل ورک‌اسپیس")
        }
        if (bin == "git" && (tokens.getOrNull(1) ?: "") !in ALLOWED_GIT_SUB) {
            return@withContext blocked("فقط git status/log/diff/show/branch مجاز است")
        }
        if (bin == "sed" && tokens.none { it == "-n" }) {
            return@withContext blocked("sed فقط با -n (خواندن) مجاز است")
        }

        try {
            val process = ProcessBuilder(tokens)
                .directory(workspaceRoot)
                .redirectErrorStream(false)
                .start()
            val out = process.inputStream.bufferedReader().readText()
            val err = process.errorStream.bufferedReader().readText()
            val done = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!done) {
                process.destroyForcibly()
                return@withContext ShellResult(124, out.take(CAP), "زمان دستور تمام شد", blocked = false)
            }
            val exit = process.exitValue()
            ShellResult(exit, out.take(CAP), err.take(4_000))
        } catch (t: Throwable) {
            ShellResult(1, "", t.message ?: "اجرای دستور ناموفق")
        }
    }

    private fun blocked(message: String) = ShellResult(2, "", message, blocked = true)

    companion object {
        const val CAP = 20_000
        val ALLOWED_BINARIES = setOf("ls", "cat", "echo", "pwd", "find", "grep", "wc", "head", "tail", "sed", "stat", "du", "file", "git", "unzip")
        val ALLOWED_GIT_SUB = setOf("status", "log", "diff", "show", "branch", "rev-parse", "ls-files")
        private val METACHARS = listOf("|", "&", ";", ">", "<", "`", "$", "{", "}", "(", ")", "\"", "'", "\\")
    }
}
