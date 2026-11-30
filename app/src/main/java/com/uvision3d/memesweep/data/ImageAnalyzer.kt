package com.uvision3d.memesweep.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max

/** Ergebnis der Bildanalyse. */
data class Analysis(
    /** Gesetzt, wenn das Bild wichtig aussieht (z. B. QR-Code) – wird nie vorausgewählt. */
    val importantReason: String?,
    /** Zero-Shot-Meme-Wahrscheinlichkeit 0..1 beim Scan; null wenn das Bild nicht lesbar war. */
    val memeScore: Float?,
    /** Anzahl erkannter Buchstaben/Ziffern (nur bei Meme-Verdacht geprüft, sonst null). */
    val textChars: Int? = null,
)

/**
 * Lädt jedes Bild genau einmal (verkleinert, Software-Bitmap) und berechnet:
 * 1. QR-/Barcodes (Tickets, Bordkarten, Überweisungs-QR) mit ML Kit
 * 2. den MobileCLIP-Fingerabdruck (für Meme-, Inhalts-Erkennung und Training)
 * 3. bei Meme-Verdacht (nicht bei Kamerafotos) die Textmenge per ML-Kit-OCR
 * Alles offline.
 */
class ImageAnalyzer(private val context: Context) : AutoCloseable {

    /** [faces]: null = Gesichtssuche fehlgeschlagen (nicht speichern), leer = keine Gesichter. */
    class Result(val analysis: Analysis, val embedding: FloatArray?, val faces: List<Face>? = null)

    private val clip = ClipModel(context)
    private val memeZeroShot = ZeroShot(context, "meme_prompts")

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_AZTEC,
                Barcode.FORMAT_PDF417,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_CODE_128,
            )
            .build()
    )

    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val faceFinder = FaceFinder(context)

    suspend fun analyze(item: MediaItem): Result {
        val bitmap = decode(item) ?: return Result(Analysis(null, null), null, emptyList())
        return try {
            val important = barcodeReason(bitmap)
            val embedding = try {
                clip.embed(bitmap)
            } catch (e: Exception) {
                null
            }
            val score = embedding?.let { memeZeroShot.classProbs(it)[0] }
            // Texterkennung bei Meme-Verdacht: Fotos von Leuten mit lustigem Gesicht sehen für die
            // KI wie Memes aus, haben aber (fast) nie Text drauf. Großzügige Schwelle (0,3), damit
            // auch nach Training/Feinjustierung für fast alle Kandidaten die Textmenge bekannt ist.
            val text = if (score != null && score >= OCR_FROM && !Classifier.isCameraPhoto(item)) {
                textChars(bitmap)
            } else {
                null
            }
            Result(Analysis(important, score, text), embedding, faceFinder.find(bitmap))
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun textChars(bitmap: Bitmap): Int? = try {
        withTimeoutOrNull(TIMEOUT_MS) {
            textRecognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        }?.text?.count { it.isLetterOrDigit() }
    } catch (e: Exception) {
        null
    }

    private suspend fun barcodeReason(bitmap: Bitmap): String? = try {
        val codes = withTimeoutOrNull(TIMEOUT_MS) {
            scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
        }
        when {
            codes.isNullOrEmpty() -> null
            codes.any { it.format == Barcode.FORMAT_AZTEC || it.format == Barcode.FORMAT_PDF417 } ->
                "Ticket-/Bordkarten-Code"
            codes.any { it.format == Barcode.FORMAT_QR_CODE } -> "QR-Code"
            else -> "Barcode"
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Dekodiert das Bild verkleinert (längste Seite ≤ 1280 px) als Software-Bitmap.
     * Hardware-Bitmaps (Standard bei ImageDecoder) kann ML Kit nicht effizient lesen.
     */
    private fun decode(item: MediaItem): Bitmap? = try {
        val source = ImageDecoder.createSource(context.contentResolver, item.uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
    } catch (e: Exception) {
        null
    }

    override fun close() {
        scanner.close()
        textRecognizer.close()
        faceFinder.close()
        clip.close()
    }

    private companion object {
        const val MAX_SIDE = 1280
        const val OCR_FROM = 0.3f
        const val TIMEOUT_MS = 5_000L
    }
}
