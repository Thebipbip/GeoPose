package fr.aurelien.geopose.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.R
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.isOwnedBy
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.ContainerSize
import fr.aurelien.geopose.data.fmtNote
import fr.aurelien.geopose.data.isValidGcCode
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.util.formatCoords

@DrawableRes
fun CacheType.icon(): Int? = when (this) {
    CacheType.TRADITIONAL -> R.drawable.ic_type_traditional
    CacheType.MULTI -> R.drawable.ic_type_multi
    else -> null
}

/** Icône du type de cache, ou pastille de la couleur du type à défaut. */
@Composable
fun CacheTypeBadge(type: CacheType, size: Dp) {
    val icon = type.icon()
    if (icon != null) Image(painterResource(icon), contentDescription = type.label, modifier = Modifier.size(size))
    else Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.7f).clip(CircleShape).background(Color(type.color)))
    }
}

@DrawableRes
fun WaypointKind.icon(): Int? = when (this) {
    WaypointKind.PARKING -> R.drawable.ic_wp_parking
    WaypointKind.TRAILHEAD -> R.drawable.ic_wp_trailhead
    WaypointKind.REFERENCE -> R.drawable.ic_wp_reference
    else -> null
}

/** Carte de choix (type de cache), sélectionnée = fond plus foncé et bordure. */
@Composable
fun ChoiceCard(label: String, @DrawableRes icon: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = androidx.compose.material3.CardDefaults.outlinedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(32.dp))
            Text(
                label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

/** Champs modifiables d'une cache. */
data class CacheDetails(
    val name: String,
    val type: CacheType,
    val status: CacheStatus,
    val size: ContainerSize?,
    val difficulty: Float?,
    val terrain: Float?,
    val description: String,
    val hint: String,
    val gcCode: String,
)

/** Création / modification d'une cache. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CacheDialog(
    title: String,
    initial: Cache?,
    defaultName: String,
    warning: String?,
    onConfirm: (CacheDetails) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: defaultName) }
    var desc by remember { mutableStateOf(initial?.description ?: "") }
    var hint by remember { mutableStateOf(initial?.hint ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: CacheType.TRADITIONAL) }
    var status by remember { mutableStateOf(initial?.status ?: CacheStatus.PLACED) }
    var size by remember { mutableStateOf(initial?.size) }
    var difficulty by remember { mutableStateOf(initial?.difficulty) }
    var terrain by remember { mutableStateOf(initial?.terrain) }
    var gcCode by remember { mutableStateOf(initial?.gcCode ?: "") }
    val gcCodeOk = gcCode.isBlank() || isValidGcCode(gcCode)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                warning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CacheType.entries.filter { it.creatable }.forEach { t ->
                        ChoiceCard(t.label, t.icon()!!, type == t, { type = t }, Modifier.weight(1f))
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom") }, singleLine = true)

                FieldLabel("Statut")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CacheStatus.entries.forEach { s ->
                        FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.label) })
                    }
                }
                FieldLabel("Taille du contenant")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContainerSize.entries.forEach { s ->
                        FilterChip(selected = size == s, onClick = { size = s }, label = { Text(s.label) })
                    }
                }
                NoteSlider("Difficulté", difficulty) { difficulty = it }
                NoteSlider("Terrain", terrain) { terrain = it }

                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, minLines = 2)
                OutlinedTextField(value = hint, onValueChange = { hint = it }, label = { Text("Indice") }, minLines = 1)
                OutlinedTextField(
                    value = gcCode,
                    onValueChange = { gcCode = it.uppercase().trim() },
                    label = { Text("Code GC (après publication)") },
                    placeholder = { Text("GC1A2B3") },
                    singleLine = true,
                    isError = !gcCodeOk,
                    supportingText = { if (!gcCodeOk) Text("Format attendu : GC suivi de lettres/chiffres") },
                )
                if (type == CacheType.MULTI) {
                    Text(
                        "Ce point est l'étape 1. Ajoute ensuite les autres étapes et l'emplacement final depuis la fiche de la cache.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && gcCodeOk, onClick = {
                onConfirm(CacheDetails(name.trim(), type, status, size, difficulty, terrain, desc.trim(), hint.trim(), gcCode))
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun FieldLabel(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

/** Note de 1 à 5 par demi-points ; null tant qu'elle n'est pas choisie. */
@Composable
private fun NoteSlider(label: String, value: Float?, onChange: (Float) -> Unit) {
    Column {
        FieldLabel("$label : " + (value?.let { fmtNote(it) } ?: "non renseignée"))
        Slider(
            value = value ?: 1f,
            onValueChange = { onChange((Math.round(it * 2) / 2f).coerceIn(1f, 5f)) },
            valueRange = 1f..5f,
            steps = 7,
        )
    }
}

/** Renommer un waypoint et changer son type. */
@Composable
fun WaypointDialog(
    initialName: String,
    initialKind: WaypointKind,
    onConfirm: (String, WaypointKind) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var kind by remember { mutableStateOf(initialKind) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier le point") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom") }, singleLine = true)
                WaypointKind.entries.forEach { k ->
                    Row(
                        Modifier.fillMaxWidth().clickable { kind = k }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = kind == k, onClick = { kind = k })
                        Text(k.label + if (k.physical) "  (physique, 161 m)" else "")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim(), kind) }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
fun CacheListDialog(
    caches: List<Cache>,
    coordFormat: CoordFormat,
    ownerId: String,
    onPick: (Cache) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mes caches (${caches.size})") },
        text = {
            if (caches.isEmpty()) {
                Text("Aucune cache pour l'instant.")
            } else {
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(caches.sortedWith(compareBy<Cache> { it.imported }.thenByDescending { it.createdAt }), key = { it.id }) { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CacheTypeBadge(c.type, 28.dp)
                            Column {
                                Text(
                                    (if (c.isOwnedBy(ownerId)) "★ " else "") + c.name, fontWeight = FontWeight.SemiBold,
                                    color = if (c.imported) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    formatCoords(c.lat, c.lon, coordFormat) +
                                            (if (c.waypoints.isNotEmpty()) "  ·  ${c.waypoints.size} point(s)" else "") +
                                            (when {
                                                c.isOwnedBy(ownerId) -> "  ·  ma cache publiée"
                                                c.imported -> "  ·  importée"
                                                else -> "  ·  ${c.status.label}"
                                            }),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}
