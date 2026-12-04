package fr.aurelien.geopose.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CheckItem
import fr.aurelien.geopose.data.CheckLevel
import fr.aurelien.geopose.data.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Image chargée en arrière-plan depuis le stockage de photos. */
@Composable
private fun PhotoImage(store: PhotoStore, name: String, targetPx: Int, modifier: Modifier, crop: Boolean) {
    val bitmap by produceState<Bitmap?>(null, name, targetPx) {
        value = withContext(Dispatchers.IO) { store.loadThumbnail(name, targetPx) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(
                it.asImageBitmap(), contentDescription = "Photo de la cache",
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
                modifier = if (crop) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            )
        } ?: Text("…")
    }
}

/** Vignettes des photos + boutons d'ajout. */
@Composable
fun PhotoStrip(
    store: PhotoStore,
    photos: List<String>,
    onTakePhoto: () -> Unit,
    onPickPhotos: () -> Unit,
    onOpen: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(photos, key = { it }) { name ->
                    PhotoImage(
                        store, name, 240,
                        Modifier.size(76.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen(name) },
                        crop = true,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onTakePhoto) { Text("📷 Photo") }
            OutlinedButton(onClick = onPickPhotos) { Text("🖼 Galerie") }
        }
    }
}

/** Affichage plein écran d'une photo, avec suppression. */
@Composable
fun PhotoViewerDialog(store: PhotoStore, name: String, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { PhotoImage(store, name, 1600, Modifier.fillMaxWidth().heightIn(max = 520.dp), crop = false) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        dismissButton = { TextButton(onClick = onDelete) { Text("Supprimer", color = MaterialTheme.colorScheme.error) } },
    )
}

/** Résultat de la vérification avant publication. */
@Composable
fun VerificationDialog(
    cacheName: String,
    items: List<CheckItem>,
    status: CacheStatus,
    onMarkPublished: () -> Unit,
    onDismiss: () -> Unit,
) {
    val errors = items.count { it.level == CheckLevel.ERROR }
    val warnings = items.count { it.level == CheckLevel.WARNING }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vérification — $cacheName") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when {
                        errors > 0 -> "✗ $errors point(s) bloquant(s) avant publication"
                        warnings > 0 -> "⚠ Publiable, mais $warnings point(s) à améliorer"
                        else -> "✓ Prête pour la publication"
                    },
                    fontWeight = FontWeight.Bold,
                    color = when {
                        errors > 0 -> MaterialTheme.colorScheme.error
                        warnings > 0 -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
                items.sortedBy { it.level.ordinal * -1 }.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(
                            when (item.level) { CheckLevel.OK -> "✓"; CheckLevel.WARNING -> "⚠"; CheckLevel.ERROR -> "✗" },
                            color = when (item.level) {
                                CheckLevel.OK -> MaterialTheme.colorScheme.primary
                                CheckLevel.WARNING -> MaterialTheme.colorScheme.tertiary
                                CheckLevel.ERROR -> MaterialTheme.colorScheme.error
                            },
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(item.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        dismissButton = {
            if (errors == 0 && status != CacheStatus.PUBLISHED) {
                TextButton(onClick = onMarkPublished) { Text("Marquer publiée") }
            }
        },
    )
}
