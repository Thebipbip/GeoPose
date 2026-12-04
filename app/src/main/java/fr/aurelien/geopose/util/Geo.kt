package fr.aurelien.geopose.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import fr.aurelien.geopose.data.Cache
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Distance en mètres (formule de haversine). */
fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_008.8
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

fun formatDistance(m: Double): String =
    if (m < 1000) "${m.toInt()} m" else String.format(Locale.FRANCE, "%.2f km", m / 1000)

private fun xmlEscape(s: String) = s
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    .replace("\"", "&quot;").replace("'", "&apos;")

fun toGpx(caches: List<Cache>): String {
    val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    fun StringBuilder.wpt(lat: Double, lon: Double, time: Long, name: String, desc: String, sym: String, type: String) {
        appendLine(String.format(Locale.US, """  <wpt lat="%.7f" lon="%.7f">""", lat, lon))
        appendLine("    <time>${iso.format(Date(time))}</time>")
        appendLine("    <name>${xmlEscape(name)}</name>")
        if (desc.isNotBlank()) appendLine("    <desc>${xmlEscape(desc)}</desc>")
        appendLine("    <sym>${xmlEscape(sym)}</sym>")
        appendLine("    <type>${xmlEscape(type)}</type>")
        appendLine("  </wpt>")
    }
    return buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<gpx version="1.1" creator="GeoPose" xmlns="http://www.topografix.com/GPX/1/1">""")
        caches.forEach { c ->
            wpt(c.lat, c.lon, c.createdAt, c.name, c.description, "Geocache", c.type.gpxType)
            c.waypoints.forEach { w ->
                wpt(w.lat, w.lon, c.createdAt, "${c.name} - ${w.name}", w.kind.label, w.kind.gpxSym, "Waypoint|${w.kind.gpxSym}")
            }
        }
        appendLine("</gpx>")
    }
}

/** Partage un fichier GPX via les applis installées (mail, Drive, etc.). */
fun shareGpx(context: Context, caches: List<Cache>, fileName: String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "caches" }
    val file = File(dir, "$safeName.gpx")
    file.writeText(toGpx(caches))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/gpx+xml"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newRawUri("GPX", uri)
        putExtra(Intent.EXTRA_SUBJECT, "Caches GeoPose")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Partager le GPX"))
}

/** Ouvre une appli de navigation vers un point. */
fun navigateTo(context: Context, lat: Double, lon: Double, label: String) {
    val uri = Uri.parse(String.format(Locale.US, "geo:%.7f,%.7f?q=%.7f,%.7f(%s)", lat, lon, lat, lon, Uri.encode(label)))
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: Exception) {
        Toast.makeText(context, "Aucune appli de navigation trouvée", Toast.LENGTH_SHORT).show()
    }
}

/** Ouvre une page web dans le navigateur. */
fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, "Aucun navigateur trouvé", Toast.LENGTH_SHORT).show()
    }
}
