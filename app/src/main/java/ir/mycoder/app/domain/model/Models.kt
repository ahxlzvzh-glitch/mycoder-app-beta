package ir.mycoder.app.domain.model

/** Pure-domain models. No Android, no Compose, no WebView, no HTML. */

enum class Role { USER, ASSISTANT, SYSTEM, TOOL }

/** MyCoder Code agent phases. Plan never mutates the workspace. */
enum class AgentMode { PLAN, BUILD, DEBUG }

/** Reply language profile (same set the old HTML build offered). */
enum class ReplyLanguage(val code: String, val speechTag: String, val rule: String) {
    FA("fa", "fa-IR", "همیشه فارسی جواب بده."),
    EN("en", "en-US", "Always reply in clear English."),
    EN_NATIVE("en-native", "en-US", "Always reply in natural, idiomatic English like a native speaker."),
    AR_FUSHA("ar-fusha", "ar-SA", "دائماً أجب بالعربية الفصحى."),
    AR_IQ("ar-iq", "ar-IQ", "جاوب دائماً باللهجة العراقية."),
    AR_EG("ar-eg", "ar-EG", "جاوب دائماً باللهجة المصرية."),
    AR_JO("ar-jo", "ar-JO", "جاوب دائماً باللهجة الأردنية."),
    AR_SA("ar-sa", "ar-SA", "جاوب دائماً باللهجة السعودية.");

    companion object {
        fun of(key: String?): ReplyLanguage = entries.firstOrNull { it.code == key } ?: FA
    }
}

data class Project(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ChatMessage(
    val id: Long = 0L,
    val projectId: String,
    val role: Role,
    val content: String,
    val images: List<String> = emptyList(),
    val toolName: String? = null,
    val mode: AgentMode = AgentMode.BUILD,
    val createdAt: Long = 0L,
)

data class WorkspaceFile(
    val path: String,
    val content: String,
    val updatedAt: Long = 0L,
)

data class MemoryItem(
    val id: Long = 0L,
    val projectId: String,
    val text: String,
    val createdAt: Long = 0L,
)

data class Scaffold(
    val key: String,
    val title: String,
    val files: Map<String, String>,
)

data class ModelInfo(
    val id: String,
    val label: String,
    val vision: Boolean = false,
    val free: Boolean = true,
)

/** A single model turn as sent to the gateway. */
data class ChatTurn(
    val role: String,
    val content: String,
    val imageDataUris: List<String> = emptyList(),
)

/** JSON tool call contract: {"name": "...", "arguments": {...}} */
data class ToolCall(
    val id: String,
    val name: String,
    val arguments: kotlinx.serialization.json.JsonObject,
) {
    fun stringArg(key: String): String? =
        (arguments[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content

    fun intArg(key: String): Int? =
        (arguments[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
}

data class ToolResult(
    val callId: String,
    val name: String,
    val ok: Boolean,
    val output: String,
    val images: List<String> = emptyList(),
)

/** Events flowing out of the domain engine into any UI. */
sealed interface AgentEvent {
    data class Delta(val text: String) : AgentEvent
    data class Phase(val phase: String, val detail: String = "") : AgentEvent
    data class ToolStarted(val call: ToolCall) : AgentEvent
    data class ToolFinished(val result: ToolResult) : AgentEvent
    data class Todos(val items: List<String>) : AgentEvent
    data class Message(val message: ChatMessage) : AgentEvent
    data class Notice(val text: String) : AgentEvent
    data class Failure(val message: String, val hint: String? = null) : AgentEvent
    data class Finished(val text: String) : AgentEvent
}

/** Request that drives one agent run. */
data class AgentRunRequest(
    val projectId: String,
    val prompt: String,
    val model: String,
    val mode: AgentMode,
    val language: ReplyLanguage,
    val history: List<ChatMessage>,
    val memory: List<String>,
    val attachedImages: List<String> = emptyList(),
    val planOnly: Boolean = false,
    val useTools: Boolean = true,
    val maxSteps: Int = 12,
)
