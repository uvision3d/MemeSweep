package com.uvision3d.memesweep

import android.app.Application
import android.content.IntentSender
import android.provider.MediaStore
import android.view.WindowManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.CheckCache
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.Classifier
import com.uvision3d.memesweep.data.ImageAnalyzer
import com.uvision3d.memesweep.data.KeepStore
import com.uvision3d.memesweep.data.MediaScanner
import com.uvision3d.memesweep.data.ScreenSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val phase: String, val done: Int, val total: Int) : ScanState
    data class Done(val totalImages: Int) : ScanState
}

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = MediaScanner(app)
    private val keepStore = KeepStore(app)

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _candidates = MutableStateFlow<List<Candidate>>(emptyList())
    val candidates: StateFlow<List<Candidate>> = _candidates.asStateFlow()

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected.asStateFlow()

    /** Nächste System-Bestätigung (Papierkorb-Request), die die Activity starten soll. */
    private val _pendingRequest = MutableStateFlow<IntentSender?>(null)
    val pendingRequest: StateFlow<IntentSender?> = _pendingRequest.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val deleteQueue = ArrayDeque<List<Long>>()
    private var currentChunk: List<Long> = emptyList()
    private var trashedThisRun = 0

    fun keptCount(): Int = keepStore.count()

    fun scan() {
        if (_scanState.value is ScanState.Scanning) return
        viewModelScope.launch {
            _scanState.value = ScanState.Scanning("Bilder werden eingelesen…", 0, 0)
            val all = withContext(Dispatchers.IO) { scanner.queryAll() }
            val kept = keepStore.keptIds()
            val screen = screenSize()
            val now = System.currentTimeMillis()

            // Alles außer Kamerafotos, Favoriten und "Behalten" wird analysiert.
            val pool = all.filter { it.id !in kept && !it.isFavorite && !Classifier.isCameraPhoto(it) }

            // Analyse (QR-Codes + Meme-KI). Die Semaphore begrenzt die *gesamte* Prüfung
            // (Bild laden + ML) auf 4 gleichzeitig – sonst werden alle Bilder auf einmal
            // dekodiert, während die KI noch rechnet, und der Speicher läuft voll.
            val cache = withContext(Dispatchers.IO) { CheckCache(getApplication()) }
            val done = AtomicInteger(0)
            val phase = "KI sucht Memes & schützt Tickets…"
            _scanState.value = ScanState.Scanning("KI wird geladen…", 0, pool.size)
            val analyzer = withContext(Dispatchers.IO) { ImageAnalyzer(getApplication()) }
            val checked = analyzer.use {
                val permits = Semaphore(PARALLEL_CHECKS)
                pool.map { item ->
                    async(Dispatchers.IO) {
                        val analysis = cache.get(item)
                            ?: permits.withPermit { analyzer.analyze(item) }.also { cache.put(item, it) }
                        val n = done.incrementAndGet()
                        _scanState.value = ScanState.Scanning(phase, n, pool.size)
                        if (n % 500 == 0) cache.save()
                        Classifier.classify(item, analysis, screen, now)
                    }
                }.awaitAll().filterNotNull()
            }
            withContext(Dispatchers.IO) { cache.save() }

            // Memes: sicherste zuerst. Rest bleibt nach Datum (neueste zuerst) sortiert.
            _candidates.value = checked.sortedByDescending {
                if (it.category == Category.MEME) it.memeScore ?: 0f else 0f
            }
            _selected.value = checked.filter { it.preselect }.map { it.item.id }.toSet()
            _scanState.value = ScanState.Done(all.size)
        }
    }

    fun toggle(id: Long) = _selected.update { if (id in it) it - id else it + id }

    fun selectAll(category: Category, select: Boolean) {
        val ids = _candidates.value.filter { it.category == category }.map { it.item.id }
        _selected.update { if (select) it + ids else it - ids.toSet() }
    }

    /** Ausgewählte Bilder einer Kategorie merken und aus der Liste nehmen. */
    fun keepSelected(category: Category) {
        val ids = selectedIn(category)
        if (ids.isEmpty()) return
        keepStore.keep(ids)
        removeFromList(ids.toSet())
        _message.value = "${ids.size} Bilder werden nie wieder vorgeschlagen 🤝"
    }

    fun resetKept() {
        keepStore.reset()
        _message.value = "Behalten-Liste geleert – scanne neu, um alles wieder zu sehen"
    }

    fun selectedIn(category: Category): List<Long> {
        val sel = _selected.value
        return _candidates.value.filter { it.category == category && it.item.id in sel }.map { it.item.id }
    }

    /** Startet das Verschieben in den Papierkorb (in Paketen, jeweils eine System-Bestätigung). */
    fun trashSelected(category: Category) {
        val ids = selectedIn(category)
        if (ids.isEmpty()) return
        deleteQueue.clear()
        trashedThisRun = 0
        ids.chunked(CHUNK_SIZE).forEach { deleteQueue.addLast(it) }
        launchNextChunk()
    }

    private fun launchNextChunk() {
        val next = deleteQueue.removeFirstOrNull()
        if (next == null) {
            if (trashedThisRun > 0) {
                _message.value = "$trashedThisRun Bilder im Papierkorb 🗑️ (30 Tage wiederherstellbar)"
            }
            return
        }
        currentChunk = next
        val byId = _candidates.value.associateBy { it.item.id }
        val uris = next.mapNotNull { byId[it]?.item?.uri }
        val request = MediaStore.createTrashRequest(getApplication<Application>().contentResolver, uris, true)
        _pendingRequest.value = request.intentSender
    }

    /** Wird von der Activity aufgerufen, sobald sie den Request gestartet hat. */
    fun requestLaunched() {
        _pendingRequest.value = null
    }

    fun onTrashResult(approved: Boolean) {
        if (approved) {
            trashedThisRun += currentChunk.size
            removeFromList(currentChunk.toSet())
            launchNextChunk()
        } else {
            deleteQueue.clear()
            _message.value = if (trashedThisRun > 0) {
                "$trashedThisRun verschoben, Rest abgebrochen"
            } else {
                "Abgebrochen – nichts gelöscht"
            }
        }
        currentChunk = emptyList()
    }

    fun messageShown() {
        _message.value = null
    }

    private fun removeFromList(ids: Set<Long>) {
        _candidates.update { list -> list.filter { it.item.id !in ids } }
        _selected.update { it - ids }
    }

    private fun screenSize(): ScreenSize {
        val wm = getApplication<Application>().getSystemService(WindowManager::class.java)
        val b = wm.maximumWindowMetrics.bounds
        return ScreenSize(min(b.width(), b.height()), max(b.width(), b.height()))
    }

    private companion object {
        const val CHUNK_SIZE = 500
        const val PARALLEL_CHECKS = 4
    }
}
