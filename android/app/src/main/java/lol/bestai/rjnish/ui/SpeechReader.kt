package lol.bestai.rjnish.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Lightweight native Android Text-to-Speech controller for 1-tap Read Aloud on assistant replies.
 */
class SpeechReader(context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var destroyed = false
    var speakingMessageId by mutableStateOf<String?>(null)
        private set

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (destroyed) {
                runCatching { tts?.shutdown() }
                tts = null
                return@TextToSpeech
            }
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setSpeechRate(1.04f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (speakingMessageId == utteranceId) speakingMessageId = null
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (speakingMessageId == utteranceId) speakingMessageId = null
                        }
                    }
                })
                ready = true
            }
        }
    }

    fun toggleSpeak(messageId: String, rawMarkdown: String) {
        if (!ready || destroyed) return
        if (speakingMessageId == messageId) {
            stop()
            return
        }
        val clean = lol.bestai.rjnish.data.ConversationText.masked(rawMarkdown)
            .replace(Regex("""\[\[PHONE_ACTION:\{.*?\}\]\]"""), "")
            .replace(Regex("""```[\s\S]*?```"""), " Code snippet omitted. ")
            .replace(Regex("""!\[[^\]]*]\([^)]+\)"""), "")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace(Regex("""[#*_`>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(3600)
        if (clean.isBlank()) return
        speakingMessageId = messageId
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    fun stop() {
        tts?.stop()
        speakingMessageId = null
    }

    fun shutdown() {
        destroyed = true
        ready = false
        tts?.stop()
        tts?.shutdown()
        tts = null
        speakingMessageId = null
    }
}
