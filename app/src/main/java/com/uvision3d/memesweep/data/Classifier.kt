package com.uvision3d.memesweep.data

import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Category(val title: String, val subtitle: String, val emoji: String) {
    MEME(
        "Memes",
        "Von der KI erkannt – ab 80 % und mit Text vorausgewählt",
        "😂",
    ),
    SCREENSHOT(
        "Screenshots",
        "Bildschirmfotos – alles über 7 Tage ist vorausgewählt",
        "📱",
    ),
    MESSENGER(
        "Messenger",
        "WhatsApp, Telegram, Insta & Co. – nichts vorausgewählt",
        "💬",
    ),
    DOWNLOADS(
        "Downloads",
        "Aus dem Browser oder anderen Apps gespeichert – nichts vorausgewählt",
        "⬇️",
    ),
}

data class Candidate(
    val item: MediaItem,
    val category: Category,
    val reasons: List<String>,
    /** Gesetzt, wenn das Bild wichtig aussieht (z. B. QR-Code) – wird nie vorausgewählt. */
    val importantReason: String? = null,
    /** KI-Wahrscheinlichkeit 0..1, dass es ein Meme ist. */
    val memeScore: Float? = null,
    val preselect: Boolean,
)

/** Pixelgröße des Displays (kurze/lange Seite), für den Screenshot-Check. */
data class ScreenSize(val shortSide: Int, val longSide: Int)

object Classifier {

    /** Ab hier landet ein Bild in "Memes". */
    const val MEME_SHOW = 0.5f
    /** Ab hier wird ein Meme vorausgewählt. */
    const val MEME_PRESELECT = 0.8f
    /** Mindestens so viele Buchstaben/Ziffern, damit ein Meme vorausgewählt wird ("FOCUS"-Shirt = 5). */
    const val MIN_TEXT_CHARS = 12

    /** Bilder, die überhaupt analysiert werden. */
    fun inPool(item: MediaItem, kept: Set<Long>) =
        item.id !in kept && !item.isFavorite && !isCameraPhoto(item)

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
    )

    private fun path(item: MediaItem) = (item.relativePath + "/" + item.bucket).lowercase()

    /** Fotos aus der Kamera werden gar nicht erst analysiert (spart Zeit, dort sind kaum Memes). */
    fun isCameraPhoto(item: MediaItem) = path(item).contains("dcim/camera")

    /** Ordnet ein Bild einer Kategorie zu, oder null = behalten. */
    fun classify(item: MediaItem, analysis: Analysis?, screen: ScreenSize, nowMs: Long): Candidate? {
        if (item.isFavorite || isCameraPhoto(item)) return null

        val path = path(item)
        val name = item.name.lowercase()
        val recent = nowMs - item.timestampMs < RECENT_MS
        val important = analysis?.importantReason
        val score = analysis?.memeScore

        fun build(category: Category, reasons: MutableList<String>, preselect: Boolean): Candidate {
            if (important != null) reasons += "🛡️ $important"
            return Candidate(
                item, category, reasons,
                importantReason = important,
                memeScore = score,
                preselect = preselect && important == null,
            )
        }

        // --- Meme (KI + Texterkennung) ---
        if (score != null && score >= MEME_SHOW) {
            val reasons = mutableListOf("KI: ${(score * 100).roundToInt()} % Meme")
            val chars = analysis?.textChars
            val hasText = chars != null && chars >= MIN_TEXT_CHARS
            reasons += if (hasText) "Text erkannt" else "kein Text → nicht vorausgewählt"
            source(path)?.let { reasons += "aus $it" }
            return build(Category.MEME, reasons, preselect = score >= MEME_PRESELECT && hasText)
        }

        // --- Screenshot ---
        val shotReasons = mutableListOf<String>()
        if (path.contains("screenshot")) shotReasons += "Screenshot-Ordner"
        if (name.startsWith("screenshot")) shotReasons += "Dateiname"
        val s = min(item.width, item.height)
        val l = max(item.width, item.height)
        val exactScreen = s == screen.shortSide && l == screen.longSide
        val scrollCapture = item.width == screen.shortSide && item.height > screen.longSide
        if (item.mimeType == "image/png" && (exactScreen || scrollCapture)) {
            shotReasons += if (scrollCapture) "Scroll-Screenshot-Format" else "exakte Displaygröße"
        }
        if (shotReasons.isNotEmpty()) {
            if (recent) shotReasons += "neu (< 7 Tage)"
            return build(Category.SCREENSHOT, shotReasons, preselect = !recent)
        }

        // --- Messenger ---
        MESSENGER_HINTS.entries.firstOrNull { path.contains(it.key) }?.let { hit ->
            val reasons = mutableListOf("aus ${hit.value}")
            if (!item.hasDateTaken) reasons += "keine Kamera-Daten"
            if (path.contains("/sent")) reasons += "von dir gesendet"
            return build(Category.MESSENGER, reasons, preselect = false)
        }

        // --- Downloads ---
        if (path.contains("download")) {
            return build(Category.DOWNLOADS, mutableListOf("Download-Ordner"), preselect = false)
        }
        return null
    }

    private fun source(path: String): String? = when {
        path.contains("screenshot") -> "Screenshots"
        path.contains("download") -> "Downloads"
        else -> MESSENGER_HINTS.entries.firstOrNull { path.contains(it.key) }?.value
    }
}
