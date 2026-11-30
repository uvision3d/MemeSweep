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
import com.uvision3d.memesweep.data.JunkPrefs
import com.uvision3d.memesweep.data.KeepStore
import com.uvision3d.memesweep.data.MediaItem
import com.uvision3d.memesweep.data.MediaScanner
import com.uvision3d.memesweep.data.PersonalModel
import com.uvision3d.memesweep.data.Face
import com.uvision3d.memesweep.data.FaceFinder
import com.uvision3d.memesweep.data.FaceStore
import com.uvision3d.memesweep.data.Person
import com.uvision3d.memesweep.data.PersonStore
import com.uvision3d.memesweep.data.ProtectPrefs
import com.uvision3d.memesweep.data.ScreenSize
import com.uvision3d.memesweep.data.TrainingStore
import com.uvision3d.memesweep.data.Tuning
import com.uvision3d.memesweep.data.TuningStore
import com.uvision3d.memesweep.data.Vec
import com.uvision3d.memesweep.data.ZeroShot
import com.uvision3d.memesweep.data.selKey
import com.uvision3d.memesweep.data.selKeyItemId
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
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val phase: String, val done: Int, val total: Int) : ScanState
    data class Done(val totalImages: Int) : ScanState
}

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    /** Heruntergeladen – der Installer-Dialog wird geöffnet (oder kann erneut geöffnet werden). */
    data class Ready(val release: Release, val apk: java.io.File) : UpdateState
    /** "Unbekannte Apps installieren" muss für MemeSweep einmal erlaubt werden. */
    data class NeedsPermission(val release: Release) : UpdateState
    data class Failed(val release: Release?, val error: String) : UpdateState
}

/** Eine Trainings-Karte: Bild + woher es kommt (Kategorien) + warum die App fragt. */
data class TrainCard(val item: MediaItem, val categories: List<Category>, val reason: String)

/** junk = Antworten "unnütz", keep = "behalten". */
data class TrainingStats(val junk: Int, val keep: Int, val personalActive: Boolean)

/** Ein Ordner der Galerie, für die Ausschluss-Liste. */
data class Folder(val path: String, val count: Int, val excluded: Boolean)

/** Alles, was über ein Bild bekannt ist – Grundlage für den Unnütz-Score. */
private class Scored(
    val item: MediaItem,
    val embedding: FloatArray?,
    /** Alle Kategorien des Bildes, jeweils mit Unnütz-Sicherheit (score). */
    val members: List<Candidate>,
    /** Schutz-Grund (QR-Code, Ausweis, Kind) → nie vorausgewählt. */
    val shield: String?,
    /** Gefundene Gesichter (für "Personen schützen"). */
    val faces: List<Face> = emptyList(),
)

/** Eine Gruppe ähnlicher Gesichter aus der Galerie – zum Benennen als Person. */
data class FaceCluster(val id: Int, val members: List<Pair<MediaItem, Face>>)

/** Eine Person + wie viele Fotos gerade erkannt werden. */
data class PersonInfo(val person: Person, val photoCount: Int)

/** Ein Kontakt mit Profilbild (für "Aus Kontakten hinzufügen"). */
data class ContactInfo(val id: Long, val name: String, val photoUri: android.net.Uri?)

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = MediaScanner(app)
    private val keepStore = KeepStore(app)
    private val exclusions = ExclusionStore(app)
    private val workManager = WorkManager.getInstance(app)
    private val trainingStore = TrainingStore(app)
    private val tuningStore = TuningStore(app)
    private val junkPrefs = JunkPrefs(app)
    private val protectPrefs = ProtectPrefs(app)

    private val _protectCategories = MutableStateFlow(protectPrefs.categories())
    /** 🛡️ Was du schützen willst (inkl. immer: Kinder, Ausweise). */
    val protectCategories: StateFlow<Set<Category>> = _protectCategories.asStateFlow()

    // 👤 Personen (Gesichtserkennung) – muss vor init stehen.
    private val personStore = PersonStore(app)
    private val _persons = MutableStateFlow(personStore.load().map { PersonInfo(it, 0) })
    val persons: StateFlow<List<PersonInfo>> = _persons.asStateFlow()
    private val _faceClusters = MutableStateFlow<List<FaceCluster>>(emptyList())
    /** Unbenannte Gesichts-Gruppen aus der Galerie (größte zuerst). */
    val faceClusters: StateFlow<List<FaceCluster>> = _faceClusters.asStateFlow()

    private val _hiddenProtected = MutableStateFlow(0)
    /** Wie viele Bilder gerade nur wegen des Schutzes nicht in der Unnütz-Liste stehen. */
    val hiddenProtected: StateFlow<Int> = _hiddenProtected.asStateFlow()
    private val memeZeroShot by lazy { ZeroShot(app, "meme_prompts") }
    private val contentZeroShot by lazy { ZeroShot(app, "content_prompts") }

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    /** Alle Kategorie-Zugehörigkeiten – zum Stöbern nach Kategorie. */
    private val _candidates = MutableStateFlow<List<Candidate>>(emptyList())
    val candidates: StateFlow<List<Candidate>> = _candidates.asStateFlow()

    /** 🗑️ Die Hauptliste: unnütze Bilder, sortiert nach Unnütz-Score. */
    private val _junk = MutableStateFlow<List<Candidate>>(emptyList())
    val junk: StateFlow<List<Candidate>> = _junk.asStateFlow()

    private val _junkCategories = MutableStateFlow(junkPrefs.categories())
    /** Was du als "unnütz" angehakt hast. */
    val junkCategories: StateFlow<Set<Category>> = _junkCategories.asStateFlow()

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected.asStateFlow()

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _trainingQueue = MutableStateFlow<List<TrainCard>>(emptyList())
    /** Bilder, bei denen die App am unsichersten ist – für den Trainings-Modus. */
    val trainingQueue: StateFlow<List<TrainCard>> = _trainingQueue.asStateFlow()

    private val _trainCategories = MutableStateFlow<Set<Category>>(emptySet())
    /** 🎯 Nur diese Kategorien trainieren (leer = alle Bilder). */
    val trainCategories: StateFlow<Set<Category>> = _trainCategories.asStateFlow()

    fun setTrainCategory(category: Category, on: Boolean) {
        _trainCategories.value = if (on) _trainCategories.value + category else _trainCategories.value - category
        _trainingQueue.value = buildTrainingQueue(_junkCategories.value, personal)
    }

    private val _trainingStats = MutableStateFlow(TrainingStats(0, 0, false))
    val trainingStats: StateFlow<TrainingStats> = _trainingStats.asStateFlow()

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

    // Ergebnis des letzten rebuild() – computeJunk() rechnet daraus in Millisekunden neu.
    private var scored: List<Scored> = emptyList()
    private var personal: PersonalModel? = null
    private var labels: Map<Long, Boolean> = emptyMap()
    /** Per Button "Behalten" behaltene Bilder (KeepStore). */
    private var keptIds: Set<Long> = emptySet()

    /** Behalten = Button "Behalten" ODER im Training "behalten". */
    private fun isKept(id: Long) = id in keptIds || labels[id] == false

    private val _showKept = MutableStateFlow(false)
    /** Schalter "Behaltene anzeigen" in "Aufräumen". */
    val showKept: StateFlow<Boolean> = _showKept.asStateFlow()

    private val _keptCount = MutableStateFlow(0)
    /** Wie viele Bilder du behalten hast (beide Arten zusammen). */
    val keptCount: StateFlow<Int> = _keptCount.asStateFlow()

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
                // Während Download/Installation den Zustand nicht überschreiben.
                if (_update.value is UpdateState.Downloading || _update.value is UpdateState.Ready) {
                    if (!manual) return@launch
                }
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

    /** Installer-Intent, den die sichtbare Activity starten soll (danach [installLaunched]). */
    private val _installIntent = MutableStateFlow<android.content.Intent?>(null)
    val installIntent: StateFlow<android.content.Intent?> = _installIntent.asStateFlow()

    fun installUpdate() {
        val state = _update.value
        val release = when (state) {
            is UpdateState.Available -> state.release
            is UpdateState.NeedsPermission -> state.release
            is UpdateState.Ready -> state.release
            is UpdateState.Failed -> state.release ?: return
            else -> return
        }
        if (!updater.canInstall()) {
            _update.value = UpdateState.NeedsPermission(release)
            return
        }
        // Schon heruntergeladen? Dann nur den Installer erneut öffnen.
        if (state is UpdateState.Ready && state.apk.exists()) {
            _installIntent.value = updater.installIntent(state.apk)
            return
        }
        viewModelScope.launch {
            try {
                _update.value = UpdateState.Downloading(release, 0f)
                val apk = updater.download(release) { p -> _update.value = UpdateState.Downloading(release, p) }
                _update.value = UpdateState.Ready(release, apk)
                _installIntent.value = updater.installIntent(apk)
            } catch (e: Exception) {
                _update.value = UpdateState.Failed(release, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun installLaunched() {
        _installIntent.value = null
        (_update.value as? UpdateState.Ready)?.let {
            Updater.markInstallerLaunched(getApplication(), it.release.version)
        }
    }

    /** Nach einem Update übers Update-Menü: an die Samsung-Sperre erinnern (einmalig). */
    private val _justUpdated = MutableStateFlow(
        Updater.isSamsung && Updater.takeJustUpdated(app, Updater(app).installedVersion())
    )
    val justUpdated: StateFlow<Boolean> = _justUpdated.asStateFlow()

    fun dismissJustUpdated() {
        _justUpdated.value = false
    }

    fun installLaunchFailed(error: String) {
        _installIntent.value = null
        val s = _update.value
        _update.value = UpdateState.Failed((s as? UpdateState.Ready)?.release, "Installer ließ sich nicht öffnen: $error")
    }

    // ---------- Scan & Einsortieren ----------

    /** Startet den (inkrementellen) Hintergrund-Scan. Bereits analysierte Bilder kommen aus dem Cache. */
    fun scan() {
        val request = OneTimeWorkRequestBuilder<ScanWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork(ScanWorker.UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Ordnet jedem Bild seine Kategorien zu, findet Duplikate & Serien und trainiert das
     * persönliche Modell. Keine Bild-KI nötig (nur gespeicherte Fingerabdrücke), dauert Sekunden.
     */
    private fun rebuild(resetSelection: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                val app = getApplication<Application>()
                val all = scanner.queryAll()
                val kept = keepStore.keptIds()
                val excluded = exclusions.folders()
                val cache = CheckCache(app)
                val embeds = EmbeddingStore(app).loadAll()
                val faceMap = FaceStore(app).loadAll()
                val training = trainingStore.loadAll()
                val tuning = tuningStore.snapshot()
                val memeZS = memeZeroShot
                val contentZS = contentZeroShot

                val model = PersonalModel.train(training.values.map { it.embedding to it.junk })

                val screen = screenSize()
                val now = System.currentTimeMillis()
                val pool = all.filter { Classifier.inPool(it) && !exclusions.isExcluded(it, excluded) }

                val members = HashMap<Long, MutableList<Candidate>>()
                val shield = HashMap<Long, String>()
                val screenshots = ArrayList<MediaItem>()
                val embOf = HashMap<Long, FloatArray>()
                for (item in pool) {
                    val emb = embeds[EmbeddingStore.key(item)]?.also { embOf[item.id] = it }
                    val analysis = cache.get(item)
                    val memeScore = emb?.let { memeZS.classProbs(it)[0] } ?: analysis?.memeScore
                    val list = Classifier.memberships(
                        item, analysis, memeScore, emb?.let { contentZS.classProbs(it) }, contentZS.classes,
                        tuning, screen, now,
                    ).toMutableList()
                    analysis?.importantReason?.let { shield[item.id] = it }
                    list.firstOrNull { it.category.protect }?.let { shield[item.id] = it.category.title }
                    if (list.any { it.category == Category.SCREENSHOT }) screenshots += item
                    members[item.id] = list
                }
                for (c in groupMemberships(pool, embOf, screenshots, now)) {
                    members.getOrPut(c.item.id) { mutableListOf() } += c
                }

                // Schutz-Grund in alle Zugehörigkeiten übernehmen (für 🛡️-Badge & Begründung).
                val scoredList = pool.map { item ->
                    val s = shield[item.id]
                    val m = members[item.id].orEmpty().map { c ->
                        if (s == null || c.importantReason != null) c
                        else c.copy(importantReason = s, reasons = c.reasons + "🛡️ $s")
                    }
                    Scored(item, embOf[item.id], m, s, faceMap[EmbeddingStore.key(item)].orEmpty())
                }
                Rebuilt(all, scoredList, model, training.mapValues { it.value.junk }, kept)
            }
            allItems = result.all
            keptIds = result.kept
            scored = result.scored
            personal = result.model
            labels = result.labels
            _trainingStats.value = TrainingStats(
                junk = labels.count { it.value },
                keep = labels.count { !it.value },
                personalActive = personal != null,
            )
            updateKeptCount()
            // Zum Stöbern: alle Zugehörigkeiten, je Kategorie nach Sicherheit sortiert.
            _candidates.value = scored.flatMap { it.members }.sortedByDescending { it.score ?: 0f }
            computeJunk(resetSelection)
            refreshPersons()
            updateFolders()
            if (_scanState.value !is ScanState.Scanning) _scanState.value = ScanState.Done(result.all.size)
        }
    }

    private class Rebuilt(
        val all: List<MediaItem>,
        val scored: List<Scored>,
        val model: PersonalModel?,
        val labels: Map<Long, Boolean>,
        val kept: Set<Long>,
    )

    /**
     * Der Unnütz-Score – in Millisekunden neu berechnet (bei jedem Häkchen, jeder Antwort):
     * - Basis: höchste Sicherheit unter deinen angehakten Kategorien
     * - gemischt mit deinem persönlichen Modell (falls trainiert)
     * - dein Training findet auch Bilder *außerhalb* der Kategorien (ab "Training schlägt vor ab")
     * - deine direkte Antwort zählt immer: "unnütz" = 100 %, "behalten" = nie
     */
    private fun computeJunk(resetSelection: Boolean) {
        val cats = _junkCategories.value
        val t = tuningStore.snapshot()
        val model = personal
        // Eigene Funde (außerhalb deiner Kategorien) erst, wenn das Modell genug "Behalten" kennt –
        // sonst hält es nach vielen Löschungen schnell alles für unnütz.
        val ownFindsAllowed = labels.count { !it.value } >= MIN_KEEP_FOR_OWN_FINDS
        val protectCats = _protectCategories.value
        val protectedPersons = _persons.value.map { it.person }.filter { it.protect }
        var hiddenProtected = 0
        val out = ArrayList<Candidate>()
        for (s in scored) {
            // Behaltene Bilder nur, wenn du sie einblendest – dann ohne Vorauswahl und ganz unten.
            val kept = isKept(s.item.id)
            val inCats = s.members.filter { it.category in cats && (it.score ?: 0f) > 0f }
            // 🛡️ Geschützte Kategorie (Personen, Natur … sowie immer Kinder & Ausweise) schlägt "unnütz".
            val protectedCat = s.members.firstOrNull { it.category in protectCats }?.category
            // 👤 Geschützte Person auf dem Foto (Gesichtserkennung)
            val protectedPerson = if (s.faces.isEmpty()) null else protectedPersons.firstOrNull { p ->
                s.faces.any { p.similarity(it.embedding) >= t.faceThreshold }
            }
            val protectedBy: String? = protectedPerson?.let { "👤 ${it.name}" }
                ?: protectedCat?.let { "${it.emoji} ${it.title}" }
            if (protectedBy != null && inCats.isNotEmpty()) hiddenProtected++
            if ((kept || protectedBy != null) && !_showKept.value) continue
            val label = labels[s.item.id]?.takeIf { it } // nur "unnütz" erzwingt den Score
            val base = inCats.maxByOrNull { it.score ?: 0f }
            val p = if (model != null && s.embedding != null) model.predict(s.embedding) else null
            val score = when {
                label == true -> 1f
                base != null && p != null -> (1 - t.personalWeight) * (base.score ?: 0f) + t.personalWeight * p
                base != null -> base.score ?: 0f
                // Geschützte Bilder (Kinder, Ausweise, QR) nie als eigener Fund des Trainings.
                p != null && p >= t.junkShow && ownFindsAllowed && s.shield == null -> p
                else -> continue
            }
            val reasons = ArrayList<String>()
            if (kept) reasons += "💚 Keep – „Nicht mehr Keep“ holt es zurück"
            protectedBy?.let { reasons += "🛡️ Geschützt: $it" }
            if (label == true) reasons += "✋ Von dir als Trash markiert"
            for (c in inCats.sortedByDescending { it.score ?: 0f }) {
                reasons += "${c.category.emoji} ${c.category.title}: ${c.reasons.firstOrNull().orEmpty()}"
            }
            if (p != null) reasons += "🧠 Dein Training: Kash Score ${(p * 100).toInt().coerceIn(0, 99)}"
            s.shield?.let { reasons += "🛡️ $it – nie vorausgewählt" }
            val top = base?.category
                ?: s.members.firstOrNull { it.category.group == com.uvision3d.memesweep.data.Group.CONTENT }?.category
                ?: Category.OTHER
            val camera = Classifier.isCameraPhoto(s.item)
            out += Candidate(
                item = s.item,
                category = top,
                reasons = reasons,
                importantReason = s.shield,
                score = score,
                preselect = !kept && protectedBy == null && t.preselectEnabled && score >= t.junkPreselect &&
                    s.shield == null && (t.cameraPreselect || !camera),
                kept = kept,
            ).let { if (protectedBy != null && it.importantReason == null) it.copy(importantReason = protectedBy) else it }
        }
        _hiddenProtected.value = hiddenProtected
        // Reihenfolge: normale Funde → geschützte (🛡️) → behaltene (💚), jeweils nach Score.
        out.sortWith(
            compareBy<Candidate> { it.kept }
                .thenBy { it.importantReason != null }
                .thenByDescending { it.score ?: 0f },
        )

        val before = _junk.value.map { it.item.id }.toSet()
        _junk.value = out
        val pre = out.filter { it.preselect }
        _selected.value = if (resetSelection) {
            pre.map { it.selKey }.toSet()
        } else {
            // Bisherige Auswahl behalten + Vorauswahl für neu dazugekommene Bilder.
            val visible = (_candidates.value + out).map { it.selKey }.toSet()
            (_selected.value intersect visible) + pre.filter { it.item.id !in before }.map { it.selKey }
        }
        _trainingQueue.value = buildTrainingQueue(cats, model)
    }

    /**
     * Trainings-Vorschläge: Bilder, bei denen die App am unsichersten ist (Score nahe 50 %),
     * aus allen Bereichen – auch Kamerafotos, damit sie lernt, was du wirklich behalten willst.
     */
    private fun buildTrainingQueue(cats: Set<Category>, model: PersonalModel?): List<TrainCard> =
        scored.asSequence()
            .filter { it.embedding != null && it.item.id !in labels }
            // 🎯 Gezielt trainieren: nur Bilder aus den gewählten Kategorien
            .filter { s -> _trainCategories.value.isEmpty() || s.members.any { it.category in _trainCategories.value } }
            .map { s ->
                val inCats = s.members.filter { it.category in cats && (it.score ?: 0f) > 0f }
                val base = inCats.maxOfOrNull { it.score ?: 0f }
                val p = s.embedding?.let { model?.predict(it) }
                val uncertainty = when {
                    p != null -> abs(p - 0.5f)
                    base != null -> abs(base - 0.6f)
                    else -> 0.45f // nicht in deinen Kategorien – ab und zu trotzdem fragen
                }
                // Für die Anzeige: Herkunft (Screenshots/Messenger/…) + Inhalt (Memes/Natur/…)
                val shown = (s.members.filter { it.category in _trainCategories.value } +
                    s.members.filter { it.category.group == com.uvision3d.memesweep.data.Group.SOURCE } +
                    s.members.filter { it.category.group == com.uvision3d.memesweep.data.Group.CONTENT })
                    .map { it.category }.distinct().take(2)
                val reason = when {
                    p != null -> "Die App ist unsicher: Kash Score ${(p * 100).toInt().coerceIn(0, 99)} laut deinem Training"
                    base != null -> "Die App ist unsicher: Kash Score ${(base * 100).toInt().coerceIn(0, 99)} laut deinen Kategorien"
                    else -> "Passt in keine deiner Trash-Kategorien – ist es trotzdem Trash?"
                }
                TrainCard(s.item, shown, reason) to uncertainty
            }
            .sortedBy { it.second }
            .take(150)
            .map { it.first }
            .toList()

    /**
     * Doppelt & Serien + Speicherfresser als Zugehörigkeiten mit Unnütz-Sicherheit.
     * Das "beste" Bild einer Gruppe (⭐) hat Sicherheit 0 – es wird nie als unnütz vorgeschlagen.
     */
    private fun groupMemberships(
        pool: List<MediaItem>,
        embOf: Map<Long, FloatArray>,
        screenshots: List<MediaItem>,
        now: Long,
    ): List<Candidate> {
        val out = ArrayList<Candidate>()

        // 👯 / 🔁 Fast gleiche Bilder (über die Fingerabdrücke)
        val withEmb = pool.mapNotNull { item -> embOf[item.id]?.let { item to it } }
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
                    out += Candidate(item, cat, listOf("⭐ bestes von ${items.size} – Keep"), score = 0f)
                } else {
                    val sim = Vec.dot(emb, bestEmb)
                    out += Candidate(
                        item, cat,
                        listOf("${(sim * 100).roundToInt()} % gleich wie ⭐", "Gruppe mit ${items.size} Bildern"),
                        score = if (sim >= Groups.IDENTICAL) 0.95f else 0.7f,
                    )
                }
            }
        }

        // 📸 Serienbilder: ≥ 3 Kamerafotos mit ≤ 3 s Abstand
        for (run in Groups.runs(pool.filter { Classifier.isCameraPhoto(it) }, 3_000, 3)) {
            val best = Groups.best(run)
            val secs = ((run.last().timestampMs - run.first().timestampMs) / 1000).coerceAtLeast(1)
            for (item in run.sortedByDescending { it == best }) {
                out += if (item == best) {
                    Candidate(item, Category.BURST, listOf("⭐ schärfstes von ${run.size} (größte Datei)"), score = 0f)
                } else {
                    Candidate(item, Category.BURST, listOf("${run.size} Fotos in $secs s"), score = 0.6f)
                }
            }
        }

        // 🧩 Screenshot-Serien: ≥ 3 Screenshots mit ≤ 2 Min. Abstand
        for (run in Groups.runs(screenshots, 120_000, 3)) {
            val mins = ((run.last().timestampMs - run.first().timestampMs) / 60_000).coerceAtLeast(1)
            for (item in run) {
                val score = if (Classifier.isRecent(item, now)) 0.4f else 0.85f
                out += Candidate(item, Category.SCREENSHOT_SERIES, listOf("${run.size} Screenshots in $mins Min."), score = score)
            }
        }

        // 🐘 Große Dateien
        pool.filter { it.sizeBytes >= LARGE_BYTES }.forEach {
            out += Candidate(it, Category.LARGE, listOf("${it.sizeBytes / 1_000_000} MB"), score = 0.4f)
        }

        // 🕰️ Alte Downloads
        pool.filter { Classifier.isDownload(it) && now - it.timestampMs > TimeUnit.DAYS.toMillis(180) }.forEach {
            val months = (now - it.timestampMs) / TimeUnit.DAYS.toMillis(30)
            out += Candidate(it, Category.OLD_DOWNLOADS, listOf("$months Monate alt"), score = 0.7f)
        }
        return out
    }

    // ---------- Ähnliche Bilder ----------

    /**
     * Alle Bilder, die [source] ähnlich sehen – über die Fingerabdrücke, unabhängig von der Kategorie.
     * Das Ausgangsbild steht vorne, danach absteigend nach Ähnlichkeit (Kosinus ≥ [minSimilarity]).
     */
    fun similarTo(source: Candidate, minSimilarity: Float): List<Candidate> {
        val byId = scored.associateBy { it.item.id }
        val srcEmb = byId[source.item.id]?.embedding ?: return emptyList()
        fun categoryOf(s: Scored) = s.members.firstOrNull { it.category.group == com.uvision3d.memesweep.data.Group.CONTENT }?.category
            ?: s.members.firstOrNull()?.category
            ?: Category.OTHER
        val matches = scored.asSequence()
            .filter { it.item.id != source.item.id && it.embedding != null }
            .map { it to Vec.dot(srcEmb, it.embedding!!) }
            .filter { it.second >= minSimilarity }
            .sortedByDescending { it.second }
            .take(MAX_SIMILAR)
            .map { (s, sim) ->
                Candidate(
                    item = s.item,
                    category = categoryOf(s),
                    reasons = listOf("🔍 ${(sim * 100).roundToInt()} % ähnlich wie das Ausgangsbild") +
                        listOfNotNull(s.shield?.let { "🛡️ $it" }),
                    importantReason = s.shield,
                    score = sim,
                )
            }
            .toList()
        val src = byId.getValue(source.item.id)
        val first = Candidate(
            item = src.item,
            category = categoryOf(src),
            reasons = listOf("⭐ Ausgangsbild"),
            importantReason = src.shield,
        )
        return listOf(first) + matches
    }

    // ---------- 👤 Personen ----------

    private fun threshold() = tuningStore.snapshot().faceThreshold

    /** Zähler pro Person und unbenannte Gesichts-Gruppen neu berechnen (im Hintergrund). */
    private fun refreshPersons() {
        viewModelScope.launch {
            val current = personStore.load()
            val thr = threshold()
            val snapshot = scored
            val (infos, clusters) = withContext(Dispatchers.Default) {
                val infos = current.map { p ->
                    PersonInfo(p, snapshot.count { s -> s.faces.any { p.similarity(it.embedding) >= thr } })
                }
                // Gesichter, die noch zu keiner Person gehören, in Gruppen sortieren.
                val loose = snapshot.flatMap { s -> s.faces.map { s.item to it } }
                    .filter { (_, f) -> current.none { it.similarity(f.embedding) >= thr } }
                    .take(MAX_CLUSTER_FACES)
                infos to clusterFaces(loose, maxOf(thr, CLUSTER_MIN))
            }
            _persons.value = infos
            _faceClusters.value = clusters
        }
    }

    /** Einfache Gruppierung: Gesichter mit Ähnlichkeit ≥ [thr] landen in derselben Gruppe. */
    private fun clusterFaces(faces: List<Pair<MediaItem, Face>>, thr: Float): List<FaceCluster> {
        val n = faces.size
        val parent = IntArray(n) { it }
        fun find(x: Int): Int { var r = x; while (parent[r] != r) r = parent[r]; parent[x] = r; return r }
        for (i in 0 until n) for (j in i + 1 until n) {
            if (Vec.dot(faces[i].second.embedding, faces[j].second.embedding) >= thr) parent[find(i)] = find(j)
        }
        return (0 until n).groupBy { find(it) }.values
            .filter { it.size >= 2 }
            .sortedByDescending { it.size }
            .take(MAX_CLUSTERS)
            .mapIndexed { idx, members ->
                // Größte Gesichter zuerst (bestes Vorschaubild)
                FaceCluster(idx, members.map { faces[it] }.sortedByDescending { it.second.box.width() * it.second.box.height() })
            }
    }

    private fun savePersons(list: List<Person>) {
        personStore.save(list)
        _persons.value = list.map { p -> PersonInfo(p, _persons.value.firstOrNull { it.person.id == p.id }?.photoCount ?: 0) }
        computeJunk(resetSelection = false)
        refreshPersons()
    }

    /** Neue Person aus einer Gesichts-Gruppe (oder Gruppe zu einer vorhandenen Person hinzufügen). */
    fun nameCluster(cluster: FaceCluster, name: String, existingId: String? = null) {
        val embs = cluster.members.map { it.second.embedding }
        val list = personStore.load().toMutableList()
        val idx = list.indexOfFirst { it.id == existingId }
        if (idx >= 0) {
            val p = list[idx]
            list[idx] = p.copy(embeddings = (p.embeddings + embs).takeLast(PersonStore.MAX_EMBEDDINGS))
            _message.value = "${cluster.members.size} Fotos zu ${p.name} hinzugefügt 👤"
        } else {
            val (item, face) = cluster.members.first()
            list += Person(
                id = java.util.UUID.randomUUID().toString(),
                name = name.trim().ifEmpty { "Person ${list.size + 1}" },
                protect = true,
                embeddings = embs.take(PersonStore.MAX_EMBEDDINGS),
                coverUri = item.uri.toString(),
                coverBox = face.box,
            )
            _message.value = "${name.trim()} ist jetzt geschützt 🛡️"
        }
        savePersons(list)
    }

    /**
     * Gesichts-Gruppe mit einem Kontakt verknüpfen: Gibt es den Kontakt schon als Person, bekommt sie die
     * Gesichter dieser Gruppe als zusätzliche Vorlagen (= die Erkennung lernt dazu). Sonst entsteht eine neue,
     * geschützte Person mit Kontakt-ID; das Profilbild kommt als weitere Vorlage dazu, wenn ein Gesicht darin steckt.
     */
    fun linkClusterToContact(cluster: FaceCluster, contact: ContactInfo) {
        val embs = cluster.members.map { it.second.embedding }
        viewModelScope.launch {
            val list = personStore.load().toMutableList()
            val idx = list.indexOfFirst { it.contactId == contact.id || it.name.trim().equals(contact.name.trim(), ignoreCase = true) }
            if (idx >= 0) {
                val p = list[idx]
                list[idx] = p.copy(
                    embeddings = (p.embeddings + embs).takeLast(PersonStore.MAX_EMBEDDINGS),
                    contactId = p.contactId ?: contact.id,
                )
                _message.value = "${cluster.members.size} Fotos mit ${p.name} verknüpft – die Erkennung lernt dazu 🧠"
            } else {
                val app = getApplication<Application>()
                val photoUri = contact.photoUri
                val photoFace = if (photoUri == null) null else withContext(Dispatchers.IO) {
                    try {
                        val bmp = android.graphics.ImageDecoder.decodeBitmap(
                            android.graphics.ImageDecoder.createSource(app.contentResolver, photoUri),
                        ) { d, _, _ -> d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE }
                        FaceFinder(app).use { it.find(bmp) }?.firstOrNull()
                    } catch (e: Exception) {
                        null
                    }
                }
                val (item, face) = cluster.members.first()
                list += Person(
                    id = java.util.UUID.randomUUID().toString(),
                    name = contact.name,
                    protect = true,
                    embeddings = (listOfNotNull(photoFace?.embedding) + embs).take(PersonStore.MAX_EMBEDDINGS),
                    coverUri = item.uri.toString(),
                    coverBox = face.box,
                    contactId = contact.id,
                )
                _message.value = "${contact.name} ist jetzt verknüpft und geschützt 🛡️"
            }
            savePersons(list)
        }
    }

    fun setPersonProtect(id: String, protect: Boolean) =
        savePersons(personStore.load().map { if (it.id == id) it.copy(protect = protect) else it })

    fun renamePerson(id: String, name: String) =
        savePersons(personStore.load().map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it })

    fun deletePerson(id: String) {
        savePersons(personStore.load().filterNot { it.id == id })
        _message.value = "Person entfernt"
    }

    /** Fotos, auf denen die Person erkannt wird – zum Prüfen der Erkennung. */
    fun photosOf(id: String): List<Candidate> {
        val p = _persons.value.firstOrNull { it.person.id == id }?.person ?: return emptyList()
        val thr = threshold()
        return scored.mapNotNull { s ->
            val best = s.faces.maxOfOrNull { p.similarity(it.embedding) } ?: return@mapNotNull null
            if (best < thr) return@mapNotNull null
            val cat = s.members.firstOrNull { it.category.group == com.uvision3d.memesweep.data.Group.CONTENT }?.category ?: Category.PEOPLE
            Candidate(s.item, cat, listOf("👤 ${p.name}: ${(best * 100).roundToInt()} % ähnlich"), importantReason = if (p.protect) p.name else null, score = best)
        }.sortedByDescending { it.score }
    }

    /** Alle Kontakte, mit oder ohne Profilbild (braucht die Berechtigung READ_CONTACTS). */
    suspend fun contactsWithPhotos(): List<ContactInfo> = withContext(Dispatchers.IO) {
        val out = ArrayList<ContactInfo>()
        val cr = getApplication<Application>().contentResolver
        cr.query(
            android.provider.ContactsContract.Contacts.CONTENT_URI,
            arrayOf(
                android.provider.ContactsContract.Contacts._ID,
                android.provider.ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                android.provider.ContactsContract.Contacts.PHOTO_URI,
            ),
            null,
            null,
            "${android.provider.ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE",
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                out += ContactInfo(c.getLong(0), name, c.getString(2)?.let(android.net.Uri::parse))
            }
        }
        out
    }

    /**
     * Person aus einem Kontaktbild: Gesicht darin finden, Fingerabdruck als Vorlage nehmen –
     * und sehr ähnliche Gesichter aus der Galerie gleich dazunehmen (macht die Erkennung robuster).
     */
    /** Ist der Kontakt schon als Person angelegt? (über Kontakt-ID, bei älteren Einträgen über den Namen) */
    fun isContactAdded(contact: ContactInfo): Boolean =
        _persons.value.any { it.person.contactId == contact.id || it.person.name.trim().equals(contact.name.trim(), ignoreCase = true) }

    fun addPersonFromContact(contact: ContactInfo) {
        if (isContactAdded(contact)) {
            _message.value = "${contact.name} ist schon in deiner Liste 👤"
            return
        }
        val photoUri = contact.photoUri
        if (photoUri == null) {
            _message.value = "${contact.name} hat kein Profilbild – tippe unten ein Gesicht aus der Galerie an und verknüpf es mit dem Kontakt 📇"
            return
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val face = withContext(Dispatchers.IO) {
                try {
                    val bmp = android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(app.contentResolver, photoUri),
                    ) { d, _, _ -> d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE }
                    FaceFinder(app).use { it.find(bmp) }?.firstOrNull()
                } catch (e: Exception) {
                    null
                }
            }
            if (face == null) {
                _message.value = "Im Profilbild von ${contact.name} wurde kein Gesicht gefunden 😕"
                return@launch
            }
            val similar = scored.flatMap { s -> s.faces }
                .filter { Vec.dot(it.embedding, face.embedding) >= CONTACT_BOOTSTRAP }
                .map { it.embedding }
            val list = personStore.load() + Person(
                id = java.util.UUID.randomUUID().toString(),
                name = contact.name,
                protect = true,
                embeddings = (listOf(face.embedding) + similar).take(PersonStore.MAX_EMBEDDINGS),
                coverUri = photoUri.toString(),
                coverBox = face.box,
                contactId = contact.id,
            )
            savePersons(list)
            _message.value = "${contact.name} ist jetzt geschützt 🛡️ (${similar.size} passende Fotos dazugelernt)"
        }
    }

    // ---------- Unnütz-Kategorien ----------

    private val _preselectEnabled = MutableStateFlow(tuningStore.snapshot().preselectEnabled)
    /** Schalter "Vorauswahl" in "Aufräumen". */
    val preselectEnabled: StateFlow<Boolean> = _preselectEnabled.asStateFlow()

    fun setPreselectEnabled(on: Boolean) {
        tuningStore.save(tuningStore.snapshot().copy(preselectEnabled = on))
        _preselectEnabled.value = on
        computeJunk(resetSelection = true)
    }

    fun setProtectCategory(category: Category, on: Boolean) {
        if (category in ProtectPrefs.ALWAYS) return // Kinder & Ausweise bleiben immer geschützt
        val updated = if (on) _protectCategories.value + category else _protectCategories.value - category
        _protectCategories.value = updated
        protectPrefs.set(updated - ProtectPrefs.ALWAYS)
        // Entweder unnütz oder geschützt – nicht beides.
        if (on && category in _junkCategories.value) {
            _junkCategories.value = _junkCategories.value - category
            junkPrefs.set(_junkCategories.value)
        }
        computeJunk(resetSelection = false)
    }

    fun setJunkCategory(category: Category, on: Boolean) {
        val updated = if (on) _junkCategories.value + category else _junkCategories.value - category
        _junkCategories.value = updated
        junkPrefs.set(updated)
        if (on && category in _protectCategories.value && category !in ProtectPrefs.ALWAYS) {
            _protectCategories.value = _protectCategories.value - category
            protectPrefs.set(_protectCategories.value - ProtectPrefs.ALWAYS)
        }
        computeJunk(resetSelection = false)
    }

    // ---------- Training & Feinjustierung ----------

    /**
     * Deine Antwort zu einem Bild: unnütz oder behalten. Wird mit Fingerabdruck gespeichert.
     * "Behalten" heißt hier nur "nicht unnütz" – das Bild bleibt in den Kategorien sichtbar.
     */
    fun label(id: Long, junk: Boolean, applyNow: Boolean = false) {
        addLabels(listOf(id), junk)
        _trainingQueue.update { q -> q.filter { it.item.id != id } }
        if (applyNow) {
            computeJunk(resetSelection = false)
            _message.value = if (junk) "Gemerkt: Trash 🗑️" else "Gemerkt: Keep 💚"
        }
    }

    private fun addLabels(ids: List<Long>, junk: Boolean) {
        val byId = scored.associateBy { it.item.id }
        val examples = ids.mapNotNull { id ->
            byId[id]?.embedding?.let { id to TrainingStore.Example(junk, it) }
        }
        if (examples.isEmpty()) return
        trainingStore.add(examples)
        labels = labels + examples.map { it.first to junk }
        _trainingStats.value = TrainingStats(labels.count { it.value }, labels.count { !it.value }, personal != null)
        updateKeptCount()
    }

    /** Trainiert das persönliche Modell neu und berechnet alle Scores neu. */
    fun applyTraining() {
        rebuild(resetSelection = true)
        val s = _trainingStats.value
        _message.value = if (s.junk >= PersonalModel.MIN_PER_CLASS && s.keep >= PersonalModel.MIN_PER_CLASS) {
            "Dein persönliches Modell ist aktiv 🧠 (${s.junk}× Trash / ${s.keep}× Keep)"
        } else {
            "Noch mind. ${PersonalModel.MIN_PER_CLASS} Beispiele je Sorte fürs eigene Modell – deine Antworten zählen aber schon"
        }
    }

    fun resetTraining() {
        trainingStore.reset()
        rebuild(resetSelection = true)
        _message.value = "Training zurückgesetzt"
    }

    fun tuning(): Tuning = tuningStore.snapshot()

    fun updateTuning(t: Tuning) {
        tuningStore.save(t)
        rebuild(resetSelection = true) // Meme-Schwellen ändern die Zugehörigkeiten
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

    // ---------- Behalten ----------

    /** Behalten: nie wieder vorschlagen – und als Beispiel "nicht unnütz" fürs Training. */
    fun keep(ids: List<Long>) {
        if (ids.isEmpty()) return
        addLabels(ids, junk = false)
        keepStore.keep(ids)
        keptIds = keptIds + ids
        _selected.update { sel -> sel.filterNot { selKeyItemId(it) in ids.toSet() }.toSet() }
        updateKeptCount()
        computeJunk(resetSelection = false)
        _message.value = if (ids.size == 1) {
            "Keep 💚 – „Keep & Geschützte anzeigen“ holt es jederzeit zurück"
        } else {
            "${ids.size} Bilder auf Keep 💚 – „Keep & Geschützte anzeigen“ holt sie jederzeit zurück"
        }
    }

    fun isKeptItem(id: Long): Boolean = isKept(id)

    /** "Nicht mehr behalten": Bilder zählen wieder ganz normal (Antwort "behalten" wird vergessen). */
    fun release(ids: List<Long>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        keepStore.unkeep(set)
        keptIds = keptIds - set
        val releasedLabels = set.filter { labels[it] == false }.toSet()
        if (releasedLabels.isNotEmpty()) {
            trainingStore.remove(releasedLabels)
            labels = labels - releasedLabels
            _trainingStats.value = TrainingStats(labels.count { it.value }, labels.count { !it.value }, personal != null)
        }
        _selected.update { sel -> sel.filterNot { selKeyItemId(it) in set }.toSet() }
        updateKeptCount()
        computeJunk(resetSelection = false)
        _message.value = if (ids.size == 1) "Nicht mehr Keep ↩️" else "${ids.size} Bilder freigegeben ↩️"
    }

    fun setShowKept(show: Boolean) {
        _showKept.value = show
        computeJunk(resetSelection = false)
    }

    private fun updateKeptCount() {
        _keptCount.value = (keptIds + labels.filterValues { !it }.keys).size
    }

    /** Alle behaltenen Bilder freigeben (beide Arten). */
    fun resetKept() {
        release((keptIds + labels.filterValues { !it }.keys).toList())
        _message.value = "Alle Keep-Bilder freigegeben ↩️"
    }

    // ---------- Ordner ausschließen ----------

    fun setFolderExcluded(path: String, excluded: Boolean) {
        exclusions.set(path, excluded)
        if (excluded) {
            removeFromList(scored.filter { exclusions.isExcluded(it.item) }.map { it.item.id }.toSet())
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
        val byId = scored.associateBy { it.item.id }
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
            // Lernen nebenbei: Was du löschst, ist für dich unnütz.
            addLabels(currentChunk, junk = true)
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
        scored = scored.filter { it.item.id !in ids }
        _candidates.update { list -> list.filter { it.item.id !in ids } }
        _junk.update { list -> list.filter { it.item.id !in ids } }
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
        const val MIN_KEEP_FOR_OWN_FINDS = 15
        const val MAX_SIMILAR = 300
        /** Gesichter-Gruppen: etwas strenger als die Erkennung, damit Gruppen sauber bleiben. */
        const val CLUSTER_MIN = 0.5f
        const val MAX_CLUSTERS = 30
        const val MAX_CLUSTER_FACES = 3000
        /** Galerie-Gesichter, die beim Anlegen aus einem Kontakt sicher dazugenommen werden. */
        const val CONTACT_BOOTSTRAP = 0.6f
    }
}
