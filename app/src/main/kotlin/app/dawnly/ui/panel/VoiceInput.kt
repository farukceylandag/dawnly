package app.dawnly.ui.panel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import app.dawnly.core.Dictation

/** Push to talk with the phone's own speech recognition. */
class VoiceInput(
    private val context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onListening()

        /** Called with partial results while the user speaks, then once with [final] set. */
        fun onWords(
            words: String,
            final: Boolean,
        )

        fun onFailed()

        fun onLevel(rms: Float)
    }

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    private var dictation = Dictation()
    private var wanted = false

    fun start() {
        dictation = Dictation()
        wanted = true
        turn()
    }

    private fun turn() {
        recognizer?.destroy()
        recognizer =
            SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(callbacks)
                startListening(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
                )
            }
    }

    /** What was heard until now is still delivered. */
    fun stop() {
        wanted = false
        recognizer?.stopListening()
    }

    fun release() {
        wanted = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun turnEnded(
        heard: String,
        canGoOn: Boolean,
    ) {
        val more = dictation.take(heard)
        if (wanted && canGoOn && more) {
            turn()
        } else if (dictation.said.isEmpty() && !canGoOn) {
            listener.onFailed()
        } else {
            listener.onWords(dictation.said, true)
        }
    }

    private val callbacks =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = listener.onListening()

            override fun onPartialResults(partialResults: Bundle?) {
                val heard = words(partialResults)
                if (heard.isNotEmpty()) listener.onWords(dictation.with(heard), false)
            }

            override fun onResults(results: Bundle?) = turnEnded(words(results), canGoOn = true)

            override fun onError(error: Int) {
                val silence =
                    error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                turnEnded("", canGoOn = silence)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = listener.onLevel(rmsdB)

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }

    private fun words(results: Bundle?) =
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
}
