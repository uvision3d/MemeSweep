package com.uvision3d.memesweep.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uvision3d.memesweep.ScanState
import com.uvision3d.memesweep.ScanViewModel
import com.uvision3d.memesweep.TrainingStats
import com.uvision3d.memesweep.UpdateState
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category
import com.uvision3d.memesweep.data.Group
import com.uvision3d.memesweep.data.selKey

private enum class Screen { HOME, REVIEW, JUNK, FOLDERS, TRAINING, TUNING }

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
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var openCategory by rememberSaveable { mutableStateOf<Category?>(null) }
    val snackbar = remember { SnackbarHostState() }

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
    val context = LocalContext.current
    val installIntent by vm.installIntent.collectAsStateWithLifecycle()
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

    // Nach dem Installer-Dialog zurück in der App → Update-Status (inkl. evtl. Fehler) neu laden.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (update !is UpdateState.Downloading) vm.checkForUpdate(manual = false)
    }

    val back = { screen = Screen.HOME }
    if (screen != Screen.HOME) BackHandler { back() }
    val markJunk: (Candidate) -> Unit = { vm.label(it.item.id, junk = true, applyNow = true) }

    when (screen) {
        Screen.FOLDERS -> FoldersScreen(folders, onBack = back, onToggle = vm::setFolderExcluded)
        Screen.TRAINING -> TrainingScreen(
            queue = queue,
            stats = stats,
            snackbar = snackbar,
            onLabel = { id, isJunk -> vm.label(id, isJunk) },
            onDone = { vm.applyTraining(); back() },
            onReset = vm::resetTraining,
        )
        Screen.TUNING -> TuningScreen(
            initial = vm.tuning(),
            onBack = back,
            onApply = { vm.updateTuning(it); back() },
            onReset = { vm.resetTuning(); back() },
        )
        Screen.REVIEW -> {
            val cat = openCategory ?: Category.MEME
            val list = remember(candidates, cat) { candidates.filter { it.category == cat } }
            ReviewScreen(
                title = "${cat.emoji} ${cat.title}",
                candidates = list,
                selected = selected,
                snackbar = snackbar,
                onBack = back,
                onToggle = vm::toggle,
                onSelectAll = { vm.selectAll(list, it) },
                onKeep = { vm.keepSelected(list) },
                onTrash = { vm.trashSelected(list) },
                onKeepOne = { vm.keep(listOf(it.item.id)) },
                onExcludeFolder = vm::excludeFolderOf,
                onMarkJunk = markJunk,
                emptyText = "Keine Bilder in dieser Kategorie ✨",
            )
        }
        Screen.JUNK -> ReviewScreen(
            title = "🗑️ Unnütze Bilder",
            candidates = junk,
            selected = selected,
            snackbar = snackbar,
            onBack = back,
            onToggle = vm::toggle,
            onSelectAll = { vm.selectAll(junk, it) },
            onKeep = { vm.keepSelected(junk) },
            onTrash = { vm.trashSelected(junk) },
            onKeepOne = { vm.keep(listOf(it.item.id)) },
            onExcludeFolder = vm::excludeFolderOf,
            onMarkJunk = markJunk,
            emptyText = if (junkCategories.isEmpty()) "Hak oben an, was für dich unnütz ist ☝️" else "Nichts Unnützes gefunden ✨",
            header = {
                JunkFilter(
                    selected = junkCategories,
                    counts = remember(candidates) { candidates.groupingBy { it.category }.eachCount() },
                    onToggle = vm::setJunkCategory,
                )
            },
        )
        Screen.HOME -> HomeScreen(
            scanState = scanState,
            candidates = candidates,
            junk = junk,
            selected = selected,
            stats = stats,
            snackbar = snackbar,
            onRescan = vm::scan,
            onResetKept = vm::resetKept,
            keptCount = vm.keptCount(),
            onOpen = { openCategory = it; screen = Screen.REVIEW },
            onNavigate = { screen = it },
            update = update,
            installedVersion = vm.installedVersion(),
            onInstallUpdate = vm::installUpdate,
            onCheckUpdate = { vm.checkForUpdate(manual = true) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    scanState: ScanState,
    candidates: List<Candidate>,
    junk: List<Candidate>,
    selected: Set<Long>,
    stats: TrainingStats,
    snackbar: SnackbarHostState,
    onRescan: () -> Unit,
    onResetKept: () -> Unit,
    keptCount: Int,
    onOpen: (Category) -> Unit,
    onNavigate: (Screen) -> Unit,
    update: UpdateState,
    installedVersion: String,
    onInstallUpdate: () -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val context = LocalContext.current
    var canManage by remember { mutableStateOf(MediaStore.canManageMedia(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canManage = MediaStore.canManageMedia(context) }
    var menuOpen by remember { mutableStateOf(false) }
    val counts = remember(candidates) { candidates.groupingBy { it.category }.eachCount() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("MemeSweep 🧹")
                        Text(
                            "v$installedVersion",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRescan, enabled = scanState !is ScanState.Scanning) {
                        Icon(Icons.Default.Refresh, contentDescription = "Neu scannen")
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Mehr")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("🎯 Training") },
                            onClick = { menuOpen = false; onNavigate(Screen.TRAINING) },
                        )
                        DropdownMenuItem(
                            text = { Text("🎚️ Feinjustieren") },
                            onClick = { menuOpen = false; onNavigate(Screen.TUNING) },
                        )
                        DropdownMenuItem(
                            text = { Text("📁 Ordner ausschließen") },
                            onClick = { menuOpen = false; onNavigate(Screen.FOLDERS) },
                        )
                        DropdownMenuItem(
                            text = { Text("Behalten-Liste leeren ($keptCount)") },
                            onClick = { menuOpen = false; onResetKept() },
                        )
                        DropdownMenuItem(
                            text = { Text("⬆️ Nach Updates suchen (v$installedVersion)") },
                            onClick = { menuOpen = false; onCheckUpdate() },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (update !is UpdateState.None) {
                item { UpdateCard(update, installedVersion, onInstallUpdate) }
            }
            item {
                JunkHero(
                    scanState = scanState,
                    junk = junk,
                    selected = selected,
                    onOpen = { onNavigate(Screen.JUNK) },
                )
            }

            if (scanState is ScanState.Done || candidates.isNotEmpty()) {
                item {
                    TrainingCard(stats, onTrain = { onNavigate(Screen.TRAINING) }, onTune = { onNavigate(Screen.TUNING) })
                }
                item {
                    Text(
                        "Stöbern nach Kategorie",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                for (group in Group.entries) {
                    item { CategoryChips(group, counts, onOpen) }
                }
            }

            if (!canManage) {
                item {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("⚡ Löschen ohne Extra-Popup", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Mit der Berechtigung „Medienverwaltung“ fragt Android nicht jedes Mal " +
                                    "nach. MemeSweep fragt dich trotzdem immer vorher selbst.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA)
                                        .setData(Uri.parse("package:${context.packageName}"))
                                )
                            }) { Text("Aktivieren") }
                        }
                    }
                }
            }

            item {
                Text(
                    "🛡️ Favoriten werden nie angezeigt. Bilder mit QR-/Barcode, Ausweise und Kinderfotos " +
                        "werden nie vorausgewählt. Kamerafotos nur, wenn du es beim Feinjustieren erlaubst.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Die Hauptkarte: Scan-Fortschritt bzw. wie viel Unnützes gefunden wurde. */
@Composable
private fun JunkHero(scanState: ScanState, junk: List<Candidate>, selected: Set<Long>, onOpen: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            if (scanState is ScanState.Scanning) {
                Text(scanState.phase, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                if (scanState.total > 0) {
                    LinearProgressIndicator(
                        progress = { scanState.done.toFloat() / scanState.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${scanState.done} / ${scanState.total} · läuft auch im Hintergrund weiter",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(16.dp))
            }
            if (scanState is ScanState.Idle && junk.isEmpty()) {
                Text("Wird sortiert…")
            } else {
                JunkSummary(scanState, junk, selected, onOpen)
            }
        }
    }
}

@Composable
private fun JunkSummary(scanState: ScanState, junk: List<Candidate>, selected: Set<Long>, onOpen: () -> Unit) {
    val context = LocalContext.current
    Column {
            val total = junk.sumOf { it.item.sizeBytes }
            val sel = junk.filter { it.selKey in selected }
            Text("🗑️ ${junk.size} unnütze Bilder", style = MaterialTheme.typography.headlineSmall)
            Text(
                "${Formatter.formatShortFileSize(context, total)} insgesamt · " +
                    "${sel.size} vorausgewählt (${Formatter.formatShortFileSize(context, sel.sumOf { it.item.sizeBytes })})",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (scanState is ScanState.Done) {
                Text(
                    "von ${scanState.totalImages} Bildern in der Galerie",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text("Ansehen & aufräumen") }
    }
}

@Composable
private fun TrainingCard(stats: TrainingStats, onTrain: () -> Unit, onTune: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("🧠 Bring der App bei, was für dich unnütz ist", style = MaterialTheme.typography.titleMedium)
            Text(
                if (stats.personalActive) {
                    "Dein persönliches Modell ist aktiv (${stats.junk} unnütz / ${stats.keep} behalten). " +
                        "Jedes Löschen und Behalten macht es besser."
                } else {
                    "Sag bei ein paar Bildern „unnütz“ oder „behalten“ – ab 5 pro Sorte lernt die App mit. " +
                        "Löschen und Behalten zählen automatisch mit (${stats.junk} / ${stats.keep})."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onTrain) { Text("🎯 Trainieren") }
                FilledTonalButton(onClick = onTune) { Text("🎚️ Feinjustieren") }
            }
        }
    }
}

/** Kategorien einer Gruppe als Chips – zum Stöbern. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(group: Group, counts: Map<Category, Int>, onOpen: (Category) -> Unit) {
    Column {
        Text(group.title, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Category.entries.filter { it.group == group }.forEach { cat ->
                val n = counts[cat] ?: 0
                AssistChip(
                    onClick = { onOpen(cat) },
                    enabled = n > 0,
                    label = { Text("${cat.emoji} ${cat.title} ($n)") },
                )
            }
        }
    }
}

/** Häkchen-Chips: welche Kategorien gelten als "unnütz". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JunkFilter(selected: Set<Category>, counts: Map<Category, Int>, onToggle: (Category, Boolean) -> Unit) {
    Column(Modifier.padding(8.dp)) {
        Text("Was ist für dich unnütz?", style = MaterialTheme.typography.titleMedium)
        Text(
            "Sortiert nach Unnütz-Score. Dein Training schlägt zusätzlich Bilder außerhalb dieser Kategorien vor. " +
                "Lang drücken = Vorschau mit Begründung.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (group in Group.entries) {
            Text(group.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Category.entries.filter { it.group == group && !it.protect }.forEach { cat ->
                    val on = cat in selected
                    FilterChip(
                        selected = on,
                        onClick = { onToggle(cat, !on) },
                        label = { Text("${cat.emoji} ${cat.title} (${counts[cat] ?: 0})") },
                    )
                }
            }
        }
    }
}
