package tech.filmshift.filmshift.render

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import java.io.File

/**
 * Transformer writes to a private file; the user expects the result in their
 * gallery. minSdk 29 means a scoped MediaStore insert with IS_PENDING and no
 * storage permission at all.
 */
object MediaStorePublisher {

    fun publish(context: Context, file: File, displayName: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Filmshift")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore refused the insert")

        resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }

        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        file.delete()
        return uri.toString()
    }
}
