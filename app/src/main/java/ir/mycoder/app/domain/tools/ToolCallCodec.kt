package ir.mycoder.app.domain.tools

import ir.mycoder.app.domain.model.ToolCall
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * JSON tool-call codec.
 *
 * Accepted model side shapes (all JSON, no magic text tags):
 *   1. a fenced ```json block holding a single {"name": "...", "arguments": {...}} or a
 *      {"tool_calls": [ ... ]} envelope;
 *   2. the same object wrapped in <tool_call> ... </tool_call>.
 *
 * Anything else the model writes is shown to the user as normal text.
 */
object ToolCallCodec {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; allowSpecialFloatingPointValues = true }

    private val fenceOpen = Regex("```(?:json|tool|tooluse|tool_call)?", RegexOption.IGNORE_CASE)
    private val toolTag = Regex("<tool_call>([\\s\\S]*?)</tool_call>", RegexOption.IGNORE_CASE)

    /** Result of scanning a full model answer. */
    data class Parsed(val cleanText: String, val calls: List<ToolCall>)

    fun parse(raw: String): Parsed {
        var text = raw
        val calls = mutableListOf<ToolCall>()

        // <tool_call>...</tool_call> first
        text = toolTag.replace(text) { m ->
            parseEnvelope(m.groupValues[1])?.let { calls += it }
            ""
        }

        // fenced json blocks
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val m = fenceOpen.find(text, i)
            if (m == null) {
                out.append(text.substring(i))
                break
            }
            out.append(text.substring(i, m.range.first))
            val bodyStart = m.range.last + 1
            val close = text.indexOf("```", bodyStart)
            if (close < 0) {
                // unterminated fence: keep the payload as text
                out.append(text.substring(m.range.first))
                break
            }
            val body = text.substring(bodyStart, close)
            val parsed = parseEnvelope(body)
            if (parsed == null) {
                out.append(text.substring(m.range.first, close + 3))
            } else {
                calls += parsed
            }
            i = close + 3
        }

        val clean = out.toString().replace(Regex("\n{3,}"), "\n\n").trim()
        return Parsed(clean, calls)
    }

    /** Parses one JSON payload into one or more tool calls, or null when it is plain text. */
    private fun parseEnvelope(payload: String): List<ToolCall>? {
        val trimmed = payload.trim().removeSurrounding("\uFEFF").trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null
        val element = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return null
        return when (element) {
            is JsonArray -> element.jsonArray.mapNotNull { single(it as? JsonObject ?: return@mapNotNull null) }
            is JsonObject -> {
                if (element.containsKey("tool_calls")) {
                    val arr = element["tool_calls"] as? JsonArray ?: return null
                    arr.mapNotNull { single(it as? JsonObject ?: return@mapNotNull null) }
                } else {
                    single(element)?.let { listOf(it) }
                }
            }
            else -> null
        }
    }

    private fun single(obj: JsonObject): ToolCall? {
        val name = (obj["name"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["tool"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["function"] as? JsonObject)?.let { (it["name"] as? JsonPrimitive)?.contentOrNull }
            ?: return null
        val args: JsonObject = (obj["arguments"] as? JsonObject)
            ?: (obj["arguments"] as? JsonPrimitive)?.contentOrNull?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            ?: (obj["function"] as? JsonObject)?.get("arguments")?.let {
                when (it) {
                    is JsonObject -> it
                    is JsonPrimitive -> runCatching { json.parseToJsonElement(it.content).jsonObject }.getOrNull()
                    else -> null
                }
            }
            ?: buildJsonObject { }
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull ?: "call_${name}_${System.nanoTime()}"
        return ToolCall(id = id, name = name, arguments = args)
    }

    /** Human-readable one-line rendering used in the tool feed. */
    fun describe(call: ToolCall): String {
        val a = call.arguments
        fun v(k: String) = (a[k] as? JsonPrimitive)?.contentOrNull
        val detail = when (call.name) {
            "read_file", "delete_file" -> v("path")
            "write_file" -> "${v("path")} (${v("content")?.length ?: 0} chars)"
            "edit_file" -> v("path")
            "list_dir" -> v("dir") ?: "."
            "find_files" -> v("pattern")
            "grep" -> "${v("pattern")} in ${v("dir") ?: "."}"
            "shell" -> v("command")
            "web_search" -> v("query")
            "web_fetch", "browser_open" -> v("url")
            "browser_act", "screenshot" -> v("action") ?: "snapshot"
            "todo_write" -> (a["items"]?.toString() ?: "")
            "finish" -> v("summary")
            else -> a.toString()
        }
        return detail?.take(120) ?: ""
    }

    /** JSON array of specs, sent to the gateway so it can do native tool calling. */
    fun specsToJson(specs: List<ToolSpec>): String =
        specs.joinToString(prefix = "[", postfix = "]") { it.jsonSchema().toString() }

    /** System-side instruction describing the JSON contract. */
    fun contractPrompt(specs: List<ToolSpec>): String = buildString {
        appendLine("## ابزارها (Tool calling)")
        appendLine("برای هر کار روی فایل/شل/مرورگر، به‌جای توضیح، یک calling JSON بده.")
        appendLine("فقط همین شکل مجاز است، در یک بلوک کد با برچسب json و بدون متن اضافه:")
        appendLine("```json")
        appendLine("""{"name":"write_file","arguments":{"path":"src/main.py","content":"..."}}""")
        appendLine("```")
        appendLine("برای چند کار پشت‌سرهم از این شکل استفاده کن: {\"tool_calls\":[ ... ]}.")
        appendLine("قواعد سخت:")
        appendLine("- بلوک ابزار را با توضیح ترکیب نکن؛ متن آزاد را جدا و کوتاه بنویس.")
        appendLine("- پس از هر ابزار، منتظر نتیجه بمان و بعد مرحله بعد را بده.")
        appendLine("- وقتی کار تمام شد، ابزار finish را صدا بزن.")
        appendLine()
        appendLine("ابزارهای در دسترس:")
        specs.forEach { s ->
            appendLine("- ${s.name}(${s.params.joinToString(", ") { it.name }}): ${s.description}")
        }
    }
}
