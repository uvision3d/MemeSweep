package com.uvision3d.memesweep.data

import android.annotation.SuppressLint
import android.content.Context
import android.util.Half
import androidx.core.content.edit
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import kotlin.math.exp

/**
 * Deine Antworten "unnütz" / "behalten" – samt Fingerabdruck des Bildes.
 * Der Fingerabdruck wird mitgespeichert, damit ein gelöschtes Bild weiter als Beispiel zählt.
 *
 * Quellen: Trainings-Modus, Buttons in der Vorschau – und automatisch jedes Bild, das du über die
 * App löschst (= unnütz) oder behältst (= wichtig). So lernt die App beim normalen Benutzen mit.
 *
 * Format: Datensätze [id: Long][junk: Byte][DIM × Half: Short], nur angehängt; letzter gewinnt.
 */
class TrainingStore(context: Context) {
    private val file = File(context.filesDir, "training_v1.bin")

    data class Example(val junk: Boolean, val embedding: FloatArray)

    // Absichtlich: float16-Bits werden roh als Short gespeichert/gelesen.
    @SuppressLint("HalfFloat")
    fun loadAll(): LinkedHashMap<Long, Example> {
        val map = LinkedHashMap<Long, Example>()
        if (!file.exists()) return map
        DataInputStream(BufferedInputStream(file.inputStream(), 1 shl 16)).use { input ->
            try {
                while (true) {
                    val id = input.readLong()
                    val junk = input.readByte().toInt() == 1
                    val v = FloatArray(EmbeddingStore.DIM) { Half.toFloat(input.readShort()) }
                    map.remove(id) // Reihenfolge = zuletzt beantwortet zuletzt
                    map[id] = Example(junk, v)
                }
            } catch (_: EOFException) {
            }
        }
        return map
    }

    // Absichtlich: float16-Bits werden roh als Short gespeichert/gelesen.
    @SuppressLint("HalfFloat")
    @Synchronized
    fun add(examples: List<Pair<Long, Example>>) {
        if (examples.isEmpty()) return
        DataOutputStream(FileOutputStream(file, true).buffered()).use { out ->
            for ((id, ex) in examples) {
                out.writeLong(id)
                out.writeByte(if (ex.junk) 1 else 0)
                for (f in ex.embedding) out.writeShort(Half.toHalf(f).toInt())
            }
        }
    }

    fun reset() {
        file.delete()
    }
}

/**
 * Persönliches Unnütz-Modell: logistische Regression auf den Bild-Fingerabdrücken,
 * trainiert direkt auf dem Handy (dauert Millisekunden bis wenige Sekunden).
 */
class PersonalModel private constructor(private val w: FloatArray, private val b: Float) {

    /** Wahrscheinlichkeit 0..1, dass du das Bild unnütz findest. */
    fun predict(embedding: FloatArray): Float = sigmoid(Vec.dot(w, embedding) + b)

    companion object {
        const val MIN_PER_CLASS = 5
        /** Neueste Beispiele, die ins Training gehen (hält es auch nach Monaten schnell). */
        const val MAX_EXAMPLES = 4000

        /** Trainiert ein Modell, oder null wenn zu wenige Beispiele da sind. */
        fun train(all: List<Pair<FloatArray, Boolean>>): PersonalModel? {
            val examples = if (all.size > MAX_EXAMPLES) all.takeLast(MAX_EXAMPLES) else all
            val pos = examples.count { it.second }
            val neg = examples.size - pos
            if (pos < MIN_PER_CLASS || neg < MIN_PER_CLASS) return null

            val dim = examples.first().first.size
            val w = FloatArray(dim)
            var b = 0f
            // Klassen ausbalancieren, damit 500 "unnütz" und 10 "behalten" nicht alles kippen.
            val wPos = examples.size / (2f * pos)
            val wNeg = examples.size / (2f * neg)
            val lr = 2f
            val l2 = 1e-3f
            val grad = FloatArray(dim)
            repeat(EPOCHS) {
                grad.fill(0f)
                var gb = 0f
                for ((x, y) in examples) {
                    // Embeddings sind normalisiert (Werte ~±0.1) → mit 10 skalieren für schnellere Konvergenz.
                    val p = sigmoid(SCALE * Vec.dot(w, x) + b)
                    val err = (p - if (y) 1f else 0f) * (if (y) wPos else wNeg)
                    for (i in 0 until dim) grad[i] += err * x[i] * SCALE
                    gb += err
                }
                val n = examples.size.toFloat()
                for (i in 0 until dim) w[i] -= lr * (grad[i] / n + l2 * w[i])
                b -= lr * gb / n
            }
            for (i in 0 until dim) w[i] *= SCALE
            return PersonalModel(w, b)
        }

        private const val EPOCHS = 300
        private const val SCALE = 10f

        private fun sigmoid(z: Float) = (1.0 / (1.0 + exp(-z.toDouble()))).toFloat()
    }
}

/** Welche Kategorien für dich "unnütz" sind – frei anhakbar. */
class JunkPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("junk", Context.MODE_PRIVATE)

    fun categories(): Set<Category> =
        prefs.getStringSet(KEY, null)
            ?.mapNotNull { name -> Category.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?: DEFAULT

    fun set(categories: Set<Category>) = prefs.edit { putStringSet(KEY, categories.map { it.name }.toSet()) }

    private companion object {
        // v2-Schlüssel: neue Standard-Auswahl fürs Unnütz-Konzept (alte Auswahl aus 0.6/0.7 war meme-lastig).
        const val KEY = "categories_v2"
        val DEFAULT = setOf(
            Category.MEME, Category.SCREENSHOT, Category.SCREENSHOT_SERIES,
            Category.DUPLICATES, Category.FORWARDED, Category.ACCIDENTAL,
        )
    }
}

/** Feinjustierung – alles in der App einstellbar. */
class TuningStore(context: Context) {
    private val prefs = context.getSharedPreferences("tuning_v2", Context.MODE_PRIVATE)

    fun snapshot() = Tuning(
        junkPreselect = prefs.getFloat("junk_preselect", 0.85f),
        junkShow = prefs.getFloat("junk_show", 0.7f),
        personalWeight = prefs.getFloat("personal_weight", 0.5f),
        cameraPreselect = prefs.getBoolean("camera_preselect", false),
        memeShow = prefs.getFloat("meme_show", 0.5f),
        minTextChars = prefs.getInt("min_text", 12),
    )

    fun save(t: Tuning) = prefs.edit {
        putFloat("junk_preselect", t.junkPreselect)
        putFloat("junk_show", t.junkShow)
        putFloat("personal_weight", t.personalWeight)
        putBoolean("camera_preselect", t.cameraPreselect)
        putFloat("meme_show", t.memeShow)
        putInt("min_text", t.minTextChars)
    }

    fun reset() = prefs.edit { clear() }
}

data class Tuning(
    /** Ab diesem Unnütz-Score wird ein Bild vorausgewählt. */
    val junkPreselect: Float,
    /** Ab hier schlägt dein Training auch Bilder außerhalb deiner Kategorien vor. */
    val junkShow: Float,
    /** Gewicht deines Trainings (0 = nur Kategorien, 1 = nur Training). */
    val personalWeight: Float,
    /** Dürfen Kamerafotos vorausgewählt werden? */
    val cameraPreselect: Boolean,
    /** Ab hier zählt ein Bild als Meme. */
    val memeShow: Float,
    /** So viel Text braucht ein Meme, um als sicher zu gelten. */
    val minTextChars: Int,
)
