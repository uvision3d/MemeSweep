package com.uvision3d.memesweep.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max

/**
 * Erkennt "wichtige" Bilder, die nie automatisch gelöscht werden sollen.
 * Phase 1: QR-/Barcodes (Tickets, Bordkarten, Impf-/Event-Codes, Überweisungs-QR).
 * Läuft komplett offline mit dem gebündelten ML-Kit-Modell.
 */
class ImportantDetector(private val context: Context) : AutoCloseable {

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

    /** Gibt den Schutz-Grund zurück, oder null wenn kein Code gefunden wurde. */
    suspend fun check(item: MediaItem): String? {
        val bitmap = decode(item) ?: return null
        return try {
            val codes = withTimeoutOrNull(TIMEOUT_MS) {
                scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
            } ?: return null
            when {
                codes.isEmpty() -> null
                codes.any { it.format == Barcode.FORMAT_AZTEC || it.format == Barcode.FORMAT_PDF417 } ->
                    "Ticket-/Bordkarten-Code"
                codes.any { it.format == Barcode.FORMAT_QR_CODE } -> "QR-Code"
                else -> "Barcode"
            }
        } catch (e: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Dekodiert das Bild verkleinert (längste Seite ≤ 1280 px) als Software-Bitmap.
     * Hardware-Bitmaps (Standard bei ImageDecoder/loadThumbnail) kann ML Kit nicht effizient lesen.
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

    override fun close() = scanner.close()

    private companion object {
        const val MAX_SIDE = 1280
        const val TIMEOUT_MS = 5_000L
    }
}
