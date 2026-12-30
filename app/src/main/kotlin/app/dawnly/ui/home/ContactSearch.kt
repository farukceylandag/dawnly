package app.dawnly.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.Contacts
import java.io.IOException

/** People whose name matches what is typed. Read as asked, never kept. */
object ContactSearch {
    data class Person(
        val name: String,
        val link: Uri,
        val photo: Bitmap?,
    )

    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun matching(
        context: Context,
        typed: String,
        most: Int,
    ): List<Person> {
        if (!allowed(context)) return emptyList()
        val uri = Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(typed))
        val columns =
            arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI)
        return context.contentResolver
            .query(uri, columns, null, null, null)
            ?.use { found ->
                val people = ArrayList<Person>()
                while (people.size < most && found.moveToNext()) {
                    val name = found.getString(2) ?: continue
                    val link = Contacts.getLookupUri(found.getLong(0), found.getString(1)) ?: continue
                    people.add(Person(name, link, found.getString(3)?.let { photo(context, Uri.parse(it)) }))
                }
                people
            }.orEmpty()
    }

    /** The small copy of a person's picture; null when it cannot be read. */
    private fun photo(
        context: Context,
        uri: Uri,
    ): Bitmap? =
        try {
            context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
        } catch (_: IOException) {
            null
        }
}
