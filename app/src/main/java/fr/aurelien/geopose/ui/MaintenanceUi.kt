package fr.aurelien.geopose.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.ContainerState
import fr.aurelien.geopose.data.LogbookState
import fr.aurelien.geopose.data.PhotoStore
import fr.aurelien.geopose.data.Urgency
import fr.aurelien.geopose.data.Visit
import fr.aurelien.geopose.data.VisitAction
import fr.aurelien.geopose.data.agoLabel
import fr.aurelien.geopose.data.isOwnedBy
import fr.aurelien.geopose.data.lastServiceDate
import fr.aurelien.geopose.data.lastVisit
import fr.aurelien.geopose.data.urgency
import fr.aurelien.geopose.util.LogbookFormat
import fr.aurelien.geopose.util.LogbookOptions
import fr.aurelien.geopose.util.StripPreset
import fr.aurelien.geopose.util.logbookInfo
import fr.aurelien.geopose.util.logbookPages
import fr.aurelien.geopose.util.renderLogbookPreview
import fr.aurelien.geopose.util.stripInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private val dateFmt: DateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.FRANCE)
private fun fmtDate(t: Long) = dateFmt.format(Date(t))

/** Le logbook doit-il être remplacé d'après la dernière visite ? */
fun Cache.needsNewLogbook(): Boolean {
    val v = lastVisit ?: return false
    return v.logbook?.problem == true && VisitAction.LOGBOOK !in v.actions
}

/** Pastille de couleur de l'urgence d'entretien. */
@Composable
fun UrgencyDot(u: Urgency, size: Int = 12) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(u.color)))
}

/** Résumé « Dernière visite » affiché dans la fiche d'une cache. */
@Composable
fun MaintenanceSummary(cache: Cache, onAddVisit: () -> Unit, onHistory: () -> Unit, onLogbook: () -> Unit) {
    val u = cache.urgency()
    val last = cache.lastVisit
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UrgencyDot(u)
            Text(
                "  " + u.label + " · " + (last?.let { "dernière visite ${agoLabel(it.date)}" } ?: "posée ${agoLabel(cache.lastServiceDate)}, aucune visite"),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color(u.color),
            )
        }
        last?.let { v ->
            Text("${fmtDate(v.date)} : ${v.summary()}", style = MaterialTheme.typography.bodySmall)
            if (v.openProblems.isNotEmpty()) {
                Text("À faire : " + v.openProblems.joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        FlowRowButtons {
            OutlinedButton(onClick = onAddVisit) { Text("🔧 + Visite") }
            if (cache.visits.isNotEmpty()) OutlinedButton(onClick = onHistory) { Text("Carnet (${cache.visits.size})") }
            OutlinedButton(onClick = onLogbook) { Text("📒 Logbook papier") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowButtons(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))

/** Saisie (ou modification) d'une visite d'entretien. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VisitDialog(
    cacheName: String,
    initial: Visit?,
    photoStore: PhotoStore,
    onSave: (Visit) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val base = remember { initial ?: Visit() }
    var date by remember { mutableStateOf(base.date) }
    var actions by remember { mutableStateOf(base.actions) }
    var container by remember { mutableStateOf(base.container) }
    var logbook by remember { mutableStateOf(base.logbook) }
    var notes by remember { mutableStateOf(base.notes) }
    val photos = remember { mutableStateListOf<String>().apply { addAll(base.photos) } }
    // Photos ajoutées pendant cette saisie : supprimées si on annule.
    val added = remember { mutableStateListOf<String>() }
    var pickDate by remember { mutableStateOf(false) }
    var pendingCamera by remember { mutableStateOf<Pair<java.io.File, android.net.Uri>?>(null) }

    fun importPhotos(uris: List<android.net.Uri>, cleanup: () -> Unit = {}) {
        scope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { photoStore.importImage(it) }.getOrNull() }.also { cleanup() } }
            photos.addAll(names); added.addAll(names)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val t = pendingCamera; pendingCamera = null
        if (ok && t != null) importPhotos(listOf(t.second)) { t.first.delete() } else t?.first?.delete()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> if (uris.isNotEmpty()) importPhotos(uris) }

    fun cancel() { added.forEach { photoStore.delete(it) }; onDismiss() }
    val preview = Visit(base.id, date, actions, container, logbook, notes.trim(), photos.toList())

    AlertDialog(
        onDismissRequest = { cancel() },
        title = { Text((if (initial == null) "Nouvelle visite" else "Modifier la visite") + " — $cacheName") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { pickDate = true }) { Text("📅 " + fmtDate(date)) }

                Label("Ce qui a été fait")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisitAction.entries.forEach { a ->
                        FilterChip(selected = a in actions, onClick = { actions = if (a in actions) actions - a else actions + a }, label = { Text(a.label) })
                    }
                }
                Label("État du contenant (en arrivant)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContainerState.entries.forEach { s ->
                        FilterChip(selected = container == s, onClick = { container = if (container == s) null else s }, label = { Text(s.label) })
                    }
                }
                Label("État du logbook (en arrivant)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LogbookState.entries.forEach { s ->
                        FilterChip(selected = logbook == s, onClick = { logbook = if (logbook == s) null else s }, label = { Text(s.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, minLines = 2)

                Label("Photos")
                PhotoStrip(
                    photoStore, photos.toList(),
                    onTakePhoto = {
                        val t = photoStore.newCameraTarget(); pendingCamera = t
                        runCatching { camera.launch(t.second) }
                    },
                    onPickPhotos = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onOpen = { name ->
                        // Retirer une photo de la visite : toucher la vignette.
                        photos.remove(name)
                        if (added.remove(name)) photoStore.delete(name)
                    },
                )
                if (photos.isNotEmpty()) Text("Touche une photo pour la retirer.", style = MaterialTheme.typography.bodySmall)

                val problems = preview.openProblems
                Text(
                    if (problems.isEmpty()) "✓ Rien à prévoir après cette visite"
                    else "⚠ Reste à faire : ${problems.joinToString()} — la cache passera « À entretenir »",
                    color = if (problems.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Supprimer cette visite", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(preview) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = { cancel() }) { Text("Annuler") } },
    )

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { sel ->
                        // Conserve l'heure de la journée, change le jour.
                        val cal = java.util.Calendar.getInstance().apply { timeInMillis = date }
                        val pick = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = sel }
                        cal.set(pick.get(java.util.Calendar.YEAR), pick.get(java.util.Calendar.MONTH), pick.get(java.util.Calendar.DAY_OF_MONTH))
                        date = cal.timeInMillis
                    }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
}

/** Carnet de maintenance d'une cache : toutes les visites, la plus récente en premier. */
@Composable
fun VisitHistoryDialog(
    cache: Cache,
    photoStore: PhotoStore,
    onEdit: (Visit) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Carnet de maintenance — ${cache.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Posée le ${fmtDate(cache.createdAt)}", style = MaterialTheme.typography.bodySmall)
                cache.visits.sortedByDescending { it.date }.forEach { v ->
                    HorizontalDivider()
                    Column(Modifier.fillMaxWidth().clickable { onEdit(v) }.padding(vertical = 4.dp)) {
                        Text(fmtDate(v.date) + " · " + agoLabel(v.date), fontWeight = FontWeight.Bold)
                        Text(v.summary(), style = MaterialTheme.typography.bodyMedium)
                        if (v.openProblems.isNotEmpty()) Text("À faire : " + v.openProblems.joinToString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        if (v.notes.isNotBlank()) Text(v.notes, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                        if (v.photos.isNotEmpty()) Thumbs(photoStore, v.photos)
                    }
                }
                Text("Touche une visite pour la modifier.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        dismissButton = { TextButton(onClick = onAdd) { Text("+ Visite") } },
    )
}

@Composable
private fun Thumbs(store: PhotoStore, names: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
        names.take(5).forEach { n ->
            val bmp by produceState<Bitmap?>(null, n) { value = withContext(Dispatchers.IO) { store.loadThumbnail(n, 160) } }
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp)) }
            }
        }
    }
}

/** Tournée de maintenance : mes caches, de la plus urgente à la plus récente. */
@Composable
fun MaintenanceListDialog(
    caches: List<Cache>,
    onPick: (Cache) -> Unit,
    onLogbooks: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sorted = caches.sortedWith(compareBy<Cache> { it.urgency().ordinal }.thenBy { it.lastServiceDate })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tournée de maintenance") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 480.dp)) {
                if (sorted.isEmpty()) Text("Aucune cache à suivre. Les caches posées, publiées ou à entretenir apparaissent ici (et tes caches publiées importées avec ton ID propriétaire).")
                Urgency.entries.forEach { u ->
                    val n = sorted.count { it.urgency() == u }
                    if (n > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
                        UrgencyDot(u, 10); Text("  ${u.label} : $n", style = MaterialTheme.typography.bodySmall)
                    }
                }
                sorted.forEach { c ->
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UrgencyDot(c.urgency(), 14)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(c.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                (c.lastVisit?.let { "Visite ${agoLabel(it.date)}" } ?: "Posée ${agoLabel(c.createdAt)}") +
                                        (c.lastVisit?.openProblems?.takeIf { it.isNotEmpty() }?.let { " · " + it.joinToString() } ?: "") +
                                        (if (c.status == CacheStatus.MAINTENANCE) " · à entretenir" else ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        dismissButton = { TextButton(onClick = onLogbooks) { Text("📒 Logbooks") } },
    )
}

/** Champ numérique compact. */
@Composable
private fun NumberField(label: String, value: Number, modifier: Modifier, onChange: (Float) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value.toFloat() % 1f == 0f) value.toInt().toString() else value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; t.replace(',', '.').toFloatOrNull()?.let(onChange) },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Création de logbooks papier : choix des caches (cochées d'office celles dont le logbook est
 * à remplacer), du format et des options, avec aperçu de la première page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogbookDialog(
    caches: List<Cache>,
    preselected: Set<String>,
    myName: String,
    ownerId: String,
    initialOptions: LogbookOptions,
    onCreate: (List<Cache>, LogbookOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    val sorted = remember(caches) {
        caches.sortedWith(compareByDescending<Cache> { it.id in preselected }.thenByDescending { it.needsNewLogbook() }.thenBy { it.name.lowercase() })
    }
    var selected by remember { mutableStateOf(preselected.filter { id -> caches.any { it.id == id } }.toSet()) }
    var o by remember { mutableStateOf(initialOptions) }
    var showAll by remember { mutableStateOf(false) }
    val chosen = sorted.filter { it.id in selected }
    val infos = chosen.map { it.logbookInfo(myName) }

    val preview by produceState<Bitmap?>(null, infos, o) {
        value = if (infos.isEmpty()) null else withContext(Dispatchers.Default) {
            runCatching { logbookPages(infos, o).firstOrNull()?.let { renderLogbookPreview(it, 1.6f) } }.getOrNull()
        }
    }
    val pageCount = remember(infos, o) { if (infos.isEmpty()) 0 else runCatching { logbookPages(infos, o).size }.getOrDefault(0) }
    val strip = if (o.format == LogbookFormat.STRIP && infos.isNotEmpty()) remember(infos, o) { infos.map { stripInfo(it, o) }.maxBy { it.length } } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Logbooks papier") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Caches (${selected.size} / ${caches.size})")
                if (caches.isEmpty()) Text("Aucune de tes caches n'est disponible.", style = MaterialTheme.typography.bodySmall)
                val visible = if (showAll || sorted.size <= 6) sorted else sorted.take(6)
                visible.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { selected = if (c.id in selected) selected - c.id else selected + c.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = c.id in selected, onCheckedChange = { selected = if (it) selected + c.id else selected - c.id })
                        Column(Modifier.weight(1f)) {
                            Text((if (c.isOwnedBy(ownerId)) "★ " else "") + c.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            val sub = listOfNotNull(
                                c.gcCode.takeIf { it.isNotBlank() },
                                c.lastVisit?.logbook?.takeIf { c.needsNewLogbook() }?.let { "logbook ${it.label.lowercase()}" },
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = if (c.needsNewLogbook()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (sorted.size > 6) TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Réduire la liste" else "Voir les ${sorted.size} caches") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { selected = caches.map { it.id }.toSet() }) { Text("Tout cocher") }
                    TextButton(onClick = { selected = emptySet() }) { Text("Tout décocher") }
                }

                Label("Format")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LogbookFormat.entries.forEach { f ->
                        FilterChip(
                            selected = o.format == f,
                            onClick = { if (o.format != f) o = o.copy(format = f, quantity = f.defaultQuantity) },
                            label = { Text(f.label) },
                        )
                    }
                }
                when (o.format) {
                    LogbookFormat.STRIP -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StripPreset.entries.forEach { p ->
                                val on = o.stripWidth == p.width && o.stripLines == p.lines && o.stripPitch == p.pitch
                                FilterChip(selected = on, onClick = { o = o.copy(stripWidth = p.width, stripLines = p.lines, stripPitch = p.pitch) }, label = { Text(p.label) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NumberField("Largeur mm", o.stripWidth, Modifier.weight(1f)) { o = o.copy(stripWidth = it.coerceIn(10f, 80f)) }
                            NumberField("Lignes", o.stripLines, Modifier.weight(1f)) { o = o.copy(stripLines = it.toInt().coerceIn(1, 80)) }
                            NumberField("Interligne", o.stripPitch, Modifier.weight(1f)) { o = o.copy(stripPitch = it.coerceIn(4f, 16f)) }
                        }
                        strip?.let { s ->
                            Text(
                                if (s.tooLong) "⚠ Bande trop longue : ≈ ${s.length.toInt()} mm pour 281 mm sur une A4. Maximum ≈ ${s.maxLines} lignes avec cet interligne."
                                else "Longueur ≈ ${s.length.toInt()} mm · jusqu'à ${s.perPage} bandes par page A4.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (s.tooLong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    LogbookFormat.BOOKLET -> {
                        NumberField("Interligne (mm)", o.bookletPitch, Modifier.width(140.dp)) { o = o.copy(bookletPitch = it.coerceIn(5f, 12f)) }
                        Text(
                            "Une feuille A4 = un livret de 8 pages. Plier en 8, couper la ligne ✂ au centre, replier en carnet. La moitié du haut est imprimée à l'envers : c'est normal.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    LogbookFormat.SHEET -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            NumberField("Lignes / page", o.sheetRows, Modifier.width(120.dp)) { o = o.copy(sheetRows = it.toInt().coerceIn(5, 45)) }
                            Checkbox(checked = o.sheetComment, onCheckedChange = { o = o.copy(sheetComment = it) })
                            Text("Commentaire")
                        }
                    }
                }
                NumberField(o.format.quantityLabel + " par cache", o.quantity, Modifier.width(200.dp)) { o = o.copy(quantity = it.toInt().coerceIn(1, 200)) }

                Label("Options")
                SwitchLine("Infos officielles en tête", o.header) { o = o.copy(header = it) }
                SwitchLine("QR code vers la page de la cache", o.qr) { o = o.copy(qr = it) }
                SwitchLine("Texte en anglais", o.english) { o = o.copy(english = it) }
                if (o.format != LogbookFormat.STRIP) {
                    OutlinedTextField(value = o.message, onValueChange = { o = o.copy(message = it) }, label = { Text("Message aux trouveurs (optionnel)") }, minLines = 2)
                }
                if (o.qr && chosen.any { it.gcCode.isBlank() }) {
                    Text("Pas de QR code pour les caches sans code GC.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Label("Aperçu" + if (pageCount > 0) " — $pageCount page(s) A4" else "")
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 120.dp).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    preview?.let { Image(it.asImageBitmap(), "Aperçu de la première page", modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
                        ?: Text(if (infos.isEmpty()) "Coche au moins une cache" else "…", style = MaterialTheme.typography.bodySmall)
                }
                Text("Imprime le PDF à 100 % (taille réelle).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty() && strip?.tooLong != true, onClick = { onCreate(chosen, o) }) { Text("Créer et partager") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
