package app.dawnly.ai

import android.content.Context
import android.net.Uri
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
        folder.mkdirs()
        val extension = if (context.contentResolver.getType(source)?.contains("png") == true) "png" else "jpg"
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
