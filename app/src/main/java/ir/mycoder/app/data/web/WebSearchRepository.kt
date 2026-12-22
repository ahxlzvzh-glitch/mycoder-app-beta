package ir.mycoder.app.data.web

import ir.mycoder.app.domain.port.WebSearchPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Live public web access, no API key: Wikipedia opensearch (fa + en) and DuckDuckGo's
 * instant-answer JSON, plus a plain HTML fetch with a native text extractor.
 * (Same free sources the old build used, but the HTML→text step is no longer a browser.)
 */
class WebSearchRepository : WebSearchPort {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(query: String): String = withContext(Dispatchers.IO) {
        val q = query.trim().take(200)
        if (q.isEmpty()) return@withContext ""
        val parts = mutableListOf<String>()
        parts += wiki(q, "en")
        parts += ddg(q)
        parts += wiki(q, "fa")
        if (parts.isEmpty()) "نتیجه زنده‌ای پیدا نشد؛ با دانش خودت جواب بده و بگو منبع زنده نبود."
        else parts.joinToString("\n").take(6_000)
    }

    override suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext "فقط https مجاز است"
        try {
            val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
            http.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) "HTTP ${res.code}" else htmlToText(body)
            }
        } catch (t: Throwable) {
            "خطای دریافت صفحه: ${t.message}"
        }
    }

    private fun wiki(query: String, lang: String): List<String> = try {
        val url = "https://$lang.wikipedia.org/w/api.php?action=opensearch&limit=5&namespace=0&origin=*&search=" +
            java.net.URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val arr = json.parseToJsonElement(res.body?.string().orEmpty()) as? JsonArray ?: return emptyList()
            val titles = (arr.getOrNull(1) as? JsonArray) ?: return emptyList()
            val descs = (arr.getOrNull(2) as? JsonArray)
            val links = (arr.getOrNull(3) as? JsonArray)
            titles.mapIndexedNotNull { i, t ->
                val title = (t as? JsonPrimitive)?.contentOrNull ?: return@mapIndexedNotNull null
                val desc = (descs?.getOrNull(i) as? JsonPrimitive)?.contentOrNull ?: ""
                val link = (links?.getOrNull(i) as? JsonPrimitive)?.contentOrNull ?: ""
                "• $title: $desc ($link)"
            }
        }
    } catch (t: Throwable) {
        emptyList()
    }

    private fun ddg(query: String): List<String> = try {
        val url = "https://api.duckduckgo.com/?format=json&no_html=1&skip_disambig=1&q=" +
            java.net.URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val obj = json.parseToJsonElement(res.body?.string().orEmpty()) as? JsonObject ?: return emptyList()
            val out = mutableListOf<String>()
            (obj["AbstractText"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                out += "خلاصه: $it"
            }
            (obj["RelatedTopics"] as? JsonArray)?.take(6)?.forEach { topic ->
                val t = topic as? JsonObject ?: return@forEach
                (t["Text"] as? JsonPrimitive)?.contentOrNull?.let { out += "• $it" }
            }
            out
        }
    } catch (t: Throwable) {
        emptyList()
    }

    /** Minimal native HTML→text: drops script/style, keeps readable block text. */
    private fun htmlToText(html: String): String {
        var s = html
        s = s.replace(Regex("<(script|style|noscript|svg|template)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        s = s.replace(Regex("</(p|div|li|h1|h2|h3|h4|tr|section|article)>", RegexOption.IGNORE_CASE), "\n")
        s = s.replace(Regex("<[^>]+>"), " ")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        s = s.replace(Regex("&#\\d+;")) { m -> runCatching { m.value.removeSurrounding("&#", ";").toInt().toChar().toString() }.getOrDefault("") }
        s = s.replace(Regex("[ \\t]{2,}"), " ")
        s = s.replace(Regex("\n{3,}"), "\n\n")
        return s.trim().take(12_000)
    }

    private companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14) MyCoder/1.0 (native)"
    }
}
