package app.dawnly.ui.panel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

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

    fun start() {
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

    fun stop() {
        recognizer?.stopListening()
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    private val callbacks =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = listener.onListening()

            override fun onPartialResults(partialResults: Bundle?) = deliver(partialResults, final = false)

            override fun onResults(results: Bundle?) = deliver(results, final = true)

            override fun onError(error: Int) = listener.onFailed()

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = listener.onLevel(rmsdB)

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }

    private fun deliver(
        results: Bundle?,
        final: Boolean,
    ) {
        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (words.isNotEmpty() || final) listener.onWords(words, final)
    }
}
