package app.dawnly.ai

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Our copies of shared images: the sender's read permission ends quickly. */
class ImageStore(
    private val context: Context,
) {
    private val folder = File(context.filesDir, "images")

    /** Returns the stored file name, or null when the image cannot be read. */
    fun copy(source: Uri): String? {
        // A file path or our own provider would let another app make us send our own private files.
        if (source.scheme != ContentResolver.SCHEME_CONTENT) return null
        if (source.authority == "${context.packageName}.images") return null
        val type = context.contentResolver.getType(source)
        if (type?.startsWith("image/") != true) return null
        folder.mkdirs()
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "jpg"
        val name = "${System.nanoTime()}.$extension"
        return try {
            context.contentResolver.openInputStream(source)?.use { input ->
                File(folder, name).outputStream().use(input::copyTo)
                name
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /** Deletes copies older than a day, except the ones still waiting in the basket. */
    fun prune(keep: Set<String>) {
        val limit = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        folder.listFiles()?.filter { it.name !in keep && it.lastModified() < limit }?.forEach { it.delete() }
    }

    /** `File(name).name` drops path parts, so nothing outside the folder can be reached. */
    fun file(name: String) = File(folder, File(name).name)

    fun uri(name: String): Uri = Uri.parse("content://${context.packageName}.images/$name")
}
