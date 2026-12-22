package ir.mycoder.app.domain.port

import ir.mycoder.app.domain.model.ChatTurn
import ir.mycoder.app.domain.model.ToolCall
import ir.mycoder.app.domain.model.ToolResult
import ir.mycoder.app.domain.tools.ToolSpec
import kotlinx.coroutines.flow.Flow

/**
 * Every side effect the domain needs enters through one of these ports, so `domain`
 * stays free of Android, UI and storage details and can be unit-tested.
 */

/** Streaming answer source. The concrete implementation is the HTTPS gateway client. */
interface ModelGatewayPort {
    suspend fun health(): Boolean
    fun stream(spec: ChatSpec): Flow<ModelEvent>
    suspend fun image(prompt: String, referenceDataUris: List<String>): String?
}

data class ChatSpec(
    val model: String,
    val system: String,
    val turns: List<ChatTurn>,
    val tools: List<ToolSpec> = emptyList(),
)

sealed interface ModelEvent {
    /** Incremental visible text. */
    data class Delta(val text: String) : ModelEvent
    /** Native (OpenAI-style) tool calls emitted by the gateway. */
    data class ToolCalls(val calls: List<ToolCall>) : ModelEvent
    /** Gateway level failure (HTTP, offline, bad token...). */
    data class Failed(val message: String) : ModelEvent
    data object Done : ModelEvent
}

/** Workspace file access. Backed by SAF, never by broad storage permissions. */
interface FileSystemPort {
    suspend fun workspaceRootName(): String
    suspend fun ls(dir: String): List<String>
    suspend fun read(path: String): String?
    suspend fun write(path: String, content: String): Boolean
    suspend fun edit(path: String, oldText: String, newText: String, replaceAll: Boolean = false): Boolean
    suspend fun delete(path: String): Boolean
    suspend fun find(pattern: String, dir: String = "."): List<String>
    suspend fun grep(pattern: String, dir: String = "."): List<GrepHit>
    suspend fun tree(maxEntries: Int = 200): String
}

data class GrepHit(val path: String, val line: Int, val text: String)

/** Restricted shell. Implementations must apply an allow-list, see CommandShell. */
interface ShellPort {
    suspend fun run(command: String, timeoutMs: Long = 20_000): ShellResult
}

data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String, val blocked: Boolean = false)

interface WebSearchPort {
    suspend fun search(query: String): String
    suspend fun fetchText(url: String): String
}

interface BrowserPort {
    suspend fun open(url: String, shots: Int = 2, waitMs: Long = 5_500): BrowserSnapshot
    suspend fun act(action: BrowserAction): BrowserSnapshot
    suspend fun isAvailable(): Boolean
}

data class BrowserAction(
    val action: String,
    val index: Int? = null,
    val text: String? = null,
    val shots: Int = 1,
    val waitMs: Long = 900,
)

data class BrowserSnapshot(
    val url: String,
    val title: String,
    val text: String = "",
    val images: List<String> = emptyList(),
    val ok: Boolean = true,
    val note: String = "",
)

/** Long-lived facts the model should remember across chats. */
interface MemoryStorePort {
    suspend fun read(): List<String>
    suspend fun add(items: List<String>)
    suspend fun clear()
}

interface ClockPort {
    fun now(): Long
}
