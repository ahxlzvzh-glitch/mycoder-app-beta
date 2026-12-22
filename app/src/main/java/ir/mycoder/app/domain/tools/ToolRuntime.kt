package ir.mycoder.app.domain.tools

import ir.mycoder.app.domain.model.ToolCall
import ir.mycoder.app.domain.model.ToolResult
import ir.mycoder.app.domain.port.BrowserAction
import ir.mycoder.app.domain.port.BrowserPort
import ir.mycoder.app.domain.port.FileSystemPort
import ir.mycoder.app.domain.port.MemoryStorePort
import ir.mycoder.app.domain.port.ShellPort
import ir.mycoder.app.domain.port.WebSearchPort
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Collects the working plan produced by `todo_write`. */
interface TodoSink {
    fun update(items: List<String>)
}

/**
 * Executes JSON tool calls against the injected ports. Pure enough to test with fakes;
 * every real side effect lives behind a port.
 */
class ToolRuntime(
    private val files: FileSystemPort,
    private val shell: ShellPort,
    private val web: WebSearchPort,
    private val browser: BrowserPort,
    private val memory: MemoryStorePort,
    private val todoSink: TodoSink,
) {

    suspend fun run(call: ToolCall): ToolResult = try {
        when (call.name) {
            "read_file" -> readFile(call)
            "write_file" -> writeFile(call)
            "edit_file" -> editFile(call)
            "delete_file" -> deleteFile(call)
            "list_dir" -> listDir(call)
            "find_files" -> findFiles(call)
            "grep" -> grep(call)
            "shell" -> shell(call)
            "web_search" -> webSearch(call)
            "web_fetch" -> webFetch(call)
            "browser_open" -> browserOpen(call)
            "browser_act" -> browserAct(call)
            "screenshot" -> screenshot(call)
            "todo_write" -> todoWrite(call)
            "memory_write" -> memoryWrite(call)
            "finish" -> finish(call)
            else -> ToolResult(call.id, call.name, false, "ابزار ناشناخته: ${call.name}")
        }
    } catch (t: Throwable) {
        ToolResult(call.id, call.name, false, "خطای ابزار ${call.name}: ${t.message ?: t::class.simpleName}")
    }

    private suspend fun readFile(call: ToolCall): ToolResult {
        val path = call.stringArg("path") ?: return missing(call, "path")
        val content = files.read(path) ?: return ToolResult(call.id, call.name, false, "فایل پیدا نشد: $path")
        return ok(call, content.withLineNumbers().take(20_000))
    }

    private suspend fun writeFile(call: ToolCall): ToolResult {
        val path = call.stringArg("path") ?: return missing(call, "path")
        val content = call.stringArg("content") ?: ""
        val done = files.write(path, content)
        return ToolResult(
            call.id, call.name, done,
            if (done) "نوشته شد: $path (${content.length} کاراکتر)" else "نوشتن ناموفق: $path",
        )
    }

    private suspend fun editFile(call: ToolCall): ToolResult {
        val path = call.stringArg("path") ?: return missing(call, "path")
        val oldText = call.stringArg("old_text") ?: return missing(call, "old_text")
        val newText = call.stringArg("new_text") ?: ""
        val all = (call.arguments["replace_all"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
        val done = files.edit(path, oldText, newText, all)
        return ToolResult(
            call.id, call.name, done,
            if (done) "ویرایش شد: $path" else "متن موردنظر در $path پیدا نشد",
        )
    }

    private suspend fun deleteFile(call: ToolCall): ToolResult {
        val path = call.stringArg("path") ?: return missing(call, "path")
        val done = files.delete(path)
        return ToolResult(call.id, call.name, done, if (done) "حذف شد: $path" else "حذف ناموفق: $path")
    }

    private suspend fun listDir(call: ToolCall): ToolResult {
        val dir = call.stringArg("dir") ?: "."
        val items = files.ls(dir)
        val body = if (items.isEmpty()) "خالی است" else items.joinToString("\n")
        return ok(call, "پوشه $dir:\n$body")
    }

    private suspend fun findFiles(call: ToolCall): ToolResult {
        val pattern = call.stringArg("pattern") ?: return missing(call, "pattern")
        val hits = files.find(pattern)
        return ok(call, if (hits.isEmpty()) "چیزی پیدا نشد" else hits.take(200).joinToString("\n"))
    }

    private suspend fun grep(call: ToolCall): ToolResult {
        val pattern = call.stringArg("pattern") ?: return missing(call, "pattern")
        val dir = call.stringArg("dir") ?: "."
        val hits = files.grep(pattern, dir)
        val body = hits.take(100).joinToString("\n") { "${it.path}:${it.line}: ${it.text.take(160)}" }
        return ok(call, if (hits.isEmpty()) "پیدا نشد" else body)
    }

    private suspend fun shell(call: ToolCall): ToolResult {
        val command = call.stringArg("command") ?: return missing(call, "command")
        val r = shell.run(command)
        if (r.blocked) return ToolResult(call.id, call.name, false, "این دستور مجاز نیست: $command")
        val body = buildString {
            if (r.stdout.isNotBlank()) append(r.stdout.take(20_000))
            if (r.stderr.isNotBlank()) append("\n[stderr] ").append(r.stderr.take(4_000))
        }.trim()
        return ToolResult(call.id, call.name, r.exitCode == 0, body.ifBlank { "(بدون خروجی، exit=${r.exitCode})" })
    }

    private suspend fun webSearch(call: ToolCall): ToolResult {
        val query = call.stringArg("query") ?: return missing(call, "query")
        return ok(call, web.search(query))
    }

    private suspend fun webFetch(call: ToolCall): ToolResult {
        val url = call.stringArg("url") ?: return missing(call, "url")
        return ok(call, web.fetchText(url).take(20_000))
    }

    private suspend fun browserOpen(call: ToolCall): ToolResult {
        val url = call.stringArg("url") ?: return missing(call, "url")
        val shots = call.intArg("shots") ?: 2
        val snap = browser.open(url, shots.coerceIn(1, 3))
        val text = bracket(snap.url, snap.title, snap.note).plus("\n").plus(snap.text.take(4_000))
        return ToolResult(call.id, call.name, snap.ok, text, snap.images)
    }

    private suspend fun browserAct(call: ToolCall): ToolResult {
        val action = call.stringArg("action") ?: "snapshot"
        val snap = browser.act(
            BrowserAction(
                action = action,
                index = call.intArg("index"),
                text = call.stringArg("text"),
                shots = 1,
                waitMs = if (action == "goto") 2_800L else 1_000L,
            ),
        )
        val text = bracket(snap.url, snap.title, snap.note).plus("\n").plus(snap.text.take(3_000))
        return ToolResult(call.id, call.name, snap.ok, text, snap.images)
    }

    private suspend fun screenshot(call: ToolCall): ToolResult {
        val shots = call.intArg("shots") ?: 1
        val snap = browser.act(BrowserAction(action = "snapshot", shots = shots.coerceIn(1, 3), waitMs = 1_200))
        return ToolResult(call.id, call.name, snap.ok, "[screenshot] ${snap.url}", snap.images)
    }

    private suspend fun todoWrite(call: ToolCall): ToolResult {
        val items = stringList(call.arguments["items"])
        todoSink.update(items)
        return ok(call, "تودو ثبت شد (${items.size} مورد)")
    }

    private suspend fun memoryWrite(call: ToolCall): ToolResult {
        val items = stringList(call.arguments["items"]).ifEmpty {
            call.stringArg("text")?.let { listOf(it) } ?: emptyList()
        }
        memory.add(items)
        return ok(call, "حافظه به‌روز شد (${items.size} مورد)")
    }

    private suspend fun finish(call: ToolCall): ToolResult {
        val summary = call.stringArg("summary") ?: ""
        return ok(call, summary)
    }

    private fun stringList(element: kotlinx.serialization.json.JsonElement?): List<String> = when (element) {
        is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull ?: it.toString().trim('"') }
        is JsonPrimitive -> listOf(element.content)
        null -> emptyList()
        else -> listOf(element.toString())
    }

    private fun ok(call: ToolCall, output: String) = ToolResult(call.id, call.name, true, output)

    private fun missing(call: ToolCall, param: String) =
        ToolResult(call.id, call.name, false, "پارامتر «$param» ارسال نشده")

    private fun bracket(url: String, title: String, note: String) =
        "[$url] ${title.ifBlank { "?" }} ${note.ifBlank { "" }}".trim()

    private fun String.withLineNumbers(): String =
        lineSequence().mapIndexed { i, l -> "${(i + 1).toString().padStart(4)}  $l" }.joinToString("\n")
}
