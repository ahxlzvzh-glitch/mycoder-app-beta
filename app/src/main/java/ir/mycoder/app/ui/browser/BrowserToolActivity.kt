package ir.mycoder.app.ui.browser

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import kotlinx.coroutines.Continuation

/**
 * The renderer used by the `browser_*` / `screenshot` tools.
 *
 * This is deliberately NOT an app shell: there is no bundled HTML, no JavaScript bridge to
 * the app, no file:// access. It is a native Activity that hosts a plain WebView so the
 * agent can open a public page, look at it and take screenshots. Everything else in MyCoder
 * (chat, code panel, files, settings) is pure Compose. All DOM actions travel through
 * evaluateJavascript and come back as text/images.
 */
@SuppressLint("SetJavaScriptEnabled")
class BrowserToolActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0A0A0A"))
            setPadding(24, 18, 24, 18)
        }
        status = TextView(this).apply {
            setTextColor(Color.parseColor("#FF7A1A"))
            textSize = 12f
            text = "MyCoder browser tool · about:blank"
        }
        bar.addView(status, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = TextView(this).apply {
            setTextColor(Color.parseColor("#F2F2F2"))
            textSize = 12f
            text = "بستن"
            setPadding(24, 8, 8, 8)
            setOnClickListener { finish() }
        }
        bar.addView(close)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; MyCoder) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Mobile Safari/537.36"
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            setBackgroundColor(Color.BLACK)
            // Software layer so View.draw() (screenshot) always returns real pixels.
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }

        column.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(column)

        current = this
        val waiters = waiters.toList()
        waiters.clear()
        waiters.forEach { it.resumeWith(Result.success(this)) }
    }

    override fun onDestroy() {
        if (current === this) current = null
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }

    fun setStatus(text: String) {
        status.text = "MyCoder browser tool · $text"
    }

    fun view(): WebView = webView

    companion object {
        @Volatile
        var current: BrowserToolActivity? = null
            private set

        internal val waiters = mutableListOf<Continuation<BrowserToolActivity>>()

        internal fun clearWaiters() {
            val w = waiters.toList()
            waiters.clear()
            w.forEach { it.resumeWith(Result.failure(IllegalStateException("browser tool cancelled"))) }
        }
    }
}
