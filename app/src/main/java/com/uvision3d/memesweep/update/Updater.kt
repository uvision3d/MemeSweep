package com.uvision3d.memesweep.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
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
 * 3. per PackageInstaller installieren – Android fragt einmal "Aktualisieren?"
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

    /** Übergibt die APK an den System-Installer. Die Bestätigung läuft über [InstallResultReceiver]. */
    fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Immer mit Bestätigungsdialog: Eine *stille* Selbst-Aktualisierung (USER_ACTION_NOT_REQUIRED)
            // brechen manche Hersteller-ROMs mit INSTALL_FAILED_ABORTED ab – sobald die App ihr eigener
            // "Installer" ist (also ab dem zweiten Update übers Update-Menü). Das war der Bug in ≤ 0.7.0.
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("memesweep.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val callback = PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(context, InstallResultReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(callback.intentSender)
        }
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

/** Empfängt das Ergebnis vom System-Installer und zeigt bei Bedarf den Bestätigungs-Dialog. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.clearLastError(context)
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // Meist: Bestätigungsdialog mit "Abbrechen" geschlossen – kann aber auch vom System kommen.
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Updater.saveLastError(
                    context,
                    "Abgebrochen" + (msg?.let { ": $it" } ?: "") + " – tippe nochmal auf „Jetzt updaten“.",
                )
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Fehler $status"
                Updater.saveLastError(context, msg)
                Toast.makeText(context, "Update fehlgeschlagen – Details in der Update-Karte", Toast.LENGTH_LONG).show()
            }
        }
    }
}
