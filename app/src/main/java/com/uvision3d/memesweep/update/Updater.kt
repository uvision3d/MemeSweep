package com.uvision3d.memesweep.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
)

/**
 * Selbst-Update über GitHub-Releases (öffentliches Repo, kein Token nötig):
 * 1. neuestes Release abfragen und mit der installierten Version vergleichen
 * 2. APK-Asset herunterladen
 * 3. im normalen Android-Installer öffnen – Android fragt einmal "Aktualisieren?"
 * Gleiche Signatur + höhere versionCode → Daten bleiben erhalten.
 */
class Updater(private val context: Context) {

    fun installedVersion(): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** Neuestes Release, falls es neuer als die installierte Version ist; sonst null. */
    suspend fun checkForUpdate(): Release? = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            if (conn.responseCode == 404) return@withContext null // noch kein Release
            check(conn.responseCode == 200) { "GitHub antwortet mit ${conn.responseCode}" }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val version = json.getString("tag_name").removePrefix("v")
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?: return@withContext null
            val release = Release(
                version = version,
                notes = json.optString("body").trim(),
                apkUrl = apk.getString("browser_download_url"),
                sizeBytes = apk.optLong("size"),
            )
            if (isNewer(release.version, installedVersion())) release else null
        } finally {
            conn.disconnect()
        }
    }

    /** Lädt die APK in den Cache; [onProgress] bekommt 0..1. */
    suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "MemeSweep-${release.version}.apk")
        val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true // GitHub leitet auf den Download-Server um
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            check(conn.responseCode == 200) { "Download fehlgeschlagen (${conn.responseCode})" }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        target
    }

    /** Darf die App Updates installieren? (Einstellung "Unbekannte Apps installieren") */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Intent, der die heruntergeladene APK im normalen Android-Installer öffnet ("Aktualisieren?").
     * Muss aus der sichtbaren Activity gestartet werden – das ist der robusteste Weg: kein Start aus
     * dem Hintergrund (den One UI still blockieren kann) und keine "stille" Selbst-Aktualisierung
     * (die manche ROMs mit INSTALL_FAILED_ABORTED abbrechen).
     */
    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        private const val LATEST_URL = "https://api.github.com/repos/uvision3d/memesweep/releases/latest"
        private const val PREFS = "updater"
        private const val KEY_ERROR = "last_error"

        /** Fehler vom System-Installer merken, damit die App ihn vollständig anzeigen kann. */
        fun saveLastError(context: Context, message: String) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ERROR, message).apply()

        fun clearLastError(context: Context) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ERROR).apply()

        private const val KEY_LAUNCHED_FOR = "installer_launched_for"

        /** Merken: Installer für [version] wurde geöffnet (für die Erinnerung nach dem Update). */
        fun markInstallerLaunched(context: Context, version: String) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAUNCHED_FOR, version).apply()

        /**
         * true, wenn die App gerade über ihr eigenes Update auf [installed] aktualisiert wurde
         * (einmalig – danach zurückgesetzt).
         */
        fun takeJustUpdated(context: Context, installed: String): Boolean {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val launchedFor = prefs.getString(KEY_LAUNCHED_FOR, null) ?: return false
            if (launchedFor != installed) return false // Update noch nicht installiert
            prefs.edit().remove(KEY_LAUNCHED_FOR).apply()
            return true
        }

        /** Samsung-Geräte haben die "Automatische Sperre" (Auto Blocker), die Sideloading blockiert. */
        val isSamsung: Boolean get() = android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)

        /**
         * Öffnet die Sicherheits-Einstellungen (dort liegt bei One UI die "Automatische Sperre").
         * Eine öffentliche Direkt-Aktion für den Auto Blocker gibt es nicht – daher die allgemeine Seite.
         */
        fun openSecuritySettings(context: Context) {
            val intents = listOf(
                Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS),
                Intent(android.provider.Settings.ACTION_SETTINGS),
            )
            for (i in intents) {
                try {
                    context.startActivity(i)
                    return
                } catch (_: Exception) {
                }
            }
        }

        /** Liest und löscht den letzten Installationsfehler. */
        fun takeLastError(context: Context): String? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return prefs.getString(KEY_ERROR, null)?.also { prefs.edit().remove(KEY_ERROR).apply() }
        }

        /** "0.10.0" > "0.9.1" – Zahlen-weise vergleichen. */
        fun isNewer(candidate: String, installed: String): Boolean {
            val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val b = installed.split('.', '-').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
