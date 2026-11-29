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
import com.uvision3d.memesweep.data.EmbeddingStore
import com.uvision3d.memesweep.data.ExclusionStore
import com.uvision3d.memesweep.data.Groups
import com.uvision3d.memesweep.data.Vec
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import com.uvision3d.memesweep.data.JunkPrefs
import com.uvision3d.memesweep.data.KeepStore
import com.uvision3d.memesweep.data.LabelStore
import com.uvision3d.memesweep.data.MediaItem
import com.uvision3d.memesweep.data.MediaScanner
import com.uvision3d.memesweep.data.PersonalModel
import com.uvision3d.memesweep.data.ScreenSize
import com.uvision3d.memesweep.data.selKey
import com.uvision3d.memesweep.data.selKeyItemId
import com.uvision3d.memesweep.data.Tuning
import com.uvision3d.memesweep.data.TuningStore
import com.uvision3d.memesweep.data.ZeroShot
import com.uvision3d.memesweep.update.Release
import com.uvision3d.memesweep.update.Updater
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

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    /** "Unbekannte Apps installieren" muss für MemeSweep einmal erlaubt werden. */
    data class NeedsPermission(val release: Release) : UpdateState
    data class Failed(val release: Release?, val error: String) : UpdateState
}

data class TrainingStats(val positives: Int, val negatives: Int, val personalActive: Boolean)

/** Ein Ordner der Galerie, für die Ausschluss-Liste. */
data class Folder(val path: String, val count: Int, val excluded: Boolean)

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = MediaScanner(app)
    private val keepStore = KeepStore(app)
    private val exclusions = ExclusionStore(app)
    private val workManager = WorkManager.getInstance(app)
    private val labelStore = LabelStore(app)
    private val tuningStore = TuningStore(app)
    private val memeZeroShot by lazy { ZeroShot(app, "meme_prompts") }
    private val contentZeroShot by lazy { ZeroShot(app, "content_prompts") }

    private val _trainingQueue = MutableStateFlow<List<MediaItem>>(emptyList())
    /** Bilder, bei denen die KI unsicher ist – für den Trainings-Modus. */
    val trainingQueue: StateFlow<List<MediaItem>> = _trainingQueue.asStateFlow()

    private val _trainingStats = MutableStateFlow(TrainingStats(0, 0, false))
    val trainingStats: StateFlow<TrainingStats> = _trainingStats.asStateFlow()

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

    // Muss vor init stehen (Kotlin initialisiert in Text-Reihenfolge).
    private val updater = Updater(app)
    private val _update = MutableStateFlow<UpdateState>(UpdateState.None)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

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
                        _scanState.value = ScanState.Idle // rebuild() setzt danach "Done"
                        rebuild(resetSelection = true)
                    }
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                        _scanState.value = ScanState.Idle
                        _message.value = "Scan abgebrochen – tippe auf ↻ zum Neustarten"
                        rebuild(resetSelection = true)
                    }
                }
            }
        }
        scan()
        checkForUpdate(manual = false)
    }

    // ---------- Selbst-Update ----------

    fun installedVersion(): String = updater.installedVersion()

    fun checkForUpdate(manual: Boolean) {
        viewModelScope.launch {
            try {
                val release = updater.checkForUpdate()
                val lastError = Updater.takeLastError(getApplication())
                _update.value = when {
                    release != null && lastError != null -> UpdateState.Failed(release, lastError)
                    release != null -> UpdateState.Available(release)
                    else -> UpdateState.None
                }
                if (release == null && manual) {
                    _message.value = "Du hast die neueste Version (${updater.installedVersion()}) ✅"
                }
            } catch (e: Exception) {
                if (manual) _message.value = "Update-Check fehlgeschlagen: ${e.message}"
            }
        }
    }

    fun installUpdate() {
        val release = when (val s = _update.value) {
            is UpdateState.Available -> s.release
            is UpdateState.NeedsPermission -> s.release
            is UpdateState.Failed -> s.release ?: return
            else -> return
        }
        if (!updater.canInstall()) {
            _update.value = UpdateState.NeedsPermission(release)
            return
        }
        viewModelScope.launch {
            try {
                _update.value = UpdateState.Downloading(release, 0f)
                val apk = updater.download(release) { p -> _update.value = UpdateState.Downloading(release, p) }
                _update.value = UpdateState.Available(release)
                withContext(Dispatchers.IO) { updater.install(apk) }
            } catch (e: Exception) {
                _update.value = UpdateState.Failed(release, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun keptCount(): Int = keepStore.count()

    /** Startet den (inkrementellen) Hintergrund-Scan. Bereits analysierte Bilder kommen aus dem Cache. */
    fun scan() {
        val request = OneTimeWorkRequestBuilder<ScanWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork(ScanWorker.UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Sortiert alle Bilder in Kategorien – aus gespeicherten Analysen und Fingerabdrücken.
     * Keine Bild-KI nötig, dauert Sekunden. Läuft nach jedem Scan, Training und jeder Feinjustierung.
     */
    private fun rebuild(resetSelection: Boolean) {
        viewModelScope.launch {
            val previousSelection = _selected.value
            val result = withContext(Dispatchers.Default) {
                val app = getApplication<Application>()
                val all = scanner.queryAll()
                val kept = keepStore.keptIds()
                val excluded = exclusions.folders()
                val cache = CheckCache(app)
                val embeds = EmbeddingStore(app).loadAll()
                val labels = labelStore.all()
                val tuning = tuningStore.snapshot()
                val memeZS = memeZeroShot
                val contentZS = contentZeroShot

                // Persönliches Modell aus deinen Trainings-Antworten.
                val byId = all.associateBy { it.id }
                val examples = labels.mapNotNull { (id, isMeme) ->
                    byId[id]?.let { embeds[EmbeddingStore.key(it)] }?.let { it to isMeme }
                }
                val personal = PersonalModel.train(examples)

                val screen = screenSize()
                val now = System.currentTimeMillis()
                val pool = all.filter { Classifier.inPool(it, kept) && !exclusions.isExcluded(it, excluded) }
                val zsScores = HashMap<Long, Float>()
                val list = ArrayList<Candidate>()
                // Warum ein Bild nie vorausgewählt werden darf (QR-Code, Ausweis, Kinderfoto).
                val shield = HashMap<Long, String>()
                val screenshots = ArrayList<MediaItem>()
                for (item in pool) {
                    val emb = embeds[EmbeddingStore.key(item)]
                    val analysis = cache.get(item)
                    val memeScore = when {
                        item.id in labels -> if (labels.getValue(item.id)) 1f else 0f // deine Antwort zählt
                        emb == null -> analysis?.memeScore
                        else -> {
                            val zs = memeZS.classProbs(emb)[0]
                            if (personal == null) zs
                            else (1 - tuning.personalWeight) * zs + tuning.personalWeight * personal.predict(emb)
                        }
                    }
                    if (emb != null) zsScores[item.id] = memeZS.classProbs(emb)[0]

                    // Inhalt zuerst – Schutz-Kategorien (Ausweise, Kinder) gelten dann überall.
                    val content = emb?.let { Classifier.content(item, contentZS.classProbs(it), contentZS.classes, memeScore) }
                    analysis?.importantReason?.let { shield[item.id] = it }
                    if (content != null && content.category.protect) shield[item.id] = content.category.title

                    var cleanup = Classifier.classify(item, analysis, memeScore, tuning, screen, now)
                    if (cleanup != null && cleanup.importantReason == null && content?.category?.protect == true) {
                        cleanup = cleanup.copy(
                            preselect = false,
                            importantReason = content.category.title,
                            reasons = cleanup.reasons + "🛡️ ${content.category.title}",
                        )
                    }
                    cleanup?.let { list += it }
                    if (cleanup?.category == Category.SCREENSHOT) screenshots += item
                    // Inhalt: alle Bilder mit Fingerabdruck, außer Memes (die haben ihre eigene Kategorie).
                    if (content != null && cleanup?.category != Category.MEME) list += content
                }
                list.sortByDescending { if (it.category == Category.MEME) it.memeScore ?: 0f else 0f }
                list += groupCandidates(pool, embeds, shield, screenshots, now)

                // Trainings-Vorschläge: unsichere Fälle zuerst (Zero-Shot-Score nahe 0,6).
                val queue = pool
                    .filter { it.id !in labels && !Classifier.isCameraPhoto(it) }
                    .mapNotNull { item -> zsScores[item.id]?.takeIf { it in 0.3f..0.95f }?.let { item to it } }
                    .sortedBy { kotlin.math.abs(it.second - 0.6f) }
                    .take(200)
                    .map { it.first }
                Rebuilt(all, list, queue, labels.count { it.value }, labels.count { !it.value }, personal != null)
            }
            allItems = result.all
            _trainingQueue.value = result.queue
            _trainingStats.value = TrainingStats(result.positives, result.negatives, result.personalActive)
            _candidates.value = result.candidates
            val ids = result.candidates.map { it.selKey }.toSet()
            _selected.value = if (resetSelection) {
                result.candidates.filter { it.preselect }.map { it.selKey }.toSet()
            } else {
                previousSelection intersect ids
            }
            updateFolders()
            if (_scanState.value !is ScanState.Scanning) _scanState.value = ScanState.Done(result.all.size)
        }
    }

    /**
     * Doppelt & Serien + Speicherfresser. Kamerafotos und geschützte Bilder werden hier nie
     * vorausgewählt; das "beste" Bild einer Gruppe (⭐) auch nicht.
     */
    private fun groupCandidates(
        pool: List<MediaItem>,
        embeds: Map<String, FloatArray>,
        shield: Map<Long, String>,
        screenshots: List<MediaItem>,
        now: Long,
    ): List<Candidate> {
        val out = ArrayList<Candidate>()
        fun add(item: MediaItem, cat: Category, reasons: List<String>, preselect: Boolean) {
            val protectedBy = shield[item.id]
            out += Candidate(
                item, cat,
                if (protectedBy != null) reasons + "🛡️ $protectedBy" else reasons,
                importantReason = protectedBy,
                preselect = preselect && protectedBy == null && !Classifier.isCameraPhoto(item),
            )
        }

        // 👯 / 🔁 Fast gleiche Bilder (über die Fingerabdrücke)
        val withEmb = pool.mapNotNull { item -> embeds[EmbeddingStore.key(item)]?.let { item to it } }
        val similar = Groups.similar(withEmb.map { it.second })
            .map { group -> group.map { withEmb[it] } }
            .sortedByDescending { it.size }
        for (members in similar) {
            val items = members.map { it.first }
            val best = Groups.best(items)
            val bestEmb = members.first { it.first == best }.second
            val cat = if (items.count { Classifier.isMessenger(it) } >= 2) Category.FORWARDED else Category.DUPLICATES
            for ((item, emb) in members.sortedByDescending { it.first == best }) {
                if (item == best) {
                    add(item, cat, listOf("⭐ bestes von ${items.size} – behalten"), preselect = false)
                } else {
                    val sim = Vec.dot(emb, bestEmb)
                    add(
                        item, cat,
                        listOf("${(sim * 100).roundToInt()} % gleich wie ⭐", "Gruppe mit ${items.size} Bildern"),
                        preselect = sim >= Groups.IDENTICAL,
                    )
                }
            }
        }

        // 📸 Serienbilder: ≥ 3 Kamerafotos mit ≤ 3 s Abstand
        for (run in Groups.runs(pool.filter { Classifier.isCameraPhoto(it) }, 3_000, 3)) {
            val best = Groups.best(run)
            val secs = ((run.last().timestampMs - run.first().timestampMs) / 1000).coerceAtLeast(1)
            for (item in run.sortedByDescending { it == best }) {
                val reasons = if (item == best) listOf("⭐ schärfstes von ${run.size} (größte Datei)")
                else listOf("${run.size} Fotos in $secs s")
                add(item, Category.BURST, reasons, preselect = false)
            }
        }

        // 🧩 Screenshot-Serien: ≥ 3 Screenshots mit ≤ 2 Min. Abstand
        for (run in Groups.runs(screenshots, 120_000, 3)) {
            val mins = ((run.last().timestampMs - run.first().timestampMs) / 60_000).coerceAtLeast(1)
            for (item in run) {
                val old = now - item.timestampMs > TimeUnit.DAYS.toMillis(7)
                add(item, Category.SCREENSHOT_SERIES, listOf("${run.size} Screenshots in $mins Min."), preselect = old)
            }
        }

        // 🐘 Große Dateien
        pool.filter { it.sizeBytes >= LARGE_BYTES }.sortedByDescending { it.sizeBytes }.forEach {
            add(it, Category.LARGE, listOf("${it.sizeBytes / 1_000_000} MB"), preselect = false)
        }

        // 🕰️ Alte Downloads
        pool.filter { Classifier.isDownload(it) && now - it.timestampMs > TimeUnit.DAYS.toMillis(180) }
            .sortedBy { it.timestampMs }
            .forEach {
                val months = (now - it.timestampMs) / TimeUnit.DAYS.toMillis(30)
                add(it, Category.OLD_DOWNLOADS, listOf("$months Monate alt"), preselect = false)
            }
        return out
    }

    private class Rebuilt(
        val all: List<MediaItem>,
        val candidates: List<Candidate>,
        val queue: List<MediaItem>,
        val positives: Int,
        val negatives: Int,
        val personalActive: Boolean,
    )

    // ---------- Training & Feinjustierung ----------

    /** Deine Antwort: ist das ein Meme? Wird sofort gespeichert. */
    fun label(id: Long, isMeme: Boolean, applyNow: Boolean = false) {
        labelStore.set(id, isMeme)
        _trainingQueue.update { q -> q.filter { it.id != id } }
        _trainingStats.update {
            if (isMeme) it.copy(positives = it.positives + 1) else it.copy(negatives = it.negatives + 1)
        }
        if (applyNow) {
            rebuild(resetSelection = false)
            _message.value = if (isMeme) "Gemerkt: Meme 😂" else "Gemerkt: kein Meme 🙅"
        }
    }

    /** Trainiert das persönliche Modell neu und sortiert alles neu ein. */
    fun applyTraining() {
        rebuild(resetSelection = true)
        val s = _trainingStats.value
        _message.value = if (s.positives >= PersonalModel.MIN_PER_CLASS && s.negatives >= PersonalModel.MIN_PER_CLASS) {
            "Dein persönliches Modell ist aktiv 🧠 (${s.positives} Memes / ${s.negatives} keine)"
        } else {
            "Noch mind. ${PersonalModel.MIN_PER_CLASS} Beispiele je Sorte fürs eigene Modell – deine Antworten zählen aber schon"
        }
    }

    fun resetTraining() {
        labelStore.reset()
        rebuild(resetSelection = true)
        _message.value = "Training zurückgesetzt"
    }

    fun tuning(): Tuning = tuningStore.snapshot()

    fun updateTuning(t: Tuning) {
        tuningStore.memeShow = t.memeShow
        tuningStore.memePreselect = t.memePreselect
        tuningStore.minTextChars = t.minTextChars
        tuningStore.personalWeight = t.personalWeight
        rebuild(resetSelection = true)
    }

    fun resetTuning() {
        tuningStore.reset()
        rebuild(resetSelection = true)
    }

    // ---------- Auswahl ----------

    fun toggle(cand: Candidate) = _selected.update { if (cand.selKey in it) it - cand.selKey else it + cand.selKey }

    fun selectAll(list: List<Candidate>, select: Boolean) {
        val keys = list.map { it.selKey }
        _selected.update { if (select) it + keys else it - keys.toSet() }
    }

    /** Bild-IDs, die in dieser (angezeigten) Liste angehakt sind. */
    fun selectedIds(list: List<Candidate>): List<Long> {
        val sel = _selected.value
        return list.filter { it.selKey in sel }.map { it.item.id }.distinct()
    }

    fun keepSelected(list: List<Candidate>) = keep(selectedIds(list))

    fun trashSelected(list: List<Candidate>) = trash(selectedIds(list))

    // ---------- Unnötige Bilder ----------

    private val junkPrefs = JunkPrefs(app)
    private val _junkCategories = MutableStateFlow(junkPrefs.categories())
    /** Was du als "unnötig" angehakt hast. */
    val junkCategories: StateFlow<Set<Category>> = _junkCategories.asStateFlow()

    fun setJunkCategory(category: Category, on: Boolean) {
        val updated = if (on) _junkCategories.value + category else _junkCategories.value - category
        _junkCategories.value = updated
        junkPrefs.set(updated)
    }

    /** Bild-IDs, die in dieser Kategorie angehakt sind. */
    fun selectedIn(category: Category): List<Long> {
        val sel = _selected.value
        return _candidates.value.filter { it.category == category && it.selKey in sel }.map { it.item.id }
    }

    // ---------- Behalten ----------

    /** Ausgewählte Bilder einer Kategorie merken und aus der Liste nehmen. */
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
    private fun trash(ids: List<Long>) {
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
        _selected.update { sel -> sel.filterNot { selKeyItemId(it) in ids }.toSet() }
    }

    private fun screenSize(): ScreenSize {
        val wm = getApplication<Application>().getSystemService(WindowManager::class.java)
        val b = wm.maximumWindowMetrics.bounds
        return ScreenSize(min(b.width(), b.height()), max(b.width(), b.height()))
    }

    private companion object {
        const val CHUNK_SIZE = 500
        const val LARGE_BYTES = 6_000_000L
    }
}
