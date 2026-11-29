package com.uvision3d.memesweep.data

import android.content.Context
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/**
 * Zero-Shot-Klassifikation: Das Bild-Embedding wird mit vorab berechneten Text-Embeddings
 * ("a meme", "a selfie", "a photo of food" …) verglichen. Softmax über alle Prompts,
 * dann pro Klasse aufsummiert.
 *
 * Assets: `<name>.bin` (float32 little endian, count × dim) und `<name>.json` (Klassen + Zuordnung).
 */
class ZeroShot(context: Context, name: String) {
    val classes: List<String>
    private val prompts: Array<FloatArray>
    private val owner: IntArray
    private val logitScale: Float

    init {
        val meta = JSONObject(context.assets.open("$name.json").bufferedReader().use { it.readText() })
        val dim = meta.getInt("dim")
        logitScale = meta.getDouble("logitScale").toFloat()
        val cls = meta.getJSONArray("classes")
        classes = List(cls.length()) { cls.getString(it) }
        val own = meta.getJSONArray("owner")
        owner = IntArray(own.length()) { own.getInt(it) }
        val raw = context.assets.open("$name.bin").use { it.readBytes() }
        val fb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        prompts = Array(owner.size) { FloatArray(dim).also { fb.get(it) } }
    }

    /** Wahrscheinlichkeit pro Klasse (Summe = 1). */
    fun classProbs(embedding: FloatArray): FloatArray {
        val logits = FloatArray(prompts.size) { logitScale * Vec.dot(embedding, prompts[it]) }
        val maxLogit = logits.max()
        val out = DoubleArray(classes.size)
        var sum = 0.0
        for (i in logits.indices) {
            val e = exp((logits[i] - maxLogit).toDouble())
            sum += e
            out[owner[i]] += e
        }
        return FloatArray(classes.size) { (out[it] / sum).toFloat() }
    }
}
