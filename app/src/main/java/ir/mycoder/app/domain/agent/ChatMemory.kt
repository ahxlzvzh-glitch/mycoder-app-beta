package ir.mycoder.app.domain.agent

/**
 * Cross-chat memory (the native replacement for `mc_chat_memory` in localStorage).
 * Only durable facts are kept: names, preferences, projects, decisions.
 */
object ChatMemory {

    private val keepIf = Regex(
        "(اسمم|نام من|من |پروژه|می‌خوام|میخوام|همیشه|هرگز|ترجیح|قرار شد|تصمیم|یادت باشه|از این به بعد|my name|remember|always|never|prefer)",
        RegexOption.IGNORE_CASE,
    )

    fun fromUser(text: String): List<String> {
        val t = text.trim()
        if (t.length !in 12..400) return emptyList()
        if (t.startsWith("/")) return emptyList()
        return if (keepIf.containsMatchIn(t)) listOf(t.take(300)) else emptyList()
    }

    fun fromReply(text: String): List<String> = emptyList()
}
