package com.uvision3d.memesweep.data

import android.content.Context
import java.io.File

/**
 * Merkt sich das Ergebnis des QR-/Barcode-Checks pro Bild (Schlüssel: ID + Dateigröße),
 * damit ein erneuter Scan nur neue oder geänderte Bilder prüfen muss.
 */
class CheckCache(context: Context) {
    private val file = File(context.filesDir, "important_cache.tsv")
    private val map = HashMap<String, String>()

    init {
        if (file.exists()) {
            file.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
    }

    private fun key(item: MediaItem) = "${item.id}:${item.sizeBytes}"

    /** null = noch nicht geprüft; "" = geprüft, nichts gefunden; sonst Grund. */
    @Synchronized
    fun get(item: MediaItem): String? = map[key(item)]

    @Synchronized
    fun put(item: MediaItem, reason: String?) {
        map[key(item)] = reason.orEmpty()
    }

    @Synchronized
    fun save() {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.bufferedWriter().use { w ->
            map.forEach { (k, v) -> w.append(k).append('\t').append(v).append('\n') }
        }
        tmp.renameTo(file)
    }
}
