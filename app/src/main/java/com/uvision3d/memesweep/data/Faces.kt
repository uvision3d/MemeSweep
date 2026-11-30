package com.uvision3d.memesweep.data

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.Half
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import kotlin.math.atan2
import kotlin.math.max

/**
 * Findet Gesichter (ML Kit, offline) und berechnet für jedes den Fingerabdruck (MobileFaceNet).
 * Genutzt beim Scan und für Kontaktbilder. Zu kleine Gesichter (< 40 px) werden übersprungen.
 */
class FaceFinder(context: Context) : AutoCloseable {
    private val model = FaceModel(context)
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
    )

    /** null = Suche fehlgeschlagen; leer = keine Gesichter. Boxen relativ (0..1) zum Bild. */
    suspend fun find(bitmap: Bitmap): List<Face>? = try {
        val found = withTimeoutOrNull(5_000) {
            detector.process(InputImage.fromBitmap(bitmap, 0)).await()
        }
        if (found == null) {
            null
        } else {
            val w = bitmap.width.toFloat()
            val h = bitmap.height.toFloat()
            found.filter { it.boundingBox.width() >= 40 && it.boundingBox.height() >= 40 }
                .sortedByDescending { it.boundingBox.width() * it.boundingBox.height() }
                .take(FaceStore.MAX_FACES)
                .map { f ->
                    val b = f.boundingBox
                    val box = RectF(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
                    val eyeA = f.getLandmark(FaceLandmark.LEFT_EYE)?.position?.let { it.x to it.y }
                    val eyeB = f.getLandmark(FaceLandmark.RIGHT_EYE)?.position?.let { it.x to it.y }
                    // Für die Drehung: das im Bild linke Auge zuerst.
                    val (l, r) = if (eyeA != null && eyeB != null && eyeA.first > eyeB.first) eyeB to eyeA else eyeA to eyeB
                    Face(RectF(box.left / w, box.top / h, box.right / w, box.bottom / h), model.embed(bitmap, box, l, r))
                }
        }
    } catch (e: Exception) {
        null
    }

    override fun close() {
        detector.close()
        model.close()
    }
}

/** Ein gefundenes Gesicht: Box (relativ 0..1 zum Bild) + 128-dim Gesichts-Fingerabdruck. */
class Face(val box: RectF, val embedding: FloatArray)

/**
 * MobileFaceNet (Qualcomm AI Hub, Apache 2.0): 112×112 RGB-Gesicht → 128-dim Fingerabdruck.
 * Gleiche Person ≈ Kosinus ≥ 0,45 (lokaler Test: gleiche Person 0,54–0,61, andere ≤ 0,31).
 * Das exportierte Modell vergleicht zwei Bilder; wir geben dasselbe Gesicht zweimal hinein.
 */
class FaceModel(context: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = env.createSession(
        context.assets.open("mobilefacenet.onnx").use { it.readBytes() },
        OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) },
    )

    /**
     * Schneidet das Gesicht aus [src] aus, dreht es so, dass die Augen waagerecht liegen,
     * und berechnet den Fingerabdruck. [eyeL]/[eyeR]: Augenpositionen in Pixeln (oder null).
     */
    fun embed(src: Bitmap, box: RectF, eyeL: Pair<Float, Float>?, eyeR: Pair<Float, Float>?): FloatArray {
        val crop = alignedCrop(src, box, eyeL, eyeR)
        val pixels = IntArray(SIZE * SIZE)
        crop.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        crop.recycle()
        val plane = SIZE * SIZE
        val buf = FloatBuffer.allocate(3 * plane)
        for (i in 0 until plane) {
            val p = pixels[i]
            buf.put(i, ((p shr 16) and 0xFF) / 255f)
            buf.put(plane + i, ((p shr 8) and 0xFF) / 255f)
            buf.put(2 * plane + i, (p and 0xFF) / 255f)
        }
        val shape = longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())
        val out = OnnxTensor.createTensor(env, buf, shape).use { t1 ->
            buf.rewind()
            OnnxTensor.createTensor(env, buf, shape).use { t2 ->
                session.run(mapOf("img1" to t1, "img2" to t2)).use { r ->
                    @Suppress("UNCHECKED_CAST")
                    (r[0].value as Array<FloatArray>)[0]
                }
            }
        }
        return Vec.normalize(out)
    }

    private fun alignedCrop(src: Bitmap, box: RectF, eyeL: Pair<Float, Float>?, eyeR: Pair<Float, Float>?): Bitmap {
        val cx = box.centerX()
        val cy = box.centerY()
        val side = max(box.width(), box.height()) * 1.2f // etwas Rand wie beim Training
        val angle = if (eyeL != null && eyeR != null) {
            Math.toDegrees(atan2((eyeR.second - eyeL.second).toDouble(), (eyeR.first - eyeL.first).toDouble())).toFloat()
        } else 0f
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val m = Matrix().apply {
            postTranslate(-cx, -cy)
            postRotate(-angle)
            postScale(SIZE / side, SIZE / side)
            postTranslate(SIZE / 2f, SIZE / 2f)
        }
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    override fun close() = session.close()

    companion object {
        const val SIZE = 112
        const val DIM = 128
    }
}

/**
 * Gesichter pro Bild (auch "keine Gesichter" wird gespeichert, damit nicht neu gesucht wird).
 * Format: [id: Long][size: Long][n: Byte] + n × ([4 × Half Box][128 × Half]); letzter gewinnt.
 */
class FaceStore(context: Context) {
    private val file = File(context.filesDir, "faces_v1.bin")
    private var out: DataOutputStream? = null

    @SuppressLint("HalfFloat")
    fun loadAll(): HashMap<String, List<Face>> {
        val map = HashMap<String, List<Face>>()
        if (!file.exists()) return map
        DataInputStream(BufferedInputStream(file.inputStream(), 1 shl 16)).use { input ->
            try {
                while (true) {
                    val id = input.readLong()
                    val size = input.readLong()
                    val n = input.readUnsignedByte()
                    val faces = List(n) {
                        val b = FloatArray(4) { Half.toFloat(input.readShort()) }
                        val e = FloatArray(FaceModel.DIM) { Half.toFloat(input.readShort()) }
                        Face(RectF(b[0], b[1], b[2], b[3]), e)
                    }
                    map["$id:$size"] = faces
                }
            } catch (_: EOFException) {
            }
        }
        return map
    }

    @SuppressLint("HalfFloat")
    @Synchronized
    fun append(item: MediaItem, faces: List<Face>) {
        val o = out ?: DataOutputStream(BufferedOutputStream(FileOutputStream(file, true), 1 shl 16)).also { out = it }
        o.writeLong(item.id)
        o.writeLong(item.sizeBytes)
        val list = faces.take(MAX_FACES)
        o.writeByte(list.size)
        for (f in list) {
            for (v in floatArrayOf(f.box.left, f.box.top, f.box.right, f.box.bottom)) o.writeShort(Half.toHalf(v).toInt())
            for (v in f.embedding) o.writeShort(Half.toHalf(v).toInt())
        }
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
        const val MAX_FACES = 12
    }
}

/** Eine Person, die du benannt hast (aus Gesichtern der Galerie oder einem Kontaktbild). */
data class Person(
    val id: String,
    val name: String,
    val protect: Boolean,
    /** Mehrere Beispiel-Fingerabdrücke = zuverlässigere Erkennung. */
    val embeddings: List<FloatArray>,
    /** Für das Avatar-Bild: Bild-URI + Gesichtsbox (relativ). */
    val coverUri: String?,
    val coverBox: RectF?,
    /** Aus welchem Kontakt die Person stammt (verhindert doppeltes Hinzufügen). */
    val contactId: Long? = null,
) {
    /** Höchste Ähnlichkeit dieses Gesichts mit der Person. */
    fun similarity(face: FloatArray): Float = embeddings.maxOfOrNull { Vec.dot(it, face) } ?: 0f
}

/** Personen als JSON in den App-Dateien – bleibt auf dem Handy. */
class PersonStore(context: Context) {
    private val file = File(context.filesDir, "persons_v1.json")

    fun load(): List<Person> {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val embs = o.getJSONArray("embeddings")
            val box = o.optJSONArray("coverBox")
            Person(
                id = o.getString("id"),
                name = o.getString("name"),
                protect = o.optBoolean("protect", true),
                embeddings = List(embs.length()) { j ->
                    val e = embs.getJSONArray(j)
                    FloatArray(e.length()) { k -> e.getDouble(k).toFloat() }
                },
                coverUri = o.optString("coverUri").ifEmpty { null },
                coverBox = box?.let { RectF(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat(), it.getDouble(3).toFloat()) },
                contactId = if (o.has("contactId")) o.getLong("contactId") else null,
            )
        }
    }

    fun save(persons: List<Person>) {
        val arr = JSONArray()
        for (p in persons) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("protect", p.protect)
                    .put("embeddings", JSONArray().apply { p.embeddings.forEach { e -> put(JSONArray().apply { e.forEach { put(it.toDouble()) } }) } })
                    .put("coverUri", p.coverUri ?: "")
                    .apply { p.contactId?.let { put("contactId", it) } }
                    .apply {
                        p.coverBox?.let { b -> put("coverBox", JSONArray(listOf(b.left, b.top, b.right, b.bottom).map { it.toDouble() })) }
                    },
            )
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }

    companion object {
        /** Ab hier gilt ein Gesicht als diese Person (einstellbar in den Einstellungen). */
        const val DEFAULT_THRESHOLD = 0.45f
        /** Höchstens so viele Beispiel-Fingerabdrücke pro Person speichern. */
        const val MAX_EMBEDDINGS = 40
    }
}
