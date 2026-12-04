package fr.aurelien.geopose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.data.Cache

/** Choix des caches (créées par l'utilisateur) à mettre dans le PDF. */
@Composable
fun PdfSelectionDialog(
    caches: List<Cache>,
    onConfirm: (selected: List<Cache>, withPhotos: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sorted = remember(caches) { caches.sortedByDescending { it.createdAt } }
    var selectedIds by remember { mutableStateOf(sorted.map { it.id }.toSet()) }
    var withPhotos by remember { mutableStateOf(true) }
    val allSelected = selectedIds.size == sorted.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Caches à mettre dans le PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${selectedIds.size} / ${sorted.size} sélectionnée(s)", modifier = Modifier.weight(1f))
                    TextButton(onClick = { selectedIds = if (allSelected) emptySet() else sorted.map { it.id }.toSet() }) {
                        Text(if (allSelected) "Aucune" else "Toutes")
                    }
                }
                HorizontalDivider()
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(sorted, key = { it.id }) { c ->
                        val checked = c.id in selectedIds
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(checked, role = Role.Checkbox) {
                                    selectedIds = if (it) selectedIds + c.id else selectedIds - c.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                            CacheTypeBadge(c.type, 24.dp)
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(c.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${c.status.label}" + if (c.photos.isNotEmpty()) "  ·  ${c.photos.size} photo(s)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth().toggleable(withPhotos, role = Role.Switch) { withPhotos = it }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Inclure toutes les photos", modifier = Modifier.weight(1f))
                    Switch(checked = withPhotos, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedIds.isNotEmpty(),
                onClick = { onConfirm(sorted.filter { it.id in selectedIds }, withPhotos) },
            ) { Text("Créer et envoyer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
