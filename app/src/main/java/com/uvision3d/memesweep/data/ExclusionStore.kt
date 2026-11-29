package com.uvision3d.memesweep.data

import android.content.Context
import androidx.core.content.edit

/** Ordner (RELATIVE_PATH), die nie durchsucht werden – z. B. deine Lieblings-Meme-Sammlung. */
class ExclusionStore(context: Context) {
    private val prefs = context.getSharedPreferences("exclusions", Context.MODE_PRIVATE)

    fun folders(): Set<String> = prefs.getStringSet(KEY, emptySet())!!.toSet()

    fun set(folder: String, excluded: Boolean) {
        val updated = if (excluded) folders() + folder else folders() - folder
        prefs.edit { putStringSet(KEY, updated) }
    }

    fun isExcluded(item: MediaItem, excluded: Set<String> = folders()): Boolean =
        excluded.any { item.relativePath.startsWith(it, ignoreCase = true) }

    private companion object {
        const val KEY = "folders"
    }
}
