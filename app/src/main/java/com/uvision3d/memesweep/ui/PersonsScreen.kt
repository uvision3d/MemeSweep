package com.uvision3d.memesweep.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.uvision3d.memesweep.ContactInfo
import com.uvision3d.memesweep.FaceCluster
import com.uvision3d.memesweep.PersonInfo
import com.uvision3d.memesweep.data.Candidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Runder Gesichts-Ausschnitt aus einem Bild ([box] relativ 0..1). */
@Composable
fun FaceAvatar(uri: String?, box: RectF?, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri, box) {
        value = withContext(Dispatchers.IO) {
            if (uri == null) return@withContext null
            try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    // Auf ~640 px verkleinert dekodieren und nur das Gesicht (+ Rand) ausschneiden.
                    val scale = minOf(1f, 640f / max(info.size.width, info.size.height))
                    val w = (info.size.width * scale).roundToInt().coerceAtLeast(1)
                    val h = (info.size.height * scale).roundToInt().coerceAtLeast(1)
                    d.setTargetSize(w, h)
                    if (box != null) {
                        val side = max(box.width() * w, box.height() * h) * 1.4f
                        val cx = box.centerX() * w
                        val cy = box.centerY() * h
                        d.crop = Rect(
                            (cx - side / 2).roundToInt().coerceIn(0, w - 1),
                            (cy - side / 2).roundToInt().coerceIn(0, h - 1),
                            (cx + side / 2).roundToInt().coerceIn(1, w),
                            (cy + side / 2).roundToInt().coerceIn(1, h),
                        )
                    }
                }.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(
        modifier.size(size).clip(CircleShape).background(Ios.colors.fill),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("👤", style = MaterialTheme.typography.titleLarge)
        }
    }
}

/**
 * 👤 Personen: benannte Personen (schützen an/aus, Fotos prüfen), unbenannte Gesichts-Gruppen
 * aus der Galerie zum Benennen, und "Aus Kontakten hinzufügen".
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PersonsScreen(
    persons: List<PersonInfo>,
    clusters: List<FaceCluster>,
    backLabel: String,
    onBack: () -> Unit,
    onProtect: (String, Boolean) -> Unit,
    onOpenPerson: (String) -> Unit,
    onNameCluster: (FaceCluster, String, String?) -> Unit,
    loadContacts: suspend () -> List<ContactInfo>,
    onAddContact: (ContactInfo) -> Unit,
    onDeletePerson: (String) -> Unit = {},
    isContactAdded: (ContactInfo) -> Boolean = { false },
    onLinkCluster: (FaceCluster, ContactInfo) -> Unit = { _, _ -> },
) {
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PersonInfo?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var naming by remember { mutableStateOf<FaceCluster?>(null) }
    var contacts by remember { mutableStateOf<List<ContactInfo>?>(null) }
    // Gesichts-Gruppe, die gerade mit einem Kontakt verknüpft wird (Kontaktliste im Verknüpfen-Modus).
    var linking by remember { mutableStateOf<FaceCluster?>(null) }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) scope.launch { contacts = loadContacts() }
    }
    fun openContacts() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            scope.launch { contacts = loadContacts() }
        } else {
            contactsPermission.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    Column(Modifier.fillMaxSize().background(Ios.colors.background)) {
        NavBar(title = "Personen", backLabel = backLabel, onBack = onBack) {
            TextAction(if (editing) "Fertig" else "Bearbeiten", enabled = persons.isNotEmpty() || editing) { editing = !editing }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item { PageIntro("Schütze Fotos von bestimmten Menschen. Die App erkennt Gesichter direkt auf deinem Handy: Benenne unten eine Gesichts-Gruppe oder wähle einen Kontakt. Fotos geschützter Personen erscheinen nie als unnütz.") }
            item {
                SectionHeader("Deine Personen")
                InsetGroup {
                    if (persons.isEmpty()) {
                        GroupRow("Noch keine – benenne unten ein Gesicht oder nimm einen Kontakt")
                    }
                    persons.forEachIndexed { i, info ->
                        if (i > 0) RowDivider(inset = 72)
                        val p = info.person
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth()
                                .clickable { if (editing) deleting = info else onOpenPerson(p.id) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (editing) {
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape).background(Ios.colors.red)
                                        .clickable { deleting = info },
                                    contentAlignment = Alignment.Center,
                                ) { Text("−", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium) }
                                Spacer(Modifier.width(12.dp))
                            }
                            FaceAvatar(p.coverUri, p.coverBox, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, color = Ios.colors.label)
                                Text(
                                    "${info.photoCount} Fotos · ${p.embeddings.size} Vorlagen" + (if (p.contactId != null) " · 📇" else "") +
                                        if (p.protect) " · 🛡️" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Ios.colors.secondaryLabel,
                                )
                            }
                            if (editing) {
                                TextAction("Entfernen", color = Ios.colors.red) { deleting = info }
                            } else {
                                IosSwitch(p.protect) { onProtect(p.id, it) }
                            }
                        }
                    }
                }
                SectionFooter(
                    if (editing) "Entfernen löscht nur die Person aus Kash – deine Fotos und Kontakte bleiben."
                    else "Tippe auf eine Person, um zu prüfen, auf welchen Fotos sie erkannt wird. Entfernen: „Bearbeiten“ oben rechts.",
                )
            }
            item {
                Spacer(Modifier.height(12.dp))
                InsetGroup {
                    GroupRow(
                        "Aus Kontakten hinzufügen",
                        subtitle = "Profilbild als Vorlage – ohne Bild: unten ein Gesicht verknüpfen",
                        emoji = "📇",
                        emojiTint = Ios.colors.accent.copy(alpha = 0.2f),
                        chevron = true,
                        onClick = ::openContacts,
                    )
                }
            }
            item {
                SectionHeader("Gesichter in deiner Galerie")
                if (clusters.isEmpty()) {
                    SectionFooter("Noch keine Gesichter-Gruppen – nach dem nächsten Scan erscheinen sie hier.")
                } else {
                    FlowRow(
                        Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        clusters.forEach { c ->
                            val (item, face) = c.members.first()
                            Column(
                                Modifier.width(76.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable { naming = c },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                FaceAvatar(item.uri.toString(), face.box, 68.dp)
                                Text("${c.members.size} Fotos", style = MaterialTheme.typography.labelMedium, color = Ios.colors.secondaryLabel)
                            }
                        }
                    }
                    SectionFooter("Tippe auf ein Gesicht, um es zu benennen oder mit einem Kontakt zu verknüpfen. Jede Zuordnung ist eine neue Vorlage – so erkennt Kash die Person immer besser. Alles bleibt auf deinem Handy.")
                }
            }
        }
    }

    deleting?.let { info ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Ios.colors.elevated,
            titleContentColor = Ios.colors.label,
            textContentColor = Ios.colors.secondaryLabel,
            icon = { FaceAvatar(info.person.coverUri, info.person.coverBox, 64.dp) },
            title = { Text("${info.person.name} entfernen?") },
            text = { Text("Fotos von ${info.person.name} sind dann nicht mehr geschützt. Deine Fotos und Kontakte bleiben unverändert.") },
            confirmButton = {
                TextButton(onClick = { onDeletePerson(info.person.id); deleting = null }) {
                    Text("Entfernen", color = Ios.colors.red, style = MaterialTheme.typography.titleMedium)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Abbrechen", color = Ios.colors.accent) } },
        )
    }

    naming?.let { cluster ->
        var name by remember(cluster.id) { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { naming = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Ios.colors.card,
            contentColor = Ios.colors.label,
        ) {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 640.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    FaceAvatar(cluster.members.first().first.uri.toString(), cluster.members.first().second.box, 84.dp)
                    Text("Wer ist das?", style = MaterialTheme.typography.titleLarge, color = Ios.colors.label, modifier = Modifier.padding(top = 10.dp))
                    Text("${cluster.members.size} Fotos in dieser Gruppe", style = MaterialTheme.typography.bodySmall, color = Ios.colors.secondaryLabel)
                    // Weitere Gesichter der Gruppe – zum Prüfen, ob wirklich immer dieselbe Person drauf ist.
                    androidx.compose.foundation.layout.Row(
                        Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        cluster.members.drop(1).take(6).forEach { (item, face) -> FaceAvatar(item.uri.toString(), face.box, 40.dp) }
                    }
                }
                item {
                    IosButton(
                        "📇  Mit Kontakt verknüpfen",
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    ) { linking = cluster; naming = null; openContacts() }
                    Text(
                        "Der Kontakt bekommt diese Gesichter als Vorlage – Kash lernt ihn so besser zu erkennen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Ios.colors.secondaryLabel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        placeholder = { Text("…oder Namen eingeben, z. B. Ich, Mama") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                    IosButton(
                        "🛡️  Als neue Person schützen",
                        filled = false,
                        enabled = name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) { onNameCluster(cluster, name, null); naming = null }
                }
                if (persons.isNotEmpty()) {
                    item {
                        Text(
                            "…oder gehört zu",
                            style = MaterialTheme.typography.titleMedium,
                            color = Ios.colors.label,
                            modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp),
                        )
                    }
                    items(persons, key = { it.person.id }) { info ->
                        val p = info.person
                        androidx.compose.foundation.layout.Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onNameCluster(cluster, p.name, p.id); naming = null }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FaceAvatar(p.coverUri, p.coverBox, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, color = Ios.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${p.embeddings.size} Vorlagen" + if (p.contactId != null) " · 📇 Kontakt" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Ios.colors.secondaryLabel,
                                )
                            }
                            Text("+ ${cluster.members.size}", style = MaterialTheme.typography.labelLarge, color = Ios.colors.accentDark)
                        }
                    }
                }
            }
        }
    }

    contacts?.let { list ->
        val link = linking
        ModalBottomSheet(
            onDismissRequest = { contacts = null; linking = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Ios.colors.background,
            contentColor = Ios.colors.label,
        ) {
            Text(
                if (link != null) "Mit welchem Kontakt verknüpfen?" else "Kontakt wählen",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (link != null) {
                Text(
                    "${link.members.size} Gesichter werden diesem Kontakt als Vorlage zugeordnet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ios.colors.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (list.isEmpty()) {
                Text(
                    "Keine Kontakte gefunden.",
                    color = Ios.colors.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
            var query by remember { mutableStateOf("") }
            val shown = remember(list, query) {
                val q = query.trim()
                if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("🔍 Suchen (${list.size} Kontakte)") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().height(520.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(shown, key = { it.id }) { c ->
                    val added = isContactAdded(c)
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = link != null || !added) {
                                if (link != null) onLinkCluster(link, c) else onAddContact(c)
                                contacts = null
                                linking = null
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .then(if (added && link == null) Modifier.alpha(0.45f) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (c.photoUri != null) {
                            FaceAvatar(c.photoUri.toString(), null, 40.dp)
                        } else {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(Ios.colors.accentTint), contentAlignment = Alignment.Center) {
                                Text(c.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = Ios.colors.accentDark)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            c.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (added) {
                            Text(
                                if (link != null) "schon da · Fotos dazu" else "✓ bereits hinzugefügt",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (link != null) Ios.colors.accentDark else Ios.colors.secondaryLabel,
                            )
                        } else if (c.photoUri == null && link == null) {
                            Text("kein Profilbild", style = MaterialTheme.typography.bodySmall, color = Ios.colors.tertiaryLabel)
                        }
                    }
                }
            }
        }
    }
}

/** Fotos, auf denen eine Person erkannt wird – zum Prüfen und Korrigieren. */
@Composable
fun PersonPhotosScreen(
    name: String,
    photos: List<Candidate>,
    selected: Set<Long>,
    onBack: () -> Unit,
    onToggle: (Candidate) -> Unit,
    onPreview: (Candidate) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Ios.colors.background)) {
        NavBar(title = name, backLabel = "Personen", onBack = onBack) {
            TextAction("Umbenennen") { renaming = true }
        }
        PhotoGrid(
            candidates = photos,
            selected = selected,
            selectionMode = false,
            onToggle = onToggle,
            onPreview = onPreview,
            emptyText = "Auf keinem Foto erkannt.",
            header = {
                fullItem("info") {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "${photos.size} Fotos, auf denen $name erkannt wird – sortiert nach Ähnlichkeit. " +
                                "Falsche Treffer? Schieb in den Einstellungen „Gesichter: gleiche Person ab“ höher.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ios.colors.secondaryLabel,
                        )
                        TextAction("Person entfernen", color = Ios.colors.red) { confirmDelete = true }
                    }
                }
            },
        )
    }
    if (renaming) {
        var text by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            containerColor = Ios.colors.elevated,
            titleContentColor = Ios.colors.label,
            title = { Text("Umbenennen") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(text); renaming = false }) { Text("Fertig", color = Ios.colors.accent) } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Abbrechen", color = Ios.colors.accent) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Ios.colors.elevated,
            titleContentColor = Ios.colors.label,
            textContentColor = Ios.colors.secondaryLabel,
            title = { Text("$name entfernen?") },
            text = { Text("Fotos von $name sind dann nicht mehr geschützt. Die Fotos selbst bleiben.") },
            confirmButton = { TextButton(onClick = { onDelete(); confirmDelete = false }) { Text("Entfernen", color = Ios.colors.red) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen", color = Ios.colors.accent) } },
        )
    }
}
