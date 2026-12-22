package ir.mycoder.app.ui.voice

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import java.util.Locale

/**
 * Native voice input (SpeechRecognizer via RecognizerIntent) and native TTS.
 * The old build ran voice recognition through the WebView webkit speech API — that is gone.
 */
@Composable
fun rememberVoiceInput(onText: (String) -> Unit, languageTag: () -> String = { "fa-IR" }): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) onText(text)
        }
    }
    return remember(launcher) {
        {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            runCatching { launcher.launch(intent) }
            Unit
        }
    }
}

/** Native text-to-speech wrapper. Silently does nothing if the engine is missing. */
class Speaker(context: Context, private val languageTag: String = "fa-IR") {

    private var tts: TextToSpeech? = null
    private var ready = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) runCatching { tts?.language = Locale.forLanguageTag(languageTag) }
        }
    }

    fun speak(text: String) {
        if (!ready) return
        val clean = text.replace(Regex("```[\\s\\S]*?```"), "  کد ").take(600)
        runCatching { tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "mc-${System.currentTimeMillis()}") }
    }

    fun stop() = runCatching { tts?.stop() }

    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}

@Composable
fun rememberSpeaker(languageTag: String = "fa-IR"): Speaker {
    val context = androidx.compose.ui.platform.LocalContext.current
    val speaker = remember(languageTag) { Speaker(context, languageTag) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker
}
