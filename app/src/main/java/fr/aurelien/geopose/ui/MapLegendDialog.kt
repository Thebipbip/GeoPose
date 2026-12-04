package fr.aurelien.geopose.ui

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.R
import fr.aurelien.geopose.data.CacheType

/** Légende des symboles de la carte (bouton « ? » de l'écran principal). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapLegendDialog(onDismiss: () -> Unit) {
    val tradi = Color(CacheType.TRADITIONAL.color)
    val multi = Color(CacheType.MULTI.color)
    val mystery = Color(CacheType.MYSTERY.color)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Légende de la carte") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LegendSection("Couleur selon le type")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CacheType.entries.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LegendPin(t.color, small = true)
                            Text(t.label.removePrefix("Cache "), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                LegendSection("Épingles")
                LegendItem({ LegendPin(CacheType.TRADITIONAL.color, dashed = true) }, "Ma cache : contour en pointillés")
                LegendItem({ LegendPin(CacheType.MYSTERY.color) }, "Cache importée (autre poseur) : épingle hachurée")
                LegendItem({ LegendPin(CacheType.TRADITIONAL.color, dashed = true, archived = true) }, "Ma cache archivée : estompée")
                LegendItem({ LegendPin(MapColors.ARCHIVED) }, "Cache importée archivée : grise")
                LegendItem({ LegendPin(CacheType.MULTI.color, small = true) }, "Étape d'une multi-cache")
                LegendItem({ LegendPin(MapColors.FINAL, small = true) }, "Emplacement final d'une multi-cache")
                LegendItem({ LegendPin(MapColors.IMPORTED_WAYPOINT, small = true) }, "Étape ou final d'une cache importée")

                LegendSection("Waypoints (hors règle des 161 m)")
                LegendItem({ LegendIcon(R.drawable.ic_wp_parking) }, "Parking")
                LegendItem({ LegendIcon(R.drawable.ic_wp_trailhead) }, "Début de sentier")
                LegendItem({ LegendIcon(R.drawable.ic_wp_reference) }, "Point de référence")

                LegendSection("Cercles de 161 m")
                LegendItem({ LegendCircle(tradi) }, "Ma cache : contour plein")
                LegendItem({ LegendCircle(mystery, dashed = true) }, "Cache importée : contour en pointillés")
                LegendItem({ LegendCircle(tradi, stroke = Color(MapColors.OWNED), thick = true) }, "Ma cache publiée (ID propriétaire) : contour doré")
                LegendItem({ LegendCircle(multi, thick = true) }, "Cache ouverte : contour épais")

                LegendSection("Mode Maintenance (couleur de mes caches)")
                fr.aurelien.geopose.data.Urgency.entries.forEach { u ->
                    LegendItem({ LegendPin(u.color, dashed = true) }, when (u) {
                        fr.aurelien.geopose.data.Urgency.OK -> "À jour (visite de moins de 6 mois)"
                        fr.aurelien.geopose.data.Urgency.SOON -> "Visite conseillée (plus de 6 mois)"
                        fr.aurelien.geopose.data.Urgency.URGENT -> "À entretenir : problème signalé ou plus d'un an"
                    })
                }

                LegendSection("Autres symboles")
                LegendItem({ LegendDashedLine(multi) }, "Tracé reliant les étapes d'une multi-cache")
                LegendItem({ LegendCircle(Color(MapColors.SELECTED), thick = true) }, "Point en cours de placement : emplacement libre")
                LegendItem({ LegendCircle(Color(MapColors.CONFLICT), thick = true) }, "Point trop proche (moins de 161 m)")
                LegendItem({ Text("★", color = Color(MapColors.OWNED), style = MaterialTheme.typography.titleLarge) }, "Ma cache publiée sur geocaching.com")
                LegendItem({ Text("◎", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge) }, "Recentrer sur ma position")

                Text(
                    "Filtres : menu ☰ ▸ Réglages (statuts affichés, cercles, caches importées).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
private fun LegendSection(title: String) = Text(
    title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp),
)

@Composable
private fun LegendItem(symbol: @Composable () -> Unit, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) { symbol() }
        Spacer(Modifier.size(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Même épingle que sur la carte (dessinée par [pinIcon]). */
@Composable
private fun LegendPin(color: Int, dashed: Boolean = false, archived: Boolean = false, small: Boolean = false) {
    val context = LocalContext.current
    val drawable = remember(color, dashed, archived, small) { pinIcon(context, color, dashed, archived, small) as BitmapDrawable }
    val bitmap = remember(drawable) { drawable.bitmap.asImageBitmap() }
    val scale = if (small) 0.7f else 1f
    Image(
        bitmap, contentDescription = null,
        modifier = Modifier.size((22 * scale).dp, (32 * scale).dp).alpha(if (archived) 110 / 255f else 1f),
    )
}

@Composable
private fun LegendIcon(res: Int) = Image(painterResource(res), contentDescription = null, modifier = Modifier.size(26.dp))

@Composable
private fun LegendCircle(fill: Color, stroke: Color = fill, dashed: Boolean = false, thick: Boolean = false) {
    Canvas(Modifier.size(28.dp)) {
        val w = (if (thick) 3.dp else 1.5.dp).toPx()
        val r = size.minDimension / 2 - w
        drawCircle(fill.copy(alpha = 0.15f), radius = r)
        drawCircle(
            stroke, radius = r,
            style = Stroke(width = w, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null),
        )
    }
}

@Composable
private fun LegendDashedLine(color: Color) {
    Canvas(Modifier.size(34.dp, 12.dp)) {
        drawLine(
            color.copy(alpha = 0.67f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
            strokeWidth = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 9f)),
        )
    }
}
