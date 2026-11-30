package com.uvision3d.memesweep.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uvision3d.memesweep.ScanViewModel
import com.uvision3d.memesweep.UpdateState
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category

private enum class Tab(val label: String, val icon: ImageVector) {
    CLEANUP("Aufräumen", KashIcons.Trash),
    BROWSE("Stöbern", KashIcons.Search),
    TRAIN("Trainieren", KashIcons.Book),
    SETTINGS("Einstellungen", KashIcons.Settings),
}

@Composable
fun MainScreen(vm: ScanViewModel) {
    val scanState by vm.scanState.collectAsStateWithLifecycle()
    val candidates by vm.candidates.collectAsStateWithLifecycle()
    val junk by vm.junk.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val queue by vm.trainingQueue.collectAsStateWithLifecycle()
    val stats by vm.trainingStats.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val junkCategories by vm.junkCategories.collectAsStateWithLifecycle()
    val installIntent by vm.installIntent.collectAsStateWithLifecycle()
    val justUpdated by vm.justUpdated.collectAsStateWithLifecycle()
    val preselectEnabled by vm.preselectEnabled.collectAsStateWithLifecycle()
    val showKept by vm.showKept.collectAsStateWithLifecycle()
    val keptCount by vm.keptCount.collectAsStateWithLifecycle()
    val protectCategories by vm.protectCategories.collectAsStateWithLifecycle()
    val hiddenProtected by vm.hiddenProtected.collectAsStateWithLifecycle()
    val persons by vm.persons.collectAsStateWithLifecycle()
    val trainCategories by vm.trainCategories.collectAsStateWithLifecycle()
    val faceClusters by vm.faceClusters.collectAsStateWithLifecycle()

    // Sind nur behaltene Bilder ausgewählt, wird "Keep" zu "Freigeben".
    fun onlyKeptSelected(list: List<Candidate>): Boolean {
        val ids = vm.selectedIds(list)
        return ids.isNotEmpty() && ids.all(vm::isKeptItem)
    }
    fun keepLabelFor(list: List<Candidate>) = if (onlyKeptSelected(list)) "Freigeben" else "Keep"
    fun keepOrRelease(list: List<Candidate>) {
        if (onlyKeptSelected(list)) vm.release(vm.selectedIds(list)) else vm.keepSelected(list)
    }

    var tab by rememberSaveable { mutableStateOf(Tab.CLEANUP) }
    // Stöbern: mehrere Kategorien gleichzeitig anzeigen (als Namen gespeichert, übersteht Drehen/Tab-Wechsel).
    var browseNames by rememberSaveable { mutableStateOf(listOf<String>()) }
    val browseCategories = remember(browseNames) { browseNames.mapNotNull { n -> Category.entries.firstOrNull { it.name == n } }.toSet() }
    var showFolders by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Candidate?>(null) }
    var confirmDelete by remember { mutableStateOf<List<Candidate>?>(null) }
    var similarSource by remember { mutableStateOf<Candidate?>(null) }
    var personsOpen by rememberSaveable { mutableStateOf(false) }
    var personPhotosId by rememberSaveable { mutableStateOf<String?>(null) }
    var similarLevel by rememberSaveable { mutableStateOf(Similarity.VERY) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val counts = remember(candidates) { candidates.groupingBy { it.category }.eachCount() }

    // Für die Fortschritts-Benachrichtigung des Hintergrund-Scans (Android 13+).
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }
    // Update-Installer aus der sichtbaren Activity öffnen (zuverlässiger als aus dem Hintergrund).
    LaunchedEffect(installIntent) {
        installIntent?.let {
            try {
                context.startActivity(it)
                vm.installLaunched()
            } catch (e: Exception) {
                vm.installLaunchFailed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
    // Zurück in der App (z. B. nach dem Installer) → Update-Status neu laden.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (update !is UpdateState.Downloading) vm.checkForUpdate(manual = false)
    }

    if (showFolders) BackHandler { showFolders = false }
    else if (tab != Tab.CLEANUP) BackHandler { tab = Tab.CLEANUP }

    Scaffold(
        containerColor = Ios.colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { TabBar(tab) { new -> tab = new; showFolders = false } },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            when (tab) {
                Tab.CLEANUP -> CleanupTab(
                    scanState = scanState,
                    junk = junk,
                    selected = selected,
                    junkCategories = junkCategories,
                    counts = counts,
                    update = update,
                    installedVersion = vm.installedVersion(),
                    onInstallUpdate = vm::installUpdate,
                    onToggleCategory = vm::setJunkCategory,
                    onToggle = vm::toggle,
                    onSelectAll = { vm.selectAll(junk, it) },
                    onPreview = { preview = it },
                    onKeepSelected = { keepOrRelease(junk) },
                    keepLabel = keepLabelFor(junk),
                    onDeleteSelected = { confirmDelete = junk },
                    onRescan = vm::scan,
                    justUpdated = justUpdated,
                    onDismissJustUpdated = vm::dismissJustUpdated,
                    preselectEnabled = preselectEnabled,
                    onPreselectChange = vm::setPreselectEnabled,
                    showKept = showKept,
                    keptCount = keptCount,
                    onShowKeptChange = vm::setShowKept,
                    protectCategories = protectCategories,
                    hiddenProtected = hiddenProtected,
                    onToggleProtect = vm::setProtectCategory,
                    personsProtected = persons.count { it.person.protect },
                    onOpenPersons = { personsOpen = true },
                )
                Tab.BROWSE -> BrowseTab(
                    candidates = candidates,
                    counts = counts,
                    shownCategories = browseCategories,
                    onToggleCategory = { cat, on ->
                        browseNames = if (on) browseNames + cat.name else browseNames - cat.name
                    },
                    selected = selected,
                    onToggle = vm::toggle,
                    onSelectAll = { list, on -> vm.selectAll(list, on) },
                    onPreview = { preview = it },
                    onKeepSelected = { keepOrRelease(it) },
                    onDeleteSelected = { confirmDelete = it },
                    keepLabelFor = { keepLabelFor(it) },
                )
                Tab.TRAIN -> TrainTab(
                    queue = queue,
                    stats = stats,
                    onLabel = { id, isJunk -> vm.label(id, isJunk) },
                    onApply = vm::applyTraining,
                    trainCategories = trainCategories,
                    counts = counts,
                    onToggleTrainCategory = vm::setTrainCategory,
                )
                Tab.SETTINGS -> if (showFolders) {
                    FoldersScreen(folders, onBack = { showFolders = false }, onToggle = vm::setFolderExcluded)
                } else {
                    SettingsTab(
                        tuning = vm.tuning(),
                        stats = stats,
                        keptCount = keptCount,
                        excludedFolders = folders.count { it.excluded },
                        update = update,
                        installedVersion = vm.installedVersion(),
                        onTuning = vm::updateTuning,
                        onResetTuning = vm::resetTuning,
                        onFolders = { showFolders = true },
                        onResetKept = vm::resetKept,
                        onResetTraining = vm::resetTraining,
                        onRescan = vm::scan,
                        onCheckUpdate = { vm.checkForUpdate(manual = true) },
                        onInstallUpdate = vm::installUpdate,
                        personsCount = persons.size,
                        onPersons = { personsOpen = true },
                    )
                }
            }
        }
    }

    // Grüner Streifen hinter der Statusleiste, damit die weißen Symbole beim Scrollen lesbar bleiben.
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Ios.colors.headerTop))

    // 👤 Personen (über dem aktuellen Tab), darüber ggf. die Fotos einer Person.
    if (personsOpen) {
        BackHandler { personsOpen = false }
        Box(Modifier.fillMaxSize()) {
            PersonsScreen(
                persons = persons,
                clusters = faceClusters,
                backLabel = if (tab == Tab.SETTINGS) "Einstellungen" else "Aufräumen",
                onBack = { personsOpen = false },
                onProtect = vm::setPersonProtect,
                onOpenPerson = { personPhotosId = it },
                onNameCluster = { c, name, existing -> vm.nameCluster(c, name, existing) },
                loadContacts = { vm.contactsWithPhotos() },
                onAddContact = vm::addPersonFromContact,
                onLinkCluster = vm::linkClusterToContact,
                onDeletePerson = vm::deletePerson,
                isContactAdded = vm::isContactAdded,
            )
        }
    }
    personPhotosId?.let { id ->
        val info = persons.firstOrNull { it.person.id == id }
        if (info == null) {
            personPhotosId = null
        } else {
            val photos = remember(id, persons, candidates) { vm.photosOf(id) }
            BackHandler { personPhotosId = null }
            Box(Modifier.fillMaxSize()) {
                PersonPhotosScreen(
                    name = info.person.name,
                    photos = photos,
                    selected = selected,
                    onBack = { personPhotosId = null },
                    onToggle = vm::toggle,
                    onPreview = { preview = it },
                    onRename = { vm.renamePerson(id, it) },
                    onDelete = { vm.deletePerson(id); personPhotosId = null },
                )
            }
        }
    }

    // 🔍 "Ähnliche Bilder" liegt über dem aktuellen Tab (aus jeder Vorschau erreichbar).
    similarSource?.let { source ->
        val results = remember(source, similarLevel, candidates) { vm.similarTo(source, similarLevel.min) }
        BackHandler { similarSource = null }
        Box(Modifier.fillMaxSize()) {
            SimilarScreen(
                results = results,
                level = similarLevel,
                selected = selected,
                onLevel = { similarLevel = it },
                onBack = { similarSource = null },
                onToggle = vm::toggle,
                onSelectAll = { vm.selectAll(results, it) },
                onPreview = { preview = it },
                onKeepSelected = { keepOrRelease(results) },
                keepLabel = keepLabelFor(results),
                onDeleteSelected = { confirmDelete = results },
            )
        }
    }

    preview?.let { cand ->
        PhotoSheet(
            cand = cand,
            onDismiss = { preview = null },
            kept = vm.isKeptItem(cand.item.id),
            onKeep = {
                preview = null
                if (vm.isKeptItem(cand.item.id)) vm.release(listOf(cand.item.id)) else vm.keep(listOf(cand.item.id))
            },
            onJunk = { preview = null; vm.label(cand.item.id, junk = true, applyNow = true) },
            onExcludeFolder = { preview = null; vm.excludeFolderOf(cand) },
            onSimilar = { preview = null; similarSource = cand },
        )
    }

    confirmDelete?.let { list ->
        val n = vm.selectedIds(list).size
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Ios.colors.elevated,
            titleContentColor = Ios.colors.label,
            textContentColor = Ios.colors.secondaryLabel,
            title = { Text("$n ${if (n == 1) "Bild" else "Bilder"} in den Trash?") },
            text = { Text("Sie landen im Papierkorb und sind dort ca. 30 Tage wiederherstellbar.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; vm.trashSelected(list) }) {
                    Text("Trash", color = Ios.colors.red, style = MaterialTheme.typography.titleMedium)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("Abbrechen", color = Ios.colors.accentDark, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
}

/** Tab-Leiste nur mit Icons (wie in der Referenz): aktiver Tab in Teal, sonst Grau. */
@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    Column {
        HorizontalDivider(thickness = 1.dp, color = Ios.colors.separator)
        NavigationBar(containerColor = Ios.colors.card, tonalElevation = 0.dp, modifier = Modifier.height(72.dp + navBottom())) {
            Tab.entries.forEach { t ->
                NavigationBarItem(
                    selected = t == current,
                    onClick = { onSelect(t) },
                    icon = { Icon(t.icon, contentDescription = t.label, modifier = Modifier.size(27.dp)) },
                    alwaysShowLabel = false,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Ios.colors.accent,
                        unselectedIconColor = Ios.colors.inactiveIcon,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}

@Composable
private fun navBottom() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
