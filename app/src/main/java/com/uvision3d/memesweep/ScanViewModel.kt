package com.uvision3d.memesweep

import android.app.Application
import android.content.IntentSender
import android.provider.MediaStore
import android.view.WindowManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.CheckCache
import com.uvision3d.memesweep.data.Classifier
import com.uvision3d.memesweep.data.ExclusionStore
import com.uvision3d.memesweep.data.KeepStore
import com.uvision3d.memesweep.data.MediaItem
import com.uvision3d.memesweep.data.MediaScanner
import com.uvision3d.memesweep.data.ScreenSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val phase: String, val done: Int, val total: Int) : ScanState
    data class Done(val totalImages: Int) : ScanState
}

/** Ein Ordner der Galerie, für die Ausschluss-Liste. */
data class Folder(val path: String, val count: Int, val excluded: Boolean)

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = MediaScanner(app)
    private val keepStore = KeepStore(app)
    private val exclusions = ExclusionStore(app)
    private val workManager = WorkManager.getInstance(app)

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _candidates = MutableStateFlow<List<Candidate>>(emptyList())
    val candidates: StateFlow<List<Candidate>> = _candidates.asStateFlow()

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected.asStateFlow()

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    /** Nächste System-Bestätigung (Papierkorb-Request), die die Activity starten soll. */
    private val _pendingRequest = MutableStateFlow<IntentSender?>(null)
    val pendingRequest: StateFlow<IntentSender?> = _pendingRequest.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val deleteQueue = ArrayDeque<List<Long>>()
    private var currentChunk: List<Long> = emptyList()
    private var trashedThisRun = 0
    private var loadedForWork: UUID? = null
    private var allItems: List<MediaItem> = emptyList()

    init {
        // Hintergrund-Scan beobachten (läuft auch weiter, wenn die App zu ist).
        viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(ScanWorker.UNIQUE_NAME).collect { infos ->
                val info = infos.firstOrNull() ?: return@collect
                when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> _scanState.value =
                        ScanState.Scanning("Scan startet gleich…", 0, 0)
                    WorkInfo.State.RUNNING -> {
                        val p = info.progress
                        _scanState.value = ScanState.Scanning(
                            p.getString(ScanWorker.KEY_PHASE) ?: "Scan läuft…",
                            p.getInt(ScanWorker.KEY_DONE, 0),
                            p.getInt(ScanWorker.KEY_TOTAL, 0),
                        )
                    }
                    WorkInfo.State.SUCCEEDED -> if (loadedForWork != info.id) {
                        loadedForWork = info.id
                        rebuild(resetSelection = true)
                    }
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                        _message.value = "Scan abgebrochen – tippe auf ↻ zum Neustarten"
                        rebuild(resetSelection = true)
                    }
                }
            }
        }
        scan()
    }

    fun keptCount(): Int = keepStore.count()

    /** Startet den (inkrementellen) Hintergrund-Scan. Bereits analysierte Bilder kommen aus dem Cache. */
    fun scan() {
        val request = OneTimeWorkRequestBuilder<ScanWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork(ScanWorker.UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /** Sortiert alle Bilder anhand der Cache-Ergebnisse in Kategorien (keine KI, dauert Sekunden). */
    private fun rebuild(resetSelection: Boolean) {
        viewModelScope.launch {
            val previousSelection = _selected.value
            val result = withContext(Dispatchers.IO) {
                val all = scanner.queryAll()
                val kept = keepStore.keptIds()
                val excluded = exclusions.folders()
                val cache = CheckCache(getApplication())
                val screen = screenSize()
                val now = System.currentTimeMillis()
                val list = all
                    .filter { Classifier.inPool(it, kept) && !exclusions.isExcluded(it, excluded) }
                    .mapNotNull { Classifier.classify(it, cache.get(it), screen, now) }
                    .sortedByDescending { if (it.category == Category.MEME) it.memeScore ?: 0f else 0f }
                all to list
            }
            allItems = result.first
            _candidates.value = result.second
            val ids = result.second.map { it.item.id }.toSet()
            _selected.value = if (resetSelection) {
                result.second.filter { it.preselect }.map { it.item.id }.toSet()
            } else {
                previousSelection intersect ids
            }
            updateFolders()
            _scanState.value = ScanState.Done(result.first.size)
        }
    }

    // ---------- Auswahl ----------

    fun toggle(id: Long) = _selected.update { if (id in it) it - id else it + id }

    fun selectAll(category: Category, select: Boolean) {
        val ids = _candidates.value.filter { it.category == category }.map { it.item.id }
        _selected.update { if (select) it + ids else it - ids.toSet() }
    }

    fun selectedIn(category: Category): List<Long> {
        val sel = _selected.value
        return _candidates.value.filter { it.category == category && it.item.id in sel }.map { it.item.id }
    }

    // ---------- Behalten ----------

    /** Ausgewählte Bilder einer Kategorie merken und aus der Liste nehmen. */
    fun keepSelected(category: Category) = keep(selectedIn(category))

    fun keep(ids: List<Long>) {
        if (ids.isEmpty()) return
        keepStore.keep(ids)
        removeFromList(ids.toSet())
        _message.value = if (ids.size == 1) {
            "Wird nie wieder vorgeschlagen 🤝"
        } else {
            "${ids.size} Bilder werden nie wieder vorgeschlagen 🤝"
        }
    }

    fun resetKept() {
        keepStore.reset()
        _message.value = "Behalten-Liste geleert – wird neu gescannt"
        scan()
    }

    // ---------- Ordner ausschließen ----------

    fun setFolderExcluded(path: String, excluded: Boolean) {
        exclusions.set(path, excluded)
        if (excluded) {
            removeFromList(_candidates.value.filter { exclusions.isExcluded(it.item) }.map { it.item.id }.toSet())
            updateFolders()
        } else {
            rebuild(resetSelection = false)
        }
    }

    fun excludeFolderOf(candidate: Candidate) {
        setFolderExcluded(candidate.item.relativePath, true)
        _message.value = "Ordner „${candidate.item.relativePath.trimEnd('/')}“ wird ignoriert 📁"
    }

    private fun updateFolders() {
        val excluded = exclusions.folders()
        _folders.value = allItems
            .filter { !Classifier.isCameraPhoto(it) && it.relativePath.isNotEmpty() }
            .groupingBy { it.relativePath }
            .eachCount()
            .map { (path, count) -> Folder(path, count, excluded.any { path.startsWith(it, ignoreCase = true) }) }
            .sortedWith(compareByDescending<Folder> { it.excluded }.thenByDescending { it.count })
    }

    // ---------- Löschen ----------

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
    }
}
