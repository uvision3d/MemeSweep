package com.uvision3d.memesweep.data

import android.content.Context
import java.io.File

/**
 * Merkt sich das Analyse-Ergebnis pro Bild (Schlüssel: ID + Dateigröße),
 * damit ein erneuter Scan nur neue oder geänderte Bilder prüfen muss.
 * Zeilenformat: key \t wichtigGrund \t memeScore \t textZeichen
 */
class CheckCache(context: Context) {
    private val file = File(context.filesDir, "analysis_cache_v3.tsv")
    private val map = HashMap<String, Analysis>()

    init {
        // Alte Formate: v0.1.1 (nur QR) und v0.2.0 (Prompts ohne Personen-Fotos) neu berechnen.
        File(context.filesDir, "important_cache.tsv").delete()
        File(context.filesDir, "analysis_cache_v2.tsv").delete()
        if (file.exists()) {
            file.forEachLine { line ->
                val parts = line.split('\t')
                if (parts.size == 4) {
                    map[parts[0]] = Analysis(
                        importantReason = parts[1].ifEmpty { null },
                        memeScore = parts[2].toFloatOrNull(),
                        textChars = parts[3].toIntOrNull(),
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
                    .append(a.memeScore?.toString().orEmpty()).append('\t')
                    .append(a.textChars?.toString().orEmpty()).append('\n')
            }
        }
        tmp.renameTo(file)
    }
}
