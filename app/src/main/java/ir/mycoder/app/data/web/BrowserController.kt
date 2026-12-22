package ir.mycoder.app.data.web

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import android.webkit.WebView
import ir.mycoder.app.domain.port.BrowserAction
import ir.mycoder.app.domain.port.BrowserPort
import ir.mycoder.app.domain.port.BrowserSnapshot
import ir.mycoder.app.ui.browser.BrowserToolActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * BrowserPort implementation on top of [BrowserToolActivity].
 * Serialised with a Mutex because a WebView may only be touched from the main thread,
 * one action at a time.
 */
class BrowserController(
    private val appContext: Context,
    private val enabled: () -> Boolean,
) : BrowserPort {

    private val gate = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private var lastUrl: String = ""

    override suspend fun isAvailable(): Boolean = enabled()

    override suspend fun open(url: String, shots: Int, waitMs: Long): BrowserSnapshot = withContext(Dispatchers.Main) {
        if (!enabled()) return@withContext unavailable("مرورگر ابزار در تنظیمات خاموش است")
        gate.withLock {
            val activity = requireActivity() ?: return@withContext unavailable("مرورگر ابزار باز نشد (دسترسی پنجره؟)")
            val fixed = if (url.startsWith("http")) url else "https://${url.trimStart('/')}"
            activity.setStatus("open $fixed")
            activity.view().loadUrl(fixed)
            sleepIfPossible(waitMs)
            lastUrl = activity.view().url ?: fixed
            val text = eval(activity, PAGE_TEXT_JS).take(6_000)
            val title = eval(activity, "document.title").take(200)
            BrowserSnapshot(
                url = lastUrl,
                title = title,
                text = text,
                images = capture(activity, shots.coerceIn(1, 3)),
                ok = true,
            )
        }
    }

    override suspend fun act(action: BrowserAction): BrowserSnapshot = withContext(Dispatchers.Main) {
        if (!enabled()) return@withContext unavailable("مرورگر ابزار در تنظیمات خاموش است")
        gate.withLock {
            val activity = requireActivity() ?: return@withContext unavailable("مرورگر ابزار باز نشد")
            val view = activity.view()
            val note = when (normalize(action.action)) {
                "goto" -> {
                    val target = action.text ?: return@withContext unavailable("مقصد خالی است")
                    val fixed = if (target.startsWith("http")) target else "https://${target.trimStart('/')}"
                    activity.setStatus("goto $fixed")
                    view.loadUrl(fixed)
                    sleepIfPossible(2_800)
                    "goto"
                }
                "back" -> {
                    if (view.canGoBack()) view.goBack() else "چیزی برای برگشت نیست"
                    sleepIfPossible(1_200)
                    "back"
                }
                "click" -> {
                    val index = action.index ?: -1
                    eval(activity, clickJs(index))
                    sleepIfPossible(action.waitMs)
                    "click #$index"
                }
                "findclick" -> {
                    val needle = action.text ?: ""
                    eval(activity, findClickJs(needle))
                    sleepIfPossible(1_400)
                    "findclick «$needle»"
                }
                "type" -> {
                    val text = action.text ?: ""
                    eval(activity, typeJs(text))
                    sleepIfPossible(600)
                    eval(activity, enterJs())
                    sleepIfPossible(1_400)
                    "type + enter"
                }
                "press_enter" -> {
                    eval(activity, enterJs())
                    sleepIfPossible(1_200)
                    "press_enter"
                }
                "scroll" -> {
                    val dir = (action.text ?: "down").lowercase()
                    eval(activity, scrollJs(dir))
                    sleepIfPossible(900)
                    "scroll $dir"
                }
                "play", "pause", "seek" -> {
                    eval(activity, videoJs(action.action.lowercase(), action.text))
                    sleepIfPossible(1_400)
                    "video ${action.action.lowercase()}"
                }
                "takeover" -> "کاربر خودش در پنجرهٔ ابزار ادامه دهد"
                else -> {
                    sleepIfPossible(action.waitMs)
                    "snapshot"
                }
            }
            lastUrl = view.url ?: lastUrl
            BrowserSnapshot(
                url = lastUrl,
                title = eval(activity, "document.title").take(200),
                text = eval(activity, PAGE_TEXT_JS).take(4_000),
                images = capture(activity, action.shots.coerceIn(0, 3)),
                ok = true,
                note = note,
            )
        }
    }

    // --- internals -----------------------------------------------------------

    private fun unavailable(note: String) = BrowserSnapshot(url = lastUrl, title = "", ok = false, note = note)

    private suspend fun sleepIfPossible(ms: Long) {
        try {
            delay(ms.coerceIn(0, 12_000))
        } catch (t: TimeoutCancellationException) {
            // ignore: the caller's timeout governs
        }
    }

    private suspend fun requireActivity(): BrowserToolActivity? {
        BrowserToolActivity.current?.let { return it }
        val deferred = withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine<BrowserToolActivity> { cont ->
                BrowserToolActivity.waiters += cont
                cont.invokeOnCancellation { BrowserToolActivity.clearWaiters() }
                val intent = Intent(appContext, BrowserToolActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { appContext.startActivity(intent) }
                    .onFailure { cont.resumeWithException(it) }
            }
        }
        return deferred
    }

    private suspend fun eval(activity: BrowserToolActivity, js: String): String =
        suspendCancellableCoroutine { cont ->
            activity.view().evaluateJavascript(js) { raw ->
                cont.resume(unescape(raw))
            }
        }

    private fun unescape(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull()
        return (element as? JsonPrimitive)?.contentOrNull ?: raw
    }

    private suspend fun capture(activity: BrowserToolActivity, shots: Int): List<String> {
        if (shots <= 0) return emptyList()
        val out = mutableListOf<String>()
        repeat(shots) { i ->
            val view = activity.view()
            val width = view.width.coerceAtLeast(1)
            val height = view.height.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
            val scaled = scaleDown(bitmap, MAX_W)
            val stream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, stream)
            out += "data:image/jpeg;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            bitmap.recycle()
            if (i < shots - 1) {
                eval(activity, scrollJs("down"))
                delay(1_200)
            }
        }
        return out
    }

    private fun scaleDown(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth) return source
        val ratio = maxWidth.toFloat() / source.width.toFloat()
        return Bitmap.createScaledBitmap(source, maxWidth, (source.height * ratio).toInt().coerceAtLeast(1), true)
    }

    private fun normalize(action: String): String = when (action.lowercase().trim()) {
        "tap", "touch" -> "click"
        "shot", "screenshot", "snap", "snapshot" -> "snapshot"
        "open", "navigate", "visit", "load" -> "goto"
        "enter", "press", "submit" -> "press_enter"
        "scroll_up", "up" -> "scroll"
        "accept", "cookie", "cookies" -> "findclick"
        "video", "play_video" -> "play"
        "stop" -> "pause"
        else -> action.lowercase().trim()
    }

    private companion object {
        const val MAX_W = 900

        const val PAGE_TEXT_JS = "(function(){var b=document.body;return b?b.innerText.slice(0,6000):''})()"

        fun clickJs(index: Int) = """
            (function(){
              var els=[].slice.call(document.querySelectorAll('a,button,input,textarea,select,[role=button],[onclick]'));
              var el=els[$index]; if(!el) return 'no-element';
              el.scrollIntoView({block:'center'}); el.click(); return 'clicked';
            })()
        """.trimIndent()

        fun findClickJs(text: String) = """
            (function(){
              var t=${jsString(text)}.toLowerCase();
              var els=[].slice.call(document.querySelectorAll('a,button,[role=button],input[type=submit],[onclick]'));
              for(var i=0;i<els.length;i++){
                var s=((els[i].innerText||els[i].value||els[i].getAttribute('aria-label')||'')+'').toLowerCase();
                if(s.indexOf(t)>=0){els[i].scrollIntoView({block:'center'});els[i].click();return 'clicked:'+i;}
              }
              return 'not-found';
            })()
        """.trimIndent()

        fun typeJs(text: String) = """
            (function(){
              var el=document.activeElement;
              if(!el){var i=document.querySelector('input[type=search],input[type=text],textarea,input');if(!i)return 'no-input';i.focus();el=i;}
              el.value=${jsString(text)};
              el.dispatchEvent(new Event('input',{bubbles:true}));
              el.dispatchEvent(new Event('change',{bubbles:true}));
              return 'typed';
            })()
        """.trimIndent()

        const val enterJs = """
            (function(){
              var el=document.activeElement||document.body;
              ['keydown','keypress','keyup'].forEach(function(t){
                el.dispatchEvent(new KeyboardEvent(t,{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));
              });
              var f=el.form||el.closest&&el.closest('form'); if(f&&f.requestSubmit){f.requestSubmit();}
              return 'enter';
            })()
        """

        fun scrollJs(dir: String): String {
            val delta = if (dir.contains("up")) -0.85 else 0.85
            return "(function(){window.scrollBy(0, Math.round(window.innerHeight*$delta));return 'scrolled'})()"
        }

        fun videoJs(action: String, text: String?): String {
            val body = when (action) {
                "play" -> "if(v.paused){v.play()}else{v.pause()}"
                "pause" -> "v.pause()"
                "seek" -> {
                    val seconds = parseSeconds(text)
                    "v.currentTime=$seconds"
                }
                else -> "void 0"
            }
            return "(function(){var v=document.querySelector('video');if(!v)return 'no-video';$body;return 'ok'})()"
        }

        fun parseSeconds(text: String?): Int {
            val t = text?.trim() ?: return 0
            return when {
                t.contains(":") -> {
                    val parts = t.split(":")
                    val m = parts.getOrNull(0)?.toIntOrNull() ?: 0
                    val s = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    m * 60 + s
                }
                t.endsWith("s") -> t.dropLast(1).toIntOrNull() ?: 0
                else -> t.toIntOrNull() ?: 0
            }
        }

        fun jsString(value: String): String = JsonPrimitive(value).toString()
    }
}
