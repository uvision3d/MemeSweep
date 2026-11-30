package com.uvision3d.memesweep.data

import android.annotation.SuppressLint
import android.content.Context
import android.util.Half
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream

/**
 * Speichert die 512-dim Bild-Fingerabdrücke (als float16, ~1 KB pro Bild) dauerhaft.
 * Damit können Inhalts-Kategorien, Schwellen und das persönliche Training jederzeit
 * neu berechnet werden – ohne die Bilder erneut durch die KI zu schicken.
 *
 * Format: Datensätze [id: Long][size: Long][DIM × Half-Bits: Short], nur angehängt;
 * beim Laden gewinnt der letzte Eintrag pro Bild.
 */
class EmbeddingStore(context: Context) {
    private val file = File(context.filesDir, "embeddings_v1.bin")
    private var out: DataOutputStream? = null

    /** Lädt alle Fingerabdrücke, Schlüssel = [key]. */
    // Absichtlich: float16-Bits werden roh als Short gespeichert/gelesen.
    @SuppressLint("HalfFloat")
    fun loadAll(): HashMap<String, FloatArray> {
        val map = HashMap<String, FloatArray>()
        if (!file.exists()) return map
        DataInputStream(BufferedInputStream(file.inputStream(), 1 shl 16)).use { input ->
            try {
                while (true) {
                    val id = input.readLong()
                    val size = input.readLong()
                    val v = FloatArray(DIM) { Half.toFloat(input.readShort()) }
                    map["$id:$size"] = v
                }
            } catch (_: EOFException) {
                // Ende erreicht (ein evtl. halb geschriebener letzter Datensatz wird verworfen)
            }
        }
        return map
    }

    // Absichtlich: float16-Bits werden roh als Short gespeichert/gelesen.
    @SuppressLint("HalfFloat")
    @Synchronized
    fun append(item: MediaItem, embedding: FloatArray) {
        val o = out ?: DataOutputStream(BufferedOutputStream(FileOutputStream(file, true), 1 shl 16)).also { out = it }
        o.writeLong(item.id)
        o.writeLong(item.sizeBytes)
        for (f in embedding) o.writeShort(Half.toHalf(f).toInt())
    }

    @Synchronized
    fun flush() {
        out?.flush()
    }

    @Synchronized
    fun close() {
        out?.close()
        out = null
    }

    companion object {
        const val DIM = 512
        fun key(item: MediaItem) = "${item.id}:${item.sizeBytes}"
    }
}
