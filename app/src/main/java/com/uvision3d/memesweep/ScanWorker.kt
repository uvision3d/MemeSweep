package com.uvision3d.memesweep

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.uvision3d.memesweep.data.CheckCache
import com.uvision3d.memesweep.data.Classifier
import com.uvision3d.memesweep.data.EmbeddingStore
import com.uvision3d.memesweep.data.FaceStore
import com.uvision3d.memesweep.data.ImageAnalyzer
import com.uvision3d.memesweep.data.MediaScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Analysiert alle Bilder (QR-Schutz + Meme-KI + Text) als Vordergrund-Job mit Benachrichtigung.
 * Läuft weiter, wenn die App geschlossen oder der Bildschirm aus ist.
 * Ergebnisse landen im [CheckCache]; die App sortiert danach nur noch ein (geht in Sekunden).
 */
class ScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = coroutineScope {
        setForeground(foregroundInfo(0, 0))
        report("Bilder werden eingelesen…", 0, 0)

        val all = MediaScanner(applicationContext).queryAll()
        val cache = CheckCache(applicationContext)
        val embeddings = EmbeddingStore(applicationContext)
        val known = embeddings.loadAll().keys
        val faceStore = FaceStore(applicationContext)
        val knownFaces = faceStore.loadAll().keys
        // Neu analysieren: was noch nie gescannt wurde oder noch keinen Fingerabdruck hat (≤ v0.3).
        val todo = all.filter {
            // ≤ v0.11: noch ohne Gesichter → einmalig nachanalysieren.
            Classifier.inPool(it) && (
                cache.get(it) == null || EmbeddingStore.key(it) !in known || EmbeddingStore.key(it) !in knownFaces
            )
        }

        if (todo.isNotEmpty()) {
            report("KI lädt…", 0, todo.size)
            val done = AtomicInteger(0)
            val reportLock = Mutex()
            var lastReport = 0L
            ImageAnalyzer(applicationContext).use { analyzer ->
                val permits = Semaphore(PARALLEL)
                todo.map { item ->
                    async(Dispatchers.IO) {
                        // Begrenzt Laden + Analyse auf PARALLEL Bilder gleichzeitig (sonst Speicher voll).
                        val result = permits.withPermit { analyzer.analyze(item) }
                        cache.put(item, result.analysis)
                        result.embedding?.let { embeddings.append(item, it) }
                        // Auch "keine/fehlgeschlagen" speichern, sonst würde jeder Scan es erneut versuchen.
                        faceStore.append(item, result.faces ?: emptyList())
                        val n = done.incrementAndGet()
                        if (n % 500 == 0) {
                            cache.save()
                            embeddings.flush()
                            faceStore.flush()
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 700 || n == todo.size) {
                            reportLock.withLock {
                                lastReport = now
                                report(PHASE, n, todo.size)
                            }
                        }
                    }
                }.awaitAll()
            }
            cache.save()
        }
        embeddings.close()
        faceStore.close()
        Result.success(workDataOf(KEY_TOTAL to all.size))
    }

    private suspend fun report(phase: String, done: Int, total: Int) {
        setProgress(workDataOf(KEY_PHASE to phase, KEY_DONE to done, KEY_TOTAL to total))
        if (total > 0) setForeground(foregroundInfo(done, total))
    }

    private fun foregroundInfo(done: Int, total: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Galerie-Scan", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("MemeSweep scannt deine Galerie 🧹")
            .setContentText(if (total > 0) "$done / $total Bilder" else "Wird vorbereitet…")
            .setProgress(total, done, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 35) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        return ForegroundInfo(NOTIFICATION_ID, notification, type)
    }

    companion object {
        const val UNIQUE_NAME = "gallery-scan"
        const val KEY_PHASE = "phase"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        private const val PHASE = "KI analysiert deine Bilder…"
        private const val PARALLEL = 4
        private const val CHANNEL = "scan"
        private const val NOTIFICATION_ID = 42
    }
}
