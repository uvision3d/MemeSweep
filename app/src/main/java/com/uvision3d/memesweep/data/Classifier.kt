package com.uvision3d.memesweep.data

import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

enum class Category(val title: String, val subtitle: String, val emoji: String) {
    SCREENSHOT(
        "Screenshots",
        "Bildschirmfotos – alles über 7 Tage ist vorausgewählt",
        "📱",
    ),
    MESSENGER(
        "Messenger & Downloads",
        "WhatsApp, Telegram, Insta & Co. – hier wohnen die Memes",
        "😂",
    ),
}

data class Candidate(
    val item: MediaItem,
    val category: Category,
    val reasons: List<String>,
    /** Gesetzt, wenn das Bild wichtig aussieht (z. B. QR-Code) – wird nie vorausgewählt. */
    val importantReason: String? = null,
    val preselect: Boolean,
)

/** Pixelgröße des Displays (kurze/lange Seite), für den Screenshot-Check. */
data class ScreenSize(val shortSide: Int, val longSide: Int)

/**
 * Phase-1-Heuristiken ohne KI: Ordner, Dateiname, Auflösung, Dateityp.
 * Gibt null zurück, wenn das Bild wie ein normales Foto aussieht (= behalten).
 */
object Classifier {

    private val RECENT_MS = TimeUnit.DAYS.toMillis(7)

    private val MESSENGER_HINTS = linkedMapOf(
        "whatsapp" to "WhatsApp",
        "telegram" to "Telegram",
        "instagram" to "Instagram",
        "reddit" to "Reddit",
        "twitter" to "X/Twitter",
        "9gag" to "9GAG",
        "snapchat" to "Snapchat",
        "signal" to "Signal",
        "discord" to "Discord",
        "tiktok" to "TikTok",
        "messenger" to "Messenger",
        "pinterest" to "Pinterest",
        "download" to "Downloads",
    )

    fun classify(item: MediaItem, screen: ScreenSize, nowMs: Long): Candidate? {
        if (item.isFavorite) return null

        val path = (item.relativePath + "/" + item.bucket).lowercase()
        val name = item.name.lowercase()
        val isCameraFolder = path.contains("dcim/camera")
        val recent = nowMs - item.timestampMs < RECENT_MS

        // --- Screenshot-Check ---
        val shotReasons = mutableListOf<String>()
        if (path.contains("screenshot")) shotReasons += "Screenshot-Ordner"
        if (name.startsWith("screenshot")) shotReasons += "Dateiname"
        val s = min(item.width, item.height)
        val l = max(item.width, item.height)
        val exactScreen = s == screen.shortSide && l == screen.longSide
        val scrollCapture = item.width == screen.shortSide && item.height > screen.longSide
        if (!isCameraFolder && item.mimeType == "image/png" && (exactScreen || scrollCapture)) {
            shotReasons += if (scrollCapture) "Scroll-Screenshot-Format" else "exakte Displaygröße"
        }
        if (shotReasons.isNotEmpty() && !isCameraFolder) {
            if (recent) shotReasons += "neu (< 7 Tage)"
            return Candidate(item, Category.SCREENSHOT, shotReasons, preselect = !recent)
        }

        // --- Messenger / Downloads ---
        if (!isCameraFolder) {
            val hit = MESSENGER_HINTS.entries.firstOrNull { path.contains(it.key) }
            if (hit != null) {
                val reasons = mutableListOf("aus ${hit.value}")
                if (!item.hasDateTaken) reasons += "keine Kamera-Daten"
                if (path.contains("/sent")) reasons += "von dir gesendet"
                // Nicht vorausgewählt: hier können auch echte Fotos von Freunden sein.
                return Candidate(item, Category.MESSENGER, reasons, preselect = false)
            }
        }
        return null
    }
}
