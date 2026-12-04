package fr.aurelien.geopose.util

import android.util.Xml
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CacheAttribute
import fr.aurelien.geopose.data.htmlToText
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.ContainerSize
import fr.aurelien.geopose.data.Waypoint
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.data.isValidGcCode
import fr.aurelien.geopose.data.isPlausible
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Un <wpt> brut lu dans le GPX. */
data class GpxPoint(
    val lat: Double,
    val lon: Double,
    val name: String = "",
    val urlName: String = "",
    val desc: String = "",
    val cmt: String = "",
    val time: Long? = null,
    /** <type> du wpt, ex. « Geocache|Traditional Cache » ou « Waypoint|Parking Area ». */
    val type: String = "",
    /** Champs de l'extension groundspeak:cache (geocaching.com, c:geo…). */
    val gsName: String = "",
    val gsType: String = "",
    val gsContainer: String = "",
    val gsDifficulty: String = "",
    val gsTerrain: String = "",
    val gsHint: String = "",
    val gsArchived: Boolean = false,
    val hasCacheExtension: Boolean = false,
    /** Code GC de la cache parente (extension GSAK / c:geo). */
    val parent: String = "",
    val gsOwner: String = "",
    val gsOwnerId: String = "",
    val gsPlacedBy: String = "",
    val gsShortDesc: String = "",
    val gsLongDesc: String = "",
    val gsAttributes: List<CacheAttribute> = emptyList(),
)

/**
 * Lit un fichier GPX (pocket query geocaching.com, c:geo, GSAK, OsmAnd…) :
 * caches avec leur type, taille, D/T, indice, et waypoints rattachés à leur cache.
 */
fun parseGpx(input: InputStream): List<Cache> = buildCaches(readGpxPoints(input))

private fun readGpxPoints(input: InputStream): List<GpxPoint> {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setInput(input, null)

    val result = mutableListOf<GpxPoint>()
    var wptDepth = -1
    var cacheDepth = -1
    var p = GpxPoint(0.0, 0.0)

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                val tag = parser.name
                val depth = parser.depth
                if (tag == "wpt" && wptDepth < 0) {
                    wptDepth = depth
                    p = GpxPoint(
                        lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: Double.NaN,
                        lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: Double.NaN,
                    )
                } else if (wptDepth >= 0) {
                    if (tag == "cache" && depth == wptDepth + 1) {
                        cacheDepth = depth
                        p = p.copy(
                            hasCacheExtension = true,
                            gsArchived = parser.getAttributeValue(null, "archived").equals("true", ignoreCase = true),
                        )
                    } else if (depth == wptDepth + 1) {
                        when (tag) {
                            "name" -> p = p.copy(name = parser.nextText().trim())
                            "urlname" -> p = p.copy(urlName = parser.nextText().trim())
                            "desc" -> p = p.copy(desc = parser.nextText().trim())
                            "cmt" -> p = p.copy(cmt = parser.nextText().trim())
                            "time" -> p = p.copy(time = parseIsoTime(parser.nextText().trim()))
                            "type" -> p = p.copy(type = parser.nextText().trim())
                        }
                    } else if (cacheDepth >= 0 && depth == cacheDepth + 1) {
                        when (tag) {
                            "name" -> p = p.copy(gsName = parser.nextText().trim())
                            "type" -> p = p.copy(gsType = parser.nextText().trim())
                            "container" -> p = p.copy(gsContainer = parser.nextText().trim())
                            "difficulty" -> p = p.copy(gsDifficulty = parser.nextText().trim())
                            "terrain" -> p = p.copy(gsTerrain = parser.nextText().trim())
                            "encoded_hints" -> p = p.copy(gsHint = parser.nextText().trim())
                            "owner" -> {
                                val id = parser.getAttributeValue(null, "id") ?: ""
                                p = p.copy(gsOwnerId = id, gsOwner = parser.nextText().trim())
                            }
                            "placed_by" -> p = p.copy(gsPlacedBy = parser.nextText().trim())
                            "short_description" -> p = p.copy(gsShortDesc = parser.nextText().trim())
                            "long_description" -> p = p.copy(gsLongDesc = parser.nextText().trim())
                        }
                    } else if (cacheDepth >= 0 && depth == cacheDepth + 2 && tag == "attribute") {
                        val id = parser.getAttributeValue(null, "id")?.toIntOrNull()
                        val yes = parser.getAttributeValue(null, "inc") != "0"
                        val text = parser.nextText().trim()
                        if (id != null) p = p.copy(gsAttributes = p.gsAttributes + CacheAttribute(id, yes, text))
                    } else if (tag == "Parent") {
                        p = p.copy(parent = parser.nextText().trim())
                    }
                }
            }
            XmlPullParser.END_TAG -> {
                if (parser.name == "cache" && parser.depth == cacheDepth) cacheDepth = -1
                if (parser.name == "wpt" && parser.depth == wptDepth) {
                    if (!p.lat.isNaN() && !p.lon.isNaN() && p.lat in -90.0..90.0 && p.lon in -180.0..180.0) result.add(p)
                    wptDepth = -1
                    cacheDepth = -1
                }
            }
        }
        event = parser.next()
    }
    return result
}

/** Transforme les points GPX en caches, et rattache les waypoints à leur cache. */
fun buildCaches(points: List<GpxPoint>): List<Cache> {
    val (wpts, caches) = points.partition { isWaypoint(it) }
    val built = caches.map { toCache(it) }.toMutableList()

    wpts.forEach { w ->
        val parentIndex = built.indexOfFirst { c -> c.gcCode.isNotBlank() && c.gcCode == parentCode(w) }
        if (parentIndex >= 0) {
            val c = built[parentIndex]
            val kind = waypointKindFromGpx(w.type.substringAfter('|', w.type).ifBlank { w.gsType })
            val label = (w.desc.ifBlank { w.urlName }.ifBlank { kind.label }).take(60)
            val wp = Waypoint(kind = kind, name = label, lat = w.lat, lon = w.lon)
            // Coordonnées masquées (0/0) ou aberrantes : ignorées.
            if (c.isPlausible(wp)) built[parentIndex] = c.copy(waypoints = c.waypoints + wp)
        }
        // Waypoint sans cache parente connue : ignoré (il n'aurait pas de sens seul).
    }
    return built
}

private fun isWaypoint(p: GpxPoint) =
    p.type.startsWith("Waypoint", ignoreCase = true) || (!p.hasCacheExtension && p.parent.isNotBlank())

/** Code GC de la cache parente d'un waypoint : extension GSAK, sinon même suffixe que le code (PK1A2B3 → GC1A2B3). */
private fun parentCode(w: GpxPoint): String = when {
    w.parent.isNotBlank() -> w.parent.uppercase(Locale.ROOT)
    w.name.length > 2 -> "GC" + w.name.substring(2).uppercase(Locale.ROOT)
    else -> ""
}

private fun toCache(p: GpxPoint): Cache {
    val code = p.name.uppercase(Locale.ROOT).takeIf { isValidGcCode(it) } ?: ""
    val title = p.gsName.ifBlank { p.urlName }.ifBlank { p.name }.ifBlank { "Cache importée" }
    val longText = listOf(p.gsShortDesc, p.gsLongDesc).map { htmlToText(it) }.filter { it.isNotBlank() }.joinToString("\n\n")
    return Cache(
        name = if (code.isNotBlank() && title != code) "$title ($code)" else title,
        description = longText.ifBlank { p.desc.ifBlank { p.cmt }.takeIf { it != title } ?: "" }.take(8000),
        owner = p.gsOwner,
        ownerId = p.gsOwnerId,
        placedBy = p.gsPlacedBy,
        attributes = p.gsAttributes,
        lat = p.lat,
        lon = p.lon,
        createdAt = p.time ?: System.currentTimeMillis(),
        imported = true,
        type = cacheTypeFromGpx(p.gsType.ifBlank { p.type.substringAfter('|', "") }),
        size = sizeFromGpx(p.gsContainer),
        difficulty = p.gsDifficulty.replace(',', '.').toFloatOrNull(),
        terrain = p.gsTerrain.replace(',', '.').toFloatOrNull(),
        hint = p.gsHint,
        status = if (p.gsArchived) CacheStatus.ARCHIVED else CacheStatus.PUBLISHED,
        gcCode = code,
    )
}

fun cacheTypeFromGpx(type: String): CacheType {
    val t = type.lowercase(Locale.ROOT)
    return when {
        t.isBlank() -> CacheType.OTHER
        "traditional" in t -> CacheType.TRADITIONAL
        "multi" in t -> CacheType.MULTI
        "unknown" in t || "mystery" in t -> CacheType.MYSTERY
        "letterbox" in t -> CacheType.LETTERBOX
        "wherigo" in t -> CacheType.WHERIGO
        "earth" in t -> CacheType.EARTH
        "virtual" in t -> CacheType.VIRTUAL
        "webcam" in t -> CacheType.WEBCAM
        "event" in t || "celebration" in t -> CacheType.EVENT
        else -> CacheType.OTHER
    }
}

fun waypointKindFromGpx(type: String): WaypointKind {
    val t = type.lowercase(Locale.ROOT)
    return when {
        "parking" in t -> WaypointKind.PARKING
        "trailhead" in t -> WaypointKind.TRAILHEAD
        "final" in t -> WaypointKind.FINAL
        "physical stage" in t || "stages of a multicache" in t -> WaypointKind.STAGE
        else -> WaypointKind.REFERENCE // point de référence, étape virtuelle, question…
    }
}

fun sizeFromGpx(container: String): ContainerSize? = when (container.lowercase(Locale.ROOT)) {
    "micro", "nano" -> ContainerSize.MICRO
    "small" -> ContainerSize.SMALL
    "regular" -> ContainerSize.REGULAR
    "large" -> ContainerSize.LARGE
    "other" -> ContainerSize.OTHER
    else -> null
}

private fun parseIsoTime(s: String): Long? {
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss")
    for (pattern in patterns) {
        try {
            return SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(s)?.time
        } catch (_: Exception) {
        }
    }
    return null
}
