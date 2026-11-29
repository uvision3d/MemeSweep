package com.uvision3d.memesweep.data

import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Group(val title: String) {
    CLEANUP("🧹 Aufräumen"),
    CONTENT("🔍 Nach Inhalt"),
}

enum class Category(val title: String, val subtitle: String, val emoji: String, val group: Group) {
    MEME("Memes", "Von der KI erkannt – vorausgewählt mit Text & hoher Sicherheit", "😂", Group.CLEANUP),
    SCREENSHOT("Screenshots", "Bildschirmfotos – alles über 7 Tage ist vorausgewählt", "📱", Group.CLEANUP),
    MESSENGER("Messenger", "WhatsApp, Telegram, Insta & Co. – nichts vorausgewählt", "💬", Group.CLEANUP),
    DOWNLOADS("Downloads", "Aus Browser oder Apps gespeichert – nichts vorausgewählt", "⬇️", Group.CLEANUP),

    PEOPLE("Personen", "Fotos mit Menschen", "👤", Group.CONTENT),
    NATURE("Natur", "Landschaft, Pflanzen, Meer, Sonnenuntergänge", "🌳", Group.CONTENT),
    FOOD("Essen & Trinken", "Mahlzeiten, Drinks, Kuchen", "🍔", Group.CONTENT),
    CARS("Autos & Fahrzeuge", "Autos, Motorräder, LKW", "🚗", Group.CONTENT),
    ANIMALS("Tiere", "Haustiere & andere Tiere", "🐾", Group.CONTENT),
    DOCUMENTS("Dokumente & Zettel", "Abfotografierte Briefe, Belege, Notizen, Schilder", "📄", Group.CONTENT),
    SCREENS("Abfotografierte Bildschirme", "Fotos von Monitor, TV oder Handy-Display", "🖥️", Group.CONTENT),
    ACCIDENTAL("Fehlfotos", "Unscharf, verwackelt, zu dunkel, Hosentasche", "🫣", Group.CONTENT),
    OTHER("Sonstiges", "Alles andere: Gebäude, Räume, Gegenstände …", "📦", Group.CONTENT),
}

data class Candidate(
    val item: MediaItem,
    val category: Category,
    val reasons: List<String>,
    /** Gesetzt, wenn das Bild wichtig aussieht (z. B. QR-Code) – wird nie vorausgewählt. */
    val importantReason: String? = null,
    /** Meme-Wahrscheinlichkeit 0..1 (Zero-Shot, ggf. mit deinem Training gemischt). */
    val memeScore: Float? = null,
    val preselect: Boolean,
)

/**
 * Auswahl-Schlüssel: Bild + Kategorie. Ein Bild kann in zwei Kategorien stehen (z. B. Screenshots
 * und Sonstiges) – angehakt ist es nur dort, wo du es auswählst.
 */
val Candidate.selKey: Long get() = item.id * 16 + category.ordinal

fun selKeyItemId(key: Long): Long = key / 16

/** Pixelgröße des Displays (kurze/lange Seite), für den Screenshot-Check. */
data class ScreenSize(val shortSide: Int, val longSide: Int)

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
    )

    private val CONTENT_CLASSES = mapOf(
        "people" to Category.PEOPLE,
        "nature" to Category.NATURE,
        "food" to Category.FOOD,
        "cars" to Category.CARS,
        "animals" to Category.ANIMALS,
        "documents" to Category.DOCUMENTS,
        "screens" to Category.SCREENS,
        "accidental" to Category.ACCIDENTAL,
        "other" to Category.OTHER,
    )

    private fun path(item: MediaItem) = (item.relativePath + "/" + item.bucket).lowercase()

    fun isCameraPhoto(item: MediaItem) = path(item).contains("dcim/camera")

    /** Bilder, die analysiert werden (auch Kamerafotos – für die Inhalts-Kategorien). */
    fun inPool(item: MediaItem, kept: Set<Long>) = item.id !in kept && !item.isFavorite

    /** Aufräum-Kategorie (Meme/Screenshot/Messenger/Downloads), oder null = behalten. */
    fun classify(
        item: MediaItem,
        analysis: Analysis?,
        memeScore: Float?,
        tuning: Tuning,
        screen: ScreenSize,
        nowMs: Long,
    ): Candidate? {
        if (item.isFavorite || isCameraPhoto(item)) return null

        val path = path(item)
        val name = item.name.lowercase()
        val recent = nowMs - item.timestampMs < RECENT_MS
        val important = analysis?.importantReason

        fun build(category: Category, reasons: MutableList<String>, preselect: Boolean): Candidate {
            if (important != null) reasons += "🛡️ $important"
            return Candidate(
                item, category, reasons,
                importantReason = important,
                memeScore = memeScore,
                preselect = preselect && important == null,
            )
        }

        // --- Meme (KI + Training + Texterkennung) ---
        if (memeScore != null && memeScore >= tuning.memeShow) {
            val reasons = mutableListOf("KI: ${(memeScore * 100).roundToInt()} % Meme")
            val chars = analysis?.textChars
            val hasText = chars != null && chars >= tuning.minTextChars
            reasons += if (hasText) "Text erkannt" else "zu wenig Text → nicht vorausgewählt"
            source(path)?.let { reasons += "aus $it" }
            return build(Category.MEME, reasons, preselect = memeScore >= tuning.memePreselect && hasText)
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

    /** Inhalts-Kategorie (Personen/Natur/Essen/Autos/Sonstiges) aus den Zero-Shot-Wahrscheinlichkeiten. */
    fun content(item: MediaItem, probs: FloatArray, classes: List<String>, memeScore: Float?): Candidate {
        val best = probs.indices.maxBy { probs[it] }
        val category = CONTENT_CLASSES[classes[best]] ?: Category.OTHER
        val reasons = mutableListOf("KI: ${(probs[best] * 100).roundToInt()} % ${category.title}")
        if (isCameraPhoto(item)) reasons += "Kamerafoto"
        return Candidate(item, category, reasons, memeScore = memeScore, preselect = false)
    }

    private fun source(path: String): String? = when {
        path.contains("screenshot") -> "Screenshots"
        path.contains("download") -> "Downloads"
        else -> MESSENGER_HINTS.entries.firstOrNull { path.contains(it.key) }?.value
    }
}
