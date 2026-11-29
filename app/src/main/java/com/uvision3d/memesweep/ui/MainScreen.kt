package com.uvision3d.memesweep.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uvision3d.memesweep.ScanState
import com.uvision3d.memesweep.ScanViewModel
import com.uvision3d.memesweep.data.Candidate
import com.uvision3d.memesweep.data.Category

@Composable
fun MainScreen(vm: ScanViewModel) {
    val scanState by vm.scanState.collectAsStateWithLifecycle()
    val candidates by vm.candidates.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    var openCategory by rememberSaveable { mutableStateOf<Category?>(null) }
    var showFolders by rememberSaveable { mutableStateOf(false) }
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

    val cat = openCategory
    if (showFolders) {
        BackHandler { showFolders = false }
        FoldersScreen(folders, onBack = { showFolders = false }, onToggle = vm::setFolderExcluded)
    } else if (cat != null) {
        BackHandler { openCategory = null }
        ReviewScreen(
            category = cat,
            candidates = candidates.filter { it.category == cat },
            selected = selected,
            snackbar = snackbar,
            onBack = { openCategory = null },
            onToggle = vm::toggle,
            onSelectAll = { vm.selectAll(cat, it) },
            onKeep = { vm.keepSelected(cat) },
            onTrash = { vm.trashSelected(cat) },
            onKeepOne = { vm.keep(listOf(it.item.id)) },
            onExcludeFolder = vm::excludeFolderOf,
        )
    } else {
        HomeScreen(
            scanState = scanState,
            candidates = candidates,
            selected = selected,
            snackbar = snackbar,
            onRescan = vm::scan,
            onResetKept = vm::resetKept,
            keptCount = vm.keptCount(),
            onOpen = { openCategory = it },
            onFolders = { showFolders = true },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    scanState: ScanState,
    candidates: List<Candidate>,
    selected: Set<Long>,
    snackbar: SnackbarHostState,
    onRescan: () -> Unit,
    onResetKept: () -> Unit,
    keptCount: Int,
    onOpen: (Category) -> Unit,
    onFolders: () -> Unit,
) {
    val context = LocalContext.current
    var canManage by remember { mutableStateOf(MediaStore.canManageMedia(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canManage = MediaStore.canManageMedia(context) }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MemeSweep 🧹") },
                actions = {
                    IconButton(onClick = onRescan, enabled = scanState !is ScanState.Scanning) {
                        Icon(Icons.Default.Refresh, contentDescription = "Neu scannen")
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Mehr")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("📁 Ordner ausschließen") },
                            onClick = { menuOpen = false; onFolders() },
                        )
                        DropdownMenuItem(
                            text = { Text("Behalten-Liste leeren ($keptCount)") },
                            onClick = { menuOpen = false; onResetKept() },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SummaryCard(scanState, candidates, selected) }

            // Während eines Re-Scans bleiben die bisherigen Ergebnisse sichtbar.
            if (scanState is ScanState.Done || candidates.isNotEmpty()) {
                items(Category.entries) { category ->
                    val list = candidates.filter { it.category == category }
                    CategoryCard(category, list, selected) { onOpen(category) }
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
                    "🛡️ Favoriten werden nie angezeigt. Bilder mit QR-/Barcodes (Tickets, Bordkarten) " +
                        "und Screenshots der letzten 7 Tage werden nie vorausgewählt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(scanState: ScanState, candidates: List<Candidate>, selected: Set<Long>) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            when (scanState) {
                is ScanState.Idle -> Text("Bereit zum Scannen")
                is ScanState.Scanning -> {
                    Text(scanState.phase, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    if (scanState.total > 0) {
                        LinearProgressIndicator(
                            progress = { scanState.done.toFloat() / scanState.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("${scanState.done} / ${scanState.total}", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                is ScanState.Done -> {
                    val bytes = candidates.filter { it.item.id in selected }.sumOf { it.item.sizeBytes }
                    Text(
                        Formatter.formatShortFileSize(context, bytes),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Text("können weg (aktuelle Auswahl)")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${scanState.totalImages} Bilder gescannt · ${candidates.size} Kandidaten",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: Category,
    list: List<Candidate>,
    selected: Set<Long>,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, list.sumOf { it.item.sizeBytes })
    val sel = list.count { it.item.id in selected }
    val important = list.count { it.importantReason != null }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(category.emoji, style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(category.title, style = MaterialTheme.typography.titleMedium)
                Text("${list.size} Bilder · $size · $sel ausgewählt")
                if (important > 0) {
                    Text("🛡️ $important mit QR-/Barcode geschützt", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    category.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onClick, enabled = list.isNotEmpty()) { Text("Prüfen") }
        }
    }
}
