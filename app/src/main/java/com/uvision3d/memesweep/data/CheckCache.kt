package com.uvision3d.memesweep.data

import android.content.Context
import java.io.File

/**
 * Merkt sich das Analyse-Ergebnis pro Bild (Schlüssel: ID + Dateigröße),
 * damit ein erneuter Scan nur neue oder geänderte Bilder prüfen muss.
 * Zeilenformat: key \t wichtigGrund \t memeScore
 */
class CheckCache(context: Context) {
    private val file = File(context.filesDir, "analysis_cache_v2.tsv")
    private val map = HashMap<String, Analysis>()

    init {
        File(context.filesDir, "important_cache.tsv").delete() // altes Format aus v0.1.1
        if (file.exists()) {
            file.forEachLine { line ->
                val parts = line.split('\t')
                if (parts.size == 3) {
                    map[parts[0]] = Analysis(
                        importantReason = parts[1].ifEmpty { null },
                        memeScore = parts[2].toFloatOrNull(),
                    )
                }
            }
        }
    }

    private fun key(item: MediaItem) = "${item.id}:${item.sizeBytes}"

    @Synchronized
    fun get(item: MediaItem): Analysis? = map[key(item)]

    @Synchronized
    fun put(item: MediaItem, analysis: Analysis) {
        map[key(item)] = analysis
    }

    @Synchronized
    fun save() {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.bufferedWriter().use { w ->
            map.forEach { (k, a) ->
                w.append(k).append('\t')
                    .append(a.importantReason.orEmpty()).append('\t')
                    .append(a.memeScore?.toString().orEmpty()).append('\n')
            }
        }
        tmp.renameTo(file)
    }
}
