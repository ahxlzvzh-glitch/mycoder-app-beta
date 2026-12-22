package ir.mycoder.app.domain.agent

import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.AgentRunRequest
import ir.mycoder.app.domain.model.ReplyLanguage
import ir.mycoder.app.domain.tools.ToolCallCodec
import ir.mycoder.app.domain.tools.ToolSpec

/**
 * سازندهٔ پرامپت سیستمی اپ.
 *
 * متن شخصیت/دستور خودِ اپ (هویت، [MYCODER OS]، حالت‌ها، فهرست کارها، قواعد پاسخ) **عیناً و
 * verbatim** از نسخهٔ اصلی می‌آید و در [SystemPromptOriginal] نگه داشته می‌شود؛ بازنویسی،
 * خلاصه‌سازی، تلطیف یا سانسور نشده است.
 *
 * تنها تغییر مجاز و لازم، قرارداد ابزارهاست: تگ‌های متنی
 * `<<<MYCODER_*>>>` / `<<<BROWSER_*>>>` به JSON tool calling تبدیل شده‌اند ([ToolCallCodec]).
 */
object PromptBuilder {

    fun chatSystem(language: ReplyLanguage, memory: List<String>, tools: List<ToolSpec>): String =
        buildString {
            appendLine(SystemPromptOriginal.identity(language.rule))
            appendLine()
            appendLine(SystemPromptOriginal.WEB_SEARCH_RULE)
            appendLine()
            appendLine(SystemPromptOriginal.MYCODER_OS)
            if (memory.isNotEmpty()) {
                appendLine()
                appendLine("حافظه:")
                memory.takeLast(30).forEach { appendLine("- $it") }
            }
            appendLine()
            appendLine(SystemPromptOriginal.TASKLIST_RULE)
            appendLine()
            appendLine(SystemPromptOriginal.AGENT_MODE)
            appendLine()
            if (tools.isNotEmpty()) {
                appendLine(ToolCallCodec.contractPrompt(tools))
                appendLine()
            }
            appendLine(SystemPromptOriginal.RESPONSE_FORMAT)
        }

    /**
     * حالت کد. متن حالت از `clounSystemPrompt()` نسخهٔ اصلی می‌آید (عیناً) و فقط
     * `{{MODE}}`/`{{SANDBOX}}` با مقادیر همین اجرا پر می‌شود.
     */
    fun codeSystem(req: AgentRunRequest, workspaceName: String, tree: String, agentsFile: String?, tools: List<ToolSpec>): String =
        buildString {
            appendLine(SystemPromptOriginal.identity(req.language.rule))
            appendLine()
            appendLine(SystemPromptOriginal.MYCODER_OS)
            appendLine()
            appendLine(SystemPromptOriginal.codeModeFor(req.mode.name, workspaceName))
            when (req.mode) {
                AgentMode.PLAN -> appendLine(":: ${SystemPromptOriginal.PLAN_MODE}")
                AgentMode.BUILD -> appendLine(":: ${SystemPromptOriginal.CODE_MODE}")
                AgentMode.DEBUG -> appendLine(":: ${SystemPromptOriginal.CODE_MODE}")
            }
            if (!agentsFile.isNullOrBlank()) {
                appendLine()
                appendLine("## AGENTS.md (قواعد پروژه)")
                appendLine(agentsFile.take(4_000))
            }
            if (tree.isNotBlank()) {
                appendLine()
                appendLine("## نقشهٔ فایل‌ها")
                appendLine(tree.take(6_000))
            }
            if (req.memory.isNotEmpty()) {
                appendLine()
                appendLine("حافظه:")
                req.memory.takeLast(30).forEach { appendLine("- $it") }
            }
            appendLine()
            appendLine(SystemPromptOriginal.TASKLIST_RULE)
            appendLine()
            appendLine(ToolCallCodec.contractPrompt(tools))
            appendLine()
            appendLine(SystemPromptOriginal.RESPONSE_FORMAT)
        }

    /** وقتی فقط جواب ساده لازم است. */
    fun plainSystem(language: ReplyLanguage): String =
        SystemPromptOriginal.identity(language.rule)
}
