package com.uvision3d.memesweep.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val relativePath: String,
    val bucket: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    /** Aufnahmezeit (EXIF) oder Hinzufüge-Zeit, in Millisekunden. */
    val timestampMs: Long,
    /** true, wenn DATE_TAKEN gesetzt ist – meist ein Hinweis auf ein echtes Kamerafoto. */
    val hasDateTaken: Boolean,
    val isFavorite: Boolean,
    val ownerPackage: String?,
)

/** Liest alle Bilder aus dem MediaStore (alle Speicher-Volumes, ohne Papierkorb). */
class MediaScanner(private val context: Context) {

    fun queryAll(): List<MediaItem> {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.ORIENTATION,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.IS_FAVORITE,
            MediaStore.Images.Media.OWNER_PACKAGE_NAME,
        )
        val items = ArrayList<MediaItem>()
        context.contentResolver.query(
            collection, projection, null, null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val pathCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            val bucketCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val wCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val hCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val oriCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.ORIENTATION)
            val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val takenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val favCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.IS_FAVORITE)
            val ownerCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.OWNER_PACKAGE_NAME)

            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                var w = c.getInt(wCol)
                var h = c.getInt(hCol)
                val orientation = c.getInt(oriCol)
                if (orientation == 90 || orientation == 270) {
                    val t = w; w = h; h = t
                }
                val taken = if (c.isNull(takenCol)) 0L else c.getLong(takenCol)
                val added = c.getLong(addedCol) * 1000L
                items += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = c.getString(nameCol) ?: "",
                    relativePath = c.getString(pathCol) ?: "",
                    bucket = c.getString(bucketCol) ?: "",
                    mimeType = c.getString(mimeCol) ?: "",
                    width = w,
                    height = h,
                    sizeBytes = c.getLong(sizeCol),
                    timestampMs = if (taken > 0) taken else added,
                    hasDateTaken = taken > 0,
                    isFavorite = c.getInt(favCol) == 1,
                    ownerPackage = c.getString(ownerCol),
                )
            }
        }
        return items
    }
}
