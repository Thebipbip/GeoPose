package fr.aurelien.geopose.util

import fr.aurelien.geopose.data.CoordFormat
import java.util.Locale
import kotlin.math.abs

/** Affiche des coordonnées dans le format choisi. */
fun formatCoords(lat: Double, lon: Double, format: CoordFormat = CoordFormat.DMM): String {
    val ns = if (lat >= 0) "N" else "S"
    val ew = if (lon >= 0) "E" else "W"
    return when (format) {
        CoordFormat.DMM -> "$ns ${dmm(lat, 2)}  $ew ${dmm(lon, 3)}"
        CoordFormat.DMS -> "$ns ${dms(lat, 2)}  $ew ${dms(lon, 3)}"
        CoordFormat.HDD -> String.format(Locale.US, "%s %09.6f°  %s %010.6f°", ns, abs(lat), ew, abs(lon))
        CoordFormat.DD -> String.format(Locale.US, "%.6f, %.6f", lat, lon)
    }
}

private fun dmm(v: Double, degDigits: Int): String {
    val totalMilliMin = Math.round(abs(v) * 60_000.0)
    val deg = totalMilliMin / 60_000
    val min = (totalMilliMin % 60_000) / 1000.0
    return String.format(Locale.US, "%0${degDigits}d° %06.3f'", deg, min)
}

private fun dms(v: Double, degDigits: Int): String {
    val totalCentiSec = Math.round(abs(v) * 360_000.0)
    val deg = totalCentiSec / 360_000
    val rem = totalCentiSec % 360_000
    val min = rem / 6_000
    val sec = (rem % 6_000) / 100.0
    return String.format(Locale.US, "%0${degDigits}d° %02d' %05.2f\"", deg, min, sec)
}
