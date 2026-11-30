package com.uvision3d.memesweep.data

import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Group(val title: String) {
    SOURCE("📂 Herkunft"),
    DUPES("👯 Doppelt & Serien"),
    STORAGE("💾 Speicherfresser"),
    CONTENT("🔍 Inhalt"),
}

/**
 * Eine Kategorie ist *eine mögliche Sorte* unnützer Bilder. Welche davon für dich wirklich
 * unnütz sind, hakst du an – die App berechnet daraus (plus dein Training) den Unnütz-Score.
 *
 * @param protect Schutz-Kategorie: Bilder darin werden nirgends vorausgewählt (Ausweise, Kinder).
 */
enum class Category(
    val title: String,
    val subtitle: String,
    val emoji: String,
    val group: Group,
    val protect: Boolean = false,
) {
    SCREENSHOT("Screenshots", "Bildschirmfotos – ältere zählen als unnützer", "📱", Group.SOURCE),
    MESSENGER("Messenger", "WhatsApp, Telegram, Insta & Co.", "💬", Group.SOURCE),
    DOWNLOADS("Downloads", "Aus Browser oder Apps gespeichert", "⬇️", Group.SOURCE),

    DUPLICATES("Doppelte & fast gleiche", "⭐ = bestes der Gruppe bleibt, Kopien gelten als unnütz", "👯", Group.DUPES),
    FORWARDED("Mehrfach weitergeleitet", "Dasselbe Bild in mehreren Chats", "🔁", Group.DUPES),
    BURST("Serienbilder", "Viele Kamerafotos in wenigen Sekunden – ⭐ = schärfstes", "📸", Group.DUPES),
    SCREENSHOT_SERIES("Screenshot-Serien", "Mehrere Screenshots kurz hintereinander", "🧩", Group.DUPES),

    LARGE("Große Dateien", "Ab 6 MB", "🐘", Group.STORAGE),
    OLD_DOWNLOADS("Alte Downloads", "Downloads älter als 6 Monate", "🕰️", Group.STORAGE),

    MEME("Memes", "Von der KI erkannt; ohne Text gelten sie als weniger sicher", "😂", Group.CONTENT),
    ACCIDENTAL("Fehlfotos", "Unscharf, verwackelt, zu dunkel, Hosentasche", "🫣", Group.CONTENT),
    PEOPLE("Personen", "Fotos mit Menschen", "👤", Group.CONTENT),
    KIDS("Kinder", "Geschützt – wird nie vorausgewählt", "👶", Group.CONTENT, protect = true),
    NATURE("Natur", "Landschaft, Pflanzen, Meer", "🌳", Group.CONTENT),
    SKY("Himmel & Sonnenuntergänge", "Die 50 fast gleichen Sonnenuntergänge", "🌅", Group.CONTENT),
    FOOD("Essen & Trinken", "Mahlzeiten, Drinks, Kuchen", "🍔", Group.CONTENT),
    CARS("Autos & Fahrzeuge", "Autos, Motorräder, LKW", "🚗", Group.CONTENT),
    ANIMALS("Tiere", "Haustiere & andere Tiere", "🐾", Group.CONTENT),
    DOCUMENTS("Dokumente & Zettel", "Abfotografierte Briefe, Notizen, Schilder", "📄", Group.CONTENT),
    RECEIPTS("Belege & Kassenzettel", "Oft nur kurz wichtig", "🧾", Group.CONTENT),
    IDS("Ausweise & Karten", "Geschützt – wird nie vorausgewählt", "🪪", Group.CONTENT, protect = true),
    SCREENS("Abfotografierte Bildschirme", "Fotos von Monitor, TV oder Handy-Display", "🖥️", Group.CONTENT),
    GAMING("Gaming", "Spielstände, Controller, Games auf dem TV", "🎮", Group.CONTENT),
    SHOPPING("Produkte & Shopping", "Fotos im Laden, Preisschilder, „soll ich das kaufen?“", "🛒", Group.CONTENT),
    REMINDERS("Merkfotos", "Parkplatz, Zählerstand, Regalnummer, Öffnungszeiten", "🅿️", Group.CONTENT),
    GYM("Gym & Körper", "Gym-Selfies, Training, Fortschrittsfotos", "🏋️", Group.CONTENT),
    OUTFITS("Outfits & Mode", "Outfit-Checks, Schuhe, Umkleide", "💄", Group.CONTENT),
    PARTY("Party & Nachtleben", "Club, Konzert, dunkle Partyfotos", "🎉", Group.CONTENT),
    DRAWINGS("Zeichnungen & Cartoons", "Sticker, Cliparts, KI-Bilder", "🎨", Group.CONTENT),
    WALLPAPERS("Hintergrundbilder", "Wallpaper & Ästhetik-Bilder", "🖼️", Group.CONTENT),
    HOME("Wohnung & Möbel", "Möbel, Räume, Kleinanzeigen-Fotos", "🏠", Group.CONTENT),
    OTHER("Sonstiges", "Alles andere: Straßen, Gebäude, Gegenstände …", "📦", Group.CONTENT),
}

/**
 * Ein Bild in einer Kategorie (oder in der Unnütz-Liste).
 * @param score Wie sicher es in diese Kategorie gehört bzw. – in der Unnütz-Liste – wie unnütz es ist (0..1).
 * @param importantReason Schutz-Grund (QR-Code, Ausweis, Kind): wird nie vorausgewählt.
 * @param preselect Nur in der Unnütz-Liste genutzt.
 */
data class Candidate(
    val item: MediaItem,
    val category: Category,
    val reasons: List<String>,
    val importantReason: String? = null,
    val score: Float? = null,
    val preselect: Boolean = false,
    /** Von dir behalten (Button "Behalten" oder im Training nach rechts gewischt). */
    val kept: Boolean = false,
)

/**
 * Auswahl-Schlüssel: Bild + Kategorie. Ein Bild kann in mehreren Kategorien stehen –
 * angehakt ist es nur dort, wo du es auswählst.
 */
val Candidate.selKey: Long get() = item.id * 64 + category.ordinal

fun selKeyItemId(key: Long): Long = key / 64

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

    /** Zero-Shot-Klassen aus assets/content_prompts.json → Kategorie. */
    private val CONTENT_CLASSES = mapOf(
        "people" to Category.PEOPLE,
        "kids" to Category.KIDS,
        "nature" to Category.NATURE,
        "sky" to Category.SKY,
        "food" to Category.FOOD,
        "cars" to Category.CARS,
        "animals" to Category.ANIMALS,
        "documents" to Category.DOCUMENTS,
        "receipts" to Category.RECEIPTS,
        "ids" to Category.IDS,
        "screens" to Category.SCREENS,
        "gaming" to Category.GAMING,
        "accidental" to Category.ACCIDENTAL,
        "shopping" to Category.SHOPPING,
        "reminders" to Category.REMINDERS,
        "gym" to Category.GYM,
        "outfits" to Category.OUTFITS,
        "party" to Category.PARTY,
        "drawings" to Category.DRAWINGS,
        "wallpapers" to Category.WALLPAPERS,
        "home" to Category.HOME,
        "other" to Category.OTHER,
    )

    private fun path(item: MediaItem) = (item.relativePath + "/" + item.bucket).lowercase()

    fun isCameraPhoto(item: MediaItem) = path(item).contains("dcim/camera")

    fun isMessenger(item: MediaItem) = path(item).let { p -> MESSENGER_HINTS.keys.any { p.contains(it) } }

    fun isDownload(item: MediaItem) = path(item).contains("download")

    fun isRecent(item: MediaItem, nowMs: Long) = nowMs - item.timestampMs < RECENT_MS

    /**
     * Bilder, die analysiert und bewertet werden: alles außer Favoriten.
     * Behaltene Bilder sind dabei – sie werden nur nicht vorgeschlagen (außer du blendest sie ein).
     */
    fun inPool(item: MediaItem) = !item.isFavorite

    /**
     * Alle Kategorien, in die ein Bild gehört (ohne Duplikat-/Serien-Gruppen – die kommen aus [Groups]).
     * Der score jeder Zugehörigkeit ist ihre "Unnütz-Sicherheit", falls du die Kategorie anhakst.
     */
    fun memberships(
        item: MediaItem,
        analysis: Analysis?,
        memeScore: Float?,
        contentProbs: FloatArray?,
        contentClasses: List<String>,
        tuning: Tuning,
        screen: ScreenSize,
        nowMs: Long,
    ): List<Candidate> {
        val out = ArrayList<Candidate>(3)
        val path = path(item)
        val camera = isCameraPhoto(item)
        val recent = isRecent(item, nowMs)

        // 😂 Meme (nie bei Kamerafotos)
        var isMeme = false
        if (!camera && memeScore != null && memeScore >= tuning.memeShow) {
            val chars = analysis?.textChars
            val hasText = chars != null && chars >= tuning.minTextChars
            val reasons = mutableListOf("KI: ${pct(memeScore)} Meme")
            reasons += if (hasText) "Text erkannt" else "kaum Text → unsicherer"
            source(path)?.let { reasons += "aus $it" }
            out += Candidate(item, Category.MEME, reasons, score = if (hasText) memeScore else min(memeScore, 0.6f))
            isMeme = true
        }

        if (!camera) {
            // 📱 Screenshot
            val shotReasons = mutableListOf<String>()
            if (path.contains("screenshot")) shotReasons += "Screenshot-Ordner"
            if (item.name.lowercase().startsWith("screenshot")) shotReasons += "Dateiname"
            val s = min(item.width, item.height)
            val l = max(item.width, item.height)
            val exactScreen = s == screen.shortSide && l == screen.longSide
            val scrollCapture = item.width == screen.shortSide && item.height > screen.longSide
            if (item.mimeType == "image/png" && (exactScreen || scrollCapture)) {
                shotReasons += if (scrollCapture) "Scroll-Screenshot-Format" else "exakte Displaygröße"
            }
            if (shotReasons.isNotEmpty()) {
                shotReasons += if (recent) "neu (< 7 Tage)" else "älter als 7 Tage"
                out += Candidate(item, Category.SCREENSHOT, shotReasons, score = if (recent) 0.4f else 0.85f)
            }

            // 💬 Messenger
            MESSENGER_HINTS.entries.firstOrNull { path.contains(it.key) }?.let { hit ->
                val reasons = mutableListOf("aus ${hit.value}")
                if (!item.hasDateTaken) reasons += "keine Kamera-Daten"
                if (path.contains("/sent")) reasons += "von dir gesendet"
                out += Candidate(item, Category.MESSENGER, reasons, score = 0.5f)
            }

            // ⬇️ Downloads
            if (path.contains("download")) out += Candidate(item, Category.DOWNLOADS, listOf("Download-Ordner"), score = 0.5f)
        }

        // 🔍 Inhalt (Memes haben schon ihre eigene Kategorie)
        if (contentProbs != null && !isMeme) {
            val best = contentProbs.indices.maxBy { contentProbs[it] }
            val category = CONTENT_CLASSES[contentClasses[best]] ?: Category.OTHER
            val reasons = mutableListOf("KI: ${pct(contentProbs[best])} ${category.title}")
            if (camera) reasons += "Kamerafoto"
            out += Candidate(item, category, reasons, score = contentProbs[best])
        }
        return out
    }

    fun pct(v: Float) = "${(v * 100).roundToInt()} %"

    private fun source(path: String): String? = when {
        path.contains("screenshot") -> "Screenshots"
        path.contains("download") -> "Downloads"
        else -> MESSENGER_HINTS.entries.firstOrNull { path.contains(it.key) }?.value
    }
}
