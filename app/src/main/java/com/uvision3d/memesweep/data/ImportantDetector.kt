package com.uvision3d.memesweep.data

import android.content.Context
import android.util.Size
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.tasks.await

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

    suspend fun check(item: MediaItem): String? {
        val bitmap = try {
            context.contentResolver.loadThumbnail(item.uri, Size(1024, 1024), null)
        } catch (e: Exception) {
            return null
        }
        return try {
            val codes = scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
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

    override fun close() = scanner.close()
}
