package fr.aurelien.geopose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.R
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CachePoint
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.DownloadProgress
import fr.aurelien.geopose.data.FRANCE_REGIONS
import fr.aurelien.geopose.data.MIN_DISTANCE_M
import fr.aurelien.geopose.data.MapRegion
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.util.distanceMeters
import fr.aurelien.geopose.util.formatDistance
import java.io.File
import java.util.Locale

/**
 * Après un relevé ou un choix sur la carte : le point est-il une nouvelle cache,
 * ou un waypoint (étape, final, parking…) d'une cache existante ?
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PointTargetDialog(
    lat: Double,
    lon: Double,
    myCaches: List<Cache>,
    allPoints: List<CachePoint>,
    onNewCache: () -> Unit,
    onWaypoint: (cacheId: String, kind: WaypointKind) -> Unit,
    onDismiss: () -> Unit,
) {
    val byDistance = remember(myCaches, lat, lon) {
        myCaches.map { it to distanceMeters(lat, lon, it.lat, it.lon) }.sortedBy { it.second }
    }
    var asWaypoint by remember { mutableStateOf(false) }
    var cacheId by remember { mutableStateOf(byDistance.firstOrNull()?.first?.id) }
    var kind by remember { mutableStateOf<WaypointKind?>(null) }
    val target = myCaches.firstOrNull { it.id == cacheId }
    val kinds = buildList {
        if (target?.type == CacheType.MULTI) {
            add(WaypointKind.STAGE)
            if (target.waypoints.none { it.kind == WaypointKind.FINAL }) add(WaypointKind.FINAL)
        }
        addAll(listOf(WaypointKind.PARKING, WaypointKind.TRAILHEAD, WaypointKind.REFERENCE))
    }
    if (kind != null && kind !in kinds) kind = null

    // Règle des 161 m pour les éléments physiques (hors points de la même cache).
    val physical = if (asWaypoint) kind?.physical == true else true
    val conflict = if (!physical) null else allPoints
        .filter { it.physical && (!asWaypoint || it.cache.id != cacheId) }
        .map { it to distanceMeters(lat, lon, it.lat, it.lon) }
        .filter { it.second < MIN_DISTANCE_M }
        .minByOrNull { it.second }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Que poser à cet endroit ?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceCard("Nouvelle cache", R.drawable.ic_type_traditional, !asWaypoint, { asWaypoint = false }, Modifier.weight(1f))
                    ChoiceCard("Waypoint", R.drawable.ic_wp_reference, asWaypoint, { if (myCaches.isNotEmpty()) asWaypoint = true }, Modifier.weight(1f))
                }
                if (myCaches.isEmpty()) {
                    Text("Pose d'abord une cache pour pouvoir lui ajouter des waypoints.", style = MaterialTheme.typography.bodySmall)
                }
                if (asWaypoint) {
                    Text("Rattacher à la cache :", fontWeight = FontWeight.SemiBold)
                    LazyColumn(Modifier.heightIn(max = 180.dp)) {
                        items(byDistance, key = { it.first.id }) { (c, d) ->
                            Row(
                                Modifier.fillMaxWidth().clickable { cacheId = c.id },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = cacheId == c.id, onClick = { cacheId = c.id })
                                Column {
                                    Text(c.name, style = MaterialTheme.typography.bodyMedium)
                                    Text("${c.type.label} · à ${formatDistance(d)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Text("Type de waypoint :", fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        kinds.forEach { k ->
                            ChoiceCard(
                                k.label, k.icon() ?: R.drawable.ic_type_multi, kind == k, { kind = k },
                                Modifier.width(118.dp),
                            )
                        }
                    }
                }
                conflict?.let { (pt, d) ->
                    Text(
                        "⚠ À ${formatDistance(d)} de « ${pt.label} » : il faut 161 m minimum entre éléments physiques.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (asWaypoint && kind != null && !kind!!.physical) {
                    Text("Point non physique : la règle des 161 m ne s'applique pas.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !asWaypoint || (cacheId != null && kind != null),
                onClick = {
                    if (!asWaypoint) onNewCache() else onWaypoint(cacheId!!, kind!!)
                },
            ) { Text(if (asWaypoint) "Ajouter le waypoint" else "Continuer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Téléchargement des cartes hors ligne par région. */
@Composable
fun OfflineMapsDialog(
    installed: List<File>,
    downloads: Map<String, DownloadProgress>,
    onDownload: (MapRegion) -> Unit,
    onCancel: (MapRegion) -> Unit,
    onDelete: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cartes hors ligne") },
        text = {
            Column {
                Text(
                    "Télécharge la carte de ta région : elle fonctionnera ensuite sans réseau. " +
                            "Fichiers volumineux : utilise de préférence le Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyColumn(Modifier.heightIn(max = 460.dp).padding(top = 8.dp)) {
                    items(FRANCE_REGIONS, key = { it.id }) { r ->
                        val file = installed.firstOrNull { it.name == r.fileName }
                        val progress = downloads[r.id]
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.label, fontWeight = if (file != null) FontWeight.Bold else FontWeight.Normal)
                                    Text(
                                        when {
                                            file != null -> String.format(Locale.FRANCE, "✓ Installée · %.0f Mo", file.length() / 1_048_576.0)
                                            progress != null -> String.format(
                                                Locale.FRANCE, "Téléchargement… %.0f / %.0f Mo",
                                                progress.bytes / 1_048_576.0, progress.total / 1_048_576.0,
                                            )
                                            else -> "≈ ${r.sizeMb} Mo"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (file != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                when {
                                    file != null -> TextButton(onClick = { onDelete(file) }) {
                                        Text("Supprimer", color = MaterialTheme.colorScheme.error)
                                    }
                                    progress != null -> TextButton(onClick = { onCancel(r) }) { Text("Annuler") }
                                    else -> OutlinedButton(onClick = { onDownload(r) }) { Text("Télécharger") }
                                }
                            }
                            progress?.let { p ->
                                val f = p.fraction
                                if (f != null) LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                                else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                            }
                        }
                        HorizontalDivider()
                    }
                }
                Text("Cartes © contributeurs OpenStreetMap, via mapsforge.org", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}
