package fr.aurelien.geopose.ui

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.aurelien.geopose.data.CachePoint
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.util.formatCoords
import fr.aurelien.geopose.util.formatDistance

/** Boussole vers un point : direction, distance et précision GPS, sans réseau. */
@Composable
fun CompassDialog(
    target: CachePoint,
    coordFormat: CoordFormat,
    onExternalNav: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var location by remember { mutableStateOf<Location?>(null) }
    var azimuth by remember { mutableStateOf<Float?>(null) } // degrés, nord magnétique
    var noCompass by remember { mutableStateOf(false) }

    // Position GPS
    DisposableEffect(Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(l: Location) { location = l }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { location = it }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
        }
        onDispose { lm.removeUpdates(listener) }
    }

    // Orientation du téléphone (capteur de rotation, lissé)
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        @Suppress("DEPRECATION")
        val display = context.getSystemService(WindowManager::class.java)?.defaultDisplay
        val listener = object : SensorEventListener {
            val rot = FloatArray(9)
            val remapped = FloatArray(9)
            val orient = FloatArray(3)
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                val (ax, ay) = when (display?.rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(rot, ax, ay, remapped)
                SensorManager.getOrientation(remapped, orient)
                val deg = ((Math.toDegrees(orient[0].toDouble()) + 360) % 360).toFloat()
                val prev = azimuth
                azimuth = if (prev == null) deg else {
                    // Lissage en tenant compte du passage 359° → 0°
                    var diff = deg - prev
                    if (diff > 180) diff -= 360
                    if (diff < -180) diff += 360
                    (prev + diff * 0.15f + 360) % 360
                }
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        if (sensor == null) noCompass = true
        else sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val loc = location
    val targetLoc = remember(target) { Location("cible").apply { latitude = target.lat; longitude = target.lon } }
    val distance = loc?.distanceTo(targetLoc)
    val bearing = loc?.bearingTo(targetLoc)?.let { (it + 360) % 360 } // nord géographique
    val declination = loc?.let {
        GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis()).declination
    } ?: 0f
    val heading = azimuth?.let { (it + declination + 360) % 360 } // nord géographique
    val arrow = if (bearing != null && heading != null) bearing - heading else null

    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val error = MaterialTheme.colorScheme.error
    val onSurface = MaterialTheme.colorScheme.onSurface

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(target.label) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatCoords(target.lat, target.lon, coordFormat), style = MaterialTheme.typography.bodyMedium)
                Text(
                    distance?.let { formatDistance(it.toDouble()) } ?: "Recherche GPS…",
                    fontSize = 40.sp, fontWeight = FontWeight.Bold, color = primary,
                )
                Canvas(Modifier.size(220.dp)) {
                    val r = size.minDimension / 2
                    val c = Offset(size.width / 2, size.height / 2)
                    drawCircle(outline, radius = r - 4, style = Stroke(width = 4f))
                    // Repère du nord qui tourne avec le téléphone
                    heading?.let { h ->
                        rotate(-h, c) {
                            drawCircle(error, radius = 10f, center = Offset(c.x, c.y - r + 22))
                        }
                    }
                    // Flèche vers la cible
                    arrow?.let { a ->
                        rotate(a, c) {
                            val p = Path().apply {
                                moveTo(c.x, c.y - r * 0.75f)
                                lineTo(c.x + r * 0.22f, c.y + r * 0.35f)
                                lineTo(c.x, c.y + r * 0.18f)
                                lineTo(c.x - r * 0.22f, c.y + r * 0.35f)
                                close()
                            }
                            drawPath(p, primary)
                        }
                    }
                    if (arrow == null) drawCircle(onSurface.copy(alpha = 0.2f), radius = 12f, center = c)
                }
                Text(
                    when {
                        noCompass -> "Pas de boussole sur ce téléphone : utilise la distance."
                        loc == null -> "En attente de la position GPS…"
                        distance != null && distance < loc.accuracy -> "Tu es dans la zone de précision du GPS : cherche autour de toi."
                        else -> "Cap ${bearing?.toInt()}° · précision GPS ±${loc.accuracy.toInt()} m"
                    },
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
                Text("Tiens le téléphone à plat, loin d'objets métalliques.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        dismissButton = { TextButton(onClick = onExternalNav) { Text("Itinéraire") } },
    )
}
