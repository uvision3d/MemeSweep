package com.uvision3d.memesweep.data

import android.content.Context
import androidx.core.content.edit
import kotlin.math.exp

/** Deine Trainings-Antworten: Bild-ID → Meme ja/nein. */
class LabelStore(context: Context) {
    private val prefs = context.getSharedPreferences("labels", Context.MODE_PRIVATE)

    fun all(): Map<Long, Boolean> = prefs.getStringSet(KEY, emptySet())!!.mapNotNull { entry ->
        val (id, v) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        id.toLongOrNull()?.let { it to (v == "1") }
    }.toMap()

    fun set(id: Long, isMeme: Boolean) {
        val others = prefs.getStringSet(KEY, emptySet())!!.filterNot { it.startsWith("$id:") }
        prefs.edit { putStringSet(KEY, (others + "$id:${if (isMeme) 1 else 0}").toSet()) }
    }

    fun reset() = prefs.edit { remove(KEY) }

    private companion object {
        const val KEY = "meme_labels"
    }
}

/**
 * Persönliches Meme-Modell: logistische Regression auf den Bild-Fingerabdrücken,
 * trainiert direkt auf dem Handy mit deinen Antworten (dauert Millisekunden).
 * Wird mit der Zero-Shot-KI gemischt, sobald genug Beispiele beider Sorten da sind.
 */
class PersonalModel private constructor(private val w: FloatArray, private val b: Float) {

    fun predict(embedding: FloatArray): Float = sigmoid(Vec.dot(w, embedding) + b)

    companion object {
        const val MIN_PER_CLASS = 5

        /** Trainiert ein Modell, oder null wenn zu wenige Beispiele da sind. */
        fun train(examples: List<Pair<FloatArray, Boolean>>): PersonalModel? {
            val pos = examples.count { it.second }
            val neg = examples.size - pos
            if (pos < MIN_PER_CLASS || neg < MIN_PER_CLASS) return null

            val dim = examples.first().first.size
            val w = FloatArray(dim)
            var b = 0f
            // Klassen ausbalancieren, damit 50 "Nein" und 5 "Ja" nicht alles kippen.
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

/** Welche Kategorien für dich "unnötig" sind – frei anhakbar. */
class JunkPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("junk", Context.MODE_PRIVATE)

    fun categories(): Set<Category> =
        prefs.getStringSet(KEY, null)
            ?.mapNotNull { name -> Category.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?: DEFAULT

    fun set(categories: Set<Category>) = prefs.edit { putStringSet(KEY, categories.map { it.name }.toSet()) }

    private companion object {
        const val KEY = "categories"
        val DEFAULT = setOf(Category.MEME, Category.SCREENSHOT, Category.ACCIDENTAL)
    }
}

/** Feinjustierung – alles in der App einstellbar. */
class TuningStore(context: Context) {
    private val prefs = context.getSharedPreferences("tuning", Context.MODE_PRIVATE)

    var memeShow: Float
        get() = prefs.getFloat("meme_show", 0.5f)
        set(v) = prefs.edit { putFloat("meme_show", v) }

    var memePreselect: Float
        get() = prefs.getFloat("meme_preselect", 0.8f)
        set(v) = prefs.edit { putFloat("meme_preselect", v) }

    var minTextChars: Int
        get() = prefs.getInt("min_text", 12)
        set(v) = prefs.edit { putInt("min_text", v) }

    /** Gewicht des persönlichen Modells (0 = nur Zero-Shot-KI, 1 = nur dein Training). */
    var personalWeight: Float
        get() = prefs.getFloat("personal_weight", 0.5f)
        set(v) = prefs.edit { putFloat("personal_weight", v) }

    fun snapshot() = Tuning(memeShow, memePreselect, minTextChars, personalWeight)

    fun reset() = prefs.edit { clear() }
}

data class Tuning(
    val memeShow: Float,
    val memePreselect: Float,
    val minTextChars: Int,
    val personalWeight: Float,
)
