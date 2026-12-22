package ir.mycoder.app.domain.tools

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class ToolParam(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = true,
)

/**
 * A tool the agent may call. The contract is JSON, replacing the old hand-written
 * `<<<MYCODER_WRITE path="...">>>` text DSL and the BROWSER_* magic tags.
 */
data class ToolSpec(
    val name: String,
    val description: String,
    val params: List<ToolParam>,
    val mutating: Boolean = false,
) {
    fun jsonSchema(): JsonObject = buildJsonObject {
        put("name", name)
        put("description", description)
        put("parameters", buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                params.forEach { p ->
                    put(p.name, buildJsonObject {
                        put("type", p.type)
                        put("description", p.description)
                    })
                }
            })
            put("required", buildJsonArray { params.filter { it.required }.forEach { add(JsonPrimitive(it.name)) } })
        })
    }
}

object ToolSpecs {

    val readFile = ToolSpec(
        name = "read_file",
        description = "Read a UTF-8 text file from the workspace. Returns the content with line numbers.",
        params = listOf(ToolParam("path", "string", "Path relative to the workspace root.")),
    )

    val writeFile = ToolSpec(
        name = "write_file",
        description = "Create or overwrite a file in the workspace with the given full content.",
        params = listOf(
            ToolParam("path", "string", "Path relative to the workspace root."),
            ToolParam("content", "string", "Full new file content."),
        ),
        mutating = true,
    )

    val editFile = ToolSpec(
        name = "edit_file",
        description = "Replace an exact snippet inside an existing file.",
        params = listOf(
            ToolParam("path", "string", "Path relative to the workspace root."),
            ToolParam("old_text", "string", "Exact text to find."),
            ToolParam("new_text", "string", "Replacement text."),
            ToolParam("replace_all", "boolean", "Replace every occurrence.", required = false),
        ),
        mutating = true,
    )

    val deleteFile = ToolSpec(
        name = "delete_file",
        description = "Delete a file from the workspace.",
        params = listOf(ToolParam("path", "string", "Path to delete.")),
        mutating = true,
    )

    val listDir = ToolSpec(
        name = "list_dir",
        description = "List files and folders of a workspace directory.",
        params = listOf(ToolParam("dir", "string", "Directory, default '.'", required = false)),
    )

    val findFiles = ToolSpec(
        name = "find_files",
        description = "Find files whose path matches a substring or simple glob.",
        params = listOf(ToolParam("pattern", "string", "Substring or glob like *.kt")),
    )

    val grep = ToolSpec(
        name = "grep",
        description = "Search text inside workspace files.",
        params = listOf(
            ToolParam("pattern", "string", "Substring to search (case-insensitive)."),
            ToolParam("dir", "string", "Directory to search, default '.'", required = false),
        ),
    )

    val shell = ToolSpec(
        name = "shell",
        description = "Run one allow-listed read-only shell command inside the workspace " +
            "(ls, cat, echo, pwd, find, grep, wc, head, tail, sed -n, unzip -l, git status/log/diff). " +
            "No pipes, redirection, chaining or arbitrary binaries.",
        params = listOf(ToolParam("command", "string", "The single command line.")),
        mutating = true,
    )

    val webSearch = ToolSpec(
        name = "web_search",
        description = "Live public web search (Wikipedia + DuckDuckGo). No API key required.",
        params = listOf(ToolParam("query", "string", "Search query.")),
    )

    val webFetch = ToolSpec(
        name = "web_fetch",
        description = "Fetch a public page and return its readable text.",
        params = listOf(ToolParam("url", "string", "Absolute https URL.")),
    )

    val browserOpen = ToolSpec(
        name = "browser_open",
        description = "Open a URL in the tool browser and return screenshots.",
        params = listOf(
            ToolParam("url", "string", "https URL to open."),
            ToolParam("shots", "number", "How many screenshots, 1-3.", required = false),
        ),
        mutating = true,
    )

    val browserAct = ToolSpec(
        name = "browser_act",
        description = "Act on the page already open in the tool browser.",
        params = listOf(
            ToolParam("action", "string", "goto|click|findclick|type|press_enter|scroll|play|pause|seek|back|snapshot|takeover"),
            ToolParam("index", "number", "Element index for click.", required = false),
            ToolParam("text", "string", "Text for type/findclick/goto/scroll(dir)/seek(mm:ss).", required = false),
        ),
        mutating = true,
    )

    val screenshot = ToolSpec(
        name = "screenshot",
        description = "Take a screenshot of the currently open page (native screen capture).",
        params = listOf(ToolParam("shots", "number", "1-3", required = false)),
    )

    val todoWrite = ToolSpec(
        name = "todo_write",
        description = "Record the working plan/todos for the current task.",
        params = listOf(ToolParam("items", "array", "List of todo strings.")),
        mutating = true,
    )

    val memoryWrite = ToolSpec(
        name = "memory_write",
        description = "Store a long-lived fact about the user or the project.",
        params = listOf(ToolParam("items", "array", "Facts to remember.")),
        mutating = true,
    )

    val finish = ToolSpec(
        name = "finish",
        description = "Finish the task and return the final answer for the user.",
        params = listOf(ToolParam("summary", "string", "Final answer / summary.")),
    )

    /** Full set for BUILD/DEBUG. */
    val buildSet: List<ToolSpec> = listOf(
        readFile, listDir, findFiles, grep,
        writeFile, editFile, deleteFile,
        shell, webSearch, webFetch, browserOpen, browserAct, screenshot,
        todoWrite, memoryWrite, finish,
    )

    /** Read-only subset for PLAN: the agent may not touch the workspace. */
    val planSet: List<ToolSpec> = listOf(
        readFile, listDir, findFiles, grep, webSearch, webFetch, browserOpen, screenshot, todoWrite, finish,
    )

    fun forMode(mode: ir.mycoder.app.domain.model.AgentMode): List<ToolSpec> =
        if (mode == ir.mycoder.app.domain.model.AgentMode.PLAN) planSet else buildSet
}
