package ir.mycoder.app.domain.agent

import ir.mycoder.app.domain.model.AgentMode

/** Slash commands, parsed in the domain because they change agent behaviour. */
sealed interface SlashCommand {
    data object Help : SlashCommand
    data object NewChat : SlashCommand
    data object Export : SlashCommand
    data object CodeTab : SlashCommand
    data class Mode(val mode: AgentMode) : SlashCommand
    data class Model(val id: String) : SlashCommand
    data class Shell(val command: String) : SlashCommand
    data class Unknown(val raw: String) : SlashCommand
}

object SlashCommands {

    private val help = """
        |/help            راهنمای کوتاه
        |/new             گفتگوی تازه
        |/mode plan|build|debug
        |/model <id>      تغییر مدل
        |/export          خروجی JSON از چت
        |/code            رفتن به MyCoder Code
        |/shell <cmd>     اجرای دستور مجاز
    """.trimMargin()

    fun parse(input: String): SlashCommand? {
        val raw = input.trim()
        if (!raw.startsWith("/")) return null
        val parts = raw.split(' ', limit = 2)
        val cmd = parts[0].lowercase()
        val arg = parts.getOrElse(1) { "" }.trim()
        return when (cmd) {
            "/help", "/?" -> SlashCommand.Help
            "/new" -> SlashCommand.NewChat
            "/export" -> SlashCommand.Export
            "/code" -> SlashCommand.CodeTab
            "/mode" -> when (arg.lowercase()) {
                "plan" -> SlashCommand.Mode(AgentMode.PLAN)
                "debug" -> SlashCommand.Mode(AgentMode.DEBUG)
                "build" -> SlashCommand.Mode(AgentMode.BUILD)
                else -> SlashCommand.Unknown(raw)
            }
            "/model" -> if (arg.isBlank()) SlashCommand.Unknown(raw) else SlashCommand.Model(arg)
            "/shell" -> if (arg.isBlank()) SlashCommand.Unknown(raw) else SlashCommand.Shell(arg)
            else -> SlashCommand.Unknown(raw)
        }
    }

    fun helpText(): String = help
}
