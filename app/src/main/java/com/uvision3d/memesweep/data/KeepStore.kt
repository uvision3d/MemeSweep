package com.uvision3d.memesweep.data

import android.content.Context
import androidx.core.content.edit

/** Merkt sich Bilder, die du bewusst behalten willst – die werden nie wieder vorgeschlagen. */
class KeepStore(context: Context) {
    private val prefs = context.getSharedPreferences("keep", Context.MODE_PRIVATE)

    fun keptIds(): Set<Long> =
        prefs.getStringSet(KEY, emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    fun keep(ids: Collection<Long>) {
        val updated = prefs.getStringSet(KEY, emptySet())!! + ids.map { it.toString() }
        prefs.edit { putStringSet(KEY, updated) }
    }

    fun count(): Int = prefs.getStringSet(KEY, emptySet())!!.size

    fun reset() = prefs.edit { remove(KEY) }

    private companion object {
        const val KEY = "kept_ids"
    }
}
