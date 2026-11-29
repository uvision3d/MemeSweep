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
    /** KI-Wahrscheinlichkeit 0..1, dass es ein Meme ist; null wenn das Bild nicht lesbar war. */
    val memeScore: Float?,
    /** Anzahl erkannter Buchstaben/Ziffern (nur bei Meme-Verdacht geprüft, sonst null). */
    val textChars: Int? = null,
)

/**
 * Lädt jedes Bild genau einmal (verkleinert, Software-Bitmap) und prüft dann:
 * 1. QR-/Barcodes (Tickets, Bordkarten, Überweisungs-QR) mit ML Kit – offline
 * 2. Meme-Wahrscheinlichkeit mit MobileCLIP – offline
 */
class ImageAnalyzer(private val context: Context) : AutoCloseable {

    private val memeModel = MemeModel(context)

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

    suspend fun analyze(item: MediaItem): Analysis {
        val bitmap = decode(item) ?: return Analysis(null, null)
        return try {
            val important = barcodeReason(bitmap)
            val score = try {
                memeModel.memeScore(bitmap)
            } catch (e: Exception) {
                null
            }
            // Texterkennung nur bei Meme-Verdacht: Fotos von Leuten mit lustigem Gesicht sehen
            // für die KI wie Memes aus, haben aber (fast) nie Text drauf.
            val text = if (score != null && score >= Classifier.MEME_SHOW) textChars(bitmap) else null
            Analysis(important, score, text)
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
        memeModel.close()
    }

    private companion object {
        const val MAX_SIDE = 1280
        const val TIMEOUT_MS = 5_000L
    }
}
