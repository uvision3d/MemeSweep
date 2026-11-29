package com.uvision3d.memesweep.data

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Zero-Shot-Meme-Erkennung mit Apples MobileCLIP-S0 (Bild-Encoder als ONNX, läuft offline).
 *
 * Die Text-Embeddings der Prompts ("a meme", "a selfie", …) sind vorab berechnet
 * (assets/prompt_embeds.bin). Das Bild-Embedding wird mit allen Prompts verglichen,
 * per Softmax in Wahrscheinlichkeiten umgerechnet und die Meme-Prompts aufsummiert.
 *
 * Vorverarbeitung wie in der Evaluation: längste Seite auf 256 px, schwarzer Rand
 * zum Quadrat (kein Zuschnitt – sonst gehen Meme-Texte oben/unten verloren), RGB / 255.
 */
class MemeModel(context: Context) : AutoCloseable {

    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val prompts: Array<FloatArray>
    private val memeCount: Int
    private val logitScale: Float

    init {
        val modelBytes = context.assets.open("mobileclip_s0_vision.onnx").use { it.readBytes() }
        session = env.createSession(
            modelBytes,
            OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            },
        )
        val meta = JSONObject(context.assets.open("prompts.json").bufferedReader().use { it.readText() })
        val dim = meta.getInt("dim")
        val count = meta.getInt("count")
        memeCount = meta.getInt("memeCount")
        logitScale = meta.getDouble("logitScale").toFloat()
        val raw = context.assets.open("prompt_embeds.bin").use { it.readBytes() }
        val fb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        prompts = Array(count) { FloatArray(dim).also { fb.get(it) } }
    }

    /** Wahrscheinlichkeit (0..1), dass das Bild ein Meme ist. */
    fun memeScore(source: Bitmap): Float {
        val input = preprocess(source)
        val embedding = OnnxTensor.createTensor(env, input, longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { t ->
            session.run(mapOf(session.inputNames.first() to t)).use { out ->
                @Suppress("UNCHECKED_CAST")
                (out[0].value as Array<FloatArray>)[0]
            }
        }
        normalize(embedding)
        val logits = FloatArray(prompts.size) { i -> logitScale * dot(embedding, prompts[i]) }
        val maxLogit = logits.max()
        var sum = 0.0
        var memeSum = 0.0
        for (i in logits.indices) {
            val e = exp((logits[i] - maxLogit).toDouble())
            sum += e
            if (i < memeCount) memeSum += e
        }
        return (memeSum / sum).toFloat()
    }

    private fun preprocess(src: Bitmap): FloatBuffer {
        val scale = SIZE.toFloat() / max(src.width, src.height)
        val w = (src.width * scale).roundToInt().coerceIn(1, SIZE)
        val h = (src.height * scale).roundToInt().coerceIn(1, SIZE)
        val square = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(square).apply {
            drawColor(Color.BLACK)
            val scaled = Bitmap.createScaledBitmap(src, w, h, true)
            drawBitmap(scaled, ((SIZE - w) / 2).toFloat(), ((SIZE - h) / 2).toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
            if (scaled !== src) scaled.recycle()
        }
        val pixels = IntArray(SIZE * SIZE)
        square.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        square.recycle()

        // NCHW: erst alle R-, dann G-, dann B-Werte.
        val buf = FloatBuffer.allocate(3 * SIZE * SIZE)
        val plane = SIZE * SIZE
        for (i in 0 until plane) {
            val p = pixels[i]
            buf.put(i, ((p shr 16) and 0xFF) / 255f)
            buf.put(plane + i, ((p shr 8) and 0xFF) / 255f)
            buf.put(2 * plane + i, (p and 0xFF) / 255f)
        }
        return buf
    }

    private fun normalize(v: FloatArray) {
        val n = sqrt(dot(v, v))
        if (n > 0f) for (i in v.indices) v[i] /= n
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    override fun close() = session.close()

    private companion object {
        const val SIZE = 256
    }
}
