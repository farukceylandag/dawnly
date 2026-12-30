package app.dawnly.ui.panel

import android.content.Intent
import android.net.Uri
import android.os.Build

/** What another app handed to the panel. */
data class Request(
    val text: String = "",
    val images: List<Uri> = emptyList(),
) {
    companion object {
        fun from(intent: Intent): Request =
            when (intent.action) {
                Intent.ACTION_PROCESS_TEXT -> {
                    Request(text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty())
                }

                Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                    Request(
                        text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
                        images = streams(intent),
                    )
                }

                else -> {
                    Request()
                }
            }

        private fun streams(intent: Intent): List<Uri> {
            val multiple = intent.action == Intent.ACTION_SEND_MULTIPLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (multiple) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
                }
            } else {
                @Suppress("DEPRECATION")
                if (multiple) {
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                } else {
                    listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM))
                }
            }
        }
    }
}
