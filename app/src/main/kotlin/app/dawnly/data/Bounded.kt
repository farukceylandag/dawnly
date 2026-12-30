package app.dawnly.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Everything in the stream, or null once it passes [most] bytes: it is never all held first. */
fun InputStream.readAtMost(most: Int): ByteArray? {
    val kept = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return kept.toByteArray()
        if (kept.size() + count > most) return null
        kept.write(buffer, 0, count)
    }
}
