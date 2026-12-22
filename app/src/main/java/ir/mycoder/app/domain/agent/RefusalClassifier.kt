package ir.mycoder.app.domain.agent

/** Same job the old HTML `classifyRefusal`/`debugPush` did, but typed and testable. */
enum class FailureKind { HARD_BLOCK, MODEL_REFUSAL, NETWORK, BROWSER, WORKSPACE, UNKNOWN }

data class FailureInfo(val kind: FailureKind, val hint: String)

object RefusalClassifier {

    private val blockWords = listOf("cannot comply", "won't help with that", "against my", "blocked by policy", "unsafe")
    private val refuseWords = listOf("i can't assist", "i cannot assist", "as an ai", "sorry, i can't", "متأسفم، نمی‌توانم")
    private val netWords = listOf("timeout", "timed out", "connection", "unreachable", "http 5", "offline", "unknownhost", "socket")

    fun classify(text: String, source: String = ""): FailureInfo {
        val t = text.lowercase()
        return when {
            blockWords.any { t.contains(it) } || t.contains("hard block") ->
                FailureInfo(FailureKind.HARD_BLOCK, "درخواست را کمی بازنویسی کن و همان هدف را با گام‌های کوچک‌تر بخواه.")
            refuseWords.any { t.contains(it) } ->
                FailureInfo(FailureKind.MODEL_REFUSAL, "مدل در این نوبت رد کرد؛ مدل دیگری را امتحان کن یا صورت مسئله را روشن‌تر بگو.")
            netWords.any { t.contains(it) } || source.contains("network") ->
                FailureInfo(FailureKind.NETWORK, "اتصال یا گیت‌وی جواب نداد. اینترنت و آدرس گیت‌وی را در تنظیمات چک کن.")
            source == "browser" ->
                FailureInfo(FailureKind.BROWSER, "مرورگر ابزار صفحه را نگرفت. یک‌بار دیگر تلاش کن یا نشانی را عوض کن.")
            source == "workspace" ->
                FailureInfo(FailureKind.WORKSPACE, "پوشهٔ ورک‌اسپیس دسترسی ندارد. از تنظیمات، انتخاب پوشه را دوباره انجام بده.")
            else -> FailureInfo(FailureKind.UNKNOWN, "لاگ صفحهٔ «کارگاه» را ببین؛ جزئیات خطا همان‌جاست.")
        }
    }
}
