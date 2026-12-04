package fr.aurelien.geopose.ui

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.util.formatCoords
import org.osmdroid.util.GeoPoint
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Relevé GPS sur le terrain : moyenne pondérée (1/précision²) des positions reçues,
 * pour obtenir des coordonnées de cache plus fiables qu'un seul relevé.
 */
@Composable
fun GpsAveragingDialog(
    coordFormat: CoordFormat,
    onUse: (GeoPoint, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var samples by remember { mutableIntStateOf(0) }
    var lastAccuracy by remember { mutableFloatStateOf(-1f) }
    var average by remember { mutableStateOf<GeoPoint?>(null) }
    var averageAccuracy by remember { mutableFloatStateOf(-1f) }
    var gpsDisabled by remember { mutableStateOf(false) }
    val acc = remember { DoubleArray(3) } // sommeW, sommeW*lat, sommeW*lon

    DisposableEffect(Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val a = max(location.accuracy, 1f).toDouble()
                val w = 1.0 / (a * a)
                acc[0] += w
                acc[1] += w * location.latitude
                acc[2] += w * location.longitude
                samples++
                lastAccuracy = location.accuracy
                average = GeoPoint(acc[1] / acc[0], acc[2] / acc[0])
                averageAccuracy = (1.0 / sqrt(acc[0])).toFloat()
                gpsDisabled = false
            }
            override fun onProviderEnabled(provider: String) { gpsDisabled = false }
            override fun onProviderDisabled(provider: String) { gpsDisabled = true }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try {
            gpsDisabled = !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            gpsDisabled = true
        }
        onDispose { lm.removeUpdates(listener) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Relevé de coordonnées") },
        text = {
            Column {
                when {
                    gpsDisabled -> Text("GPS désactivé ou permission refusée. Active la localisation.", color = MaterialTheme.colorScheme.error)
                    samples == 0 -> {
                        Text("Recherche des satellites… Reste immobile à l'emplacement de la cache.")
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    else -> {
                        Text("Relevés : $samples", style = MaterialTheme.typography.titleMedium)
                        Text("Précision dernier relevé : ±${lastAccuracy.toInt()} m")
                        Text("Précision estimée moyenne : ±${"%.1f".format(averageAccuracy)} m")
                        Spacer(Modifier.height(8.dp))
                        average?.let { Text(formatCoords(it.latitude, it.longitude, coordFormat), style = MaterialTheme.typography.bodyLarge) }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (samples < 20) "Conseil : attends au moins 20 relevés." else "Bonne moyenne, tu peux valider.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = average != null,
                onClick = { average?.let { onUse(it, averageAccuracy) } },
            ) { Text("Utiliser ce point") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
