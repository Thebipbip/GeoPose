package fr.aurelien.geopose.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import fr.aurelien.geopose.util.distanceMeters
import java.io.File
import java.util.UUID

/** Distance minimale entre deux caches (règle geocaching : 0,1 mile). */
const val MIN_DISTANCE_M = 161.0

/**
 * Types de caches geocaching.com. [creatable] : types proposés à la création dans l'appli.
 * [physicalMain] : les coordonnées publiées correspondent à un élément physique (règle des 161 m).
 */
enum class CacheType(
    val label: String,
    val gpxType: String,
    val color: Int,
    val creatable: Boolean = false,
    val physicalMain: Boolean = true,
) {
    TRADITIONAL("Cache Traditionnelle", "Geocache|Traditional Cache", 0xFF2E8B3A.toInt(), creatable = true),
    MULTI("Multi-Cache", "Geocache|Multi-cache", 0xFFEF8A00.toInt(), creatable = true),
    MYSTERY("Cache Mystère", "Geocache|Unknown Cache", 0xFF1565C0.toInt(), physicalMain = false),
    LETTERBOX("Letterbox", "Geocache|Letterbox Hybrid", 0xFF283593.toInt()),
    WHERIGO("Wherigo", "Geocache|Wherigo Cache", 0xFF0288D1.toInt(), physicalMain = false),
    EARTH("EarthCache", "Geocache|Earthcache", 0xFF8D6E63.toInt(), physicalMain = false),
    VIRTUAL("Cache Virtuelle", "Geocache|Virtual Cache", 0xFF00838F.toInt(), physicalMain = false),
    WEBCAM("Webcam", "Geocache|Webcam Cache", 0xFF6A1B9A.toInt(), physicalMain = false),
    EVENT("Événement", "Geocache|Event Cache", 0xFFC62828.toInt(), physicalMain = false),
    OTHER("Autre", "Geocache", 0xFF546E7A.toInt(), physicalMain = false),
}

enum class ContainerSize(val label: String) {
    MICRO("Micro"),
    SMALL("Petit"),
    REGULAR("Normal"),
    LARGE("Grand"),
    OTHER("Autre"),
}

/** Cycle de vie d'une cache. */
enum class CacheStatus(val label: String) {
    DRAFT("En projet"),
    PLACED("Posée"),
    PUBLISHED("Publiée"),
    MAINTENANCE("À entretenir"),
    ARCHIVED("Archivée"),
}

/** Type de point additionnel. [physical] : élément physique soumis à la règle des 161 m. */
enum class WaypointKind(val label: String, val physical: Boolean, val gpxSym: String) {
    STAGE("Étape", true, "Physical Stage"),
    FINAL("Emplacement final", true, "Final Location"),
    PARKING("Parking", false, "Parking Area"),
    TRAILHEAD("Début de sentier", false, "Trailhead"),
    REFERENCE("Point de référence", false, "Reference Point"),
}

/** Point additionnel d'une cache (étape de multi, parking, début de sentier, point de référence). */
data class Waypoint(
    val id: String = UUID.randomUUID().toString(),
    val kind: WaypointKind,
    val name: String,
    val lat: Double,
    val lon: Double,
    val accuracy: Float? = null,
)

data class Cache(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val lat: Double,
    val lon: Double,
    /** Précision estimée en mètres (null si point choisi à la main). */
    val accuracy: Float? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** true si la cache vient d'un fichier GPX importé (cache existante d'un autre poseur, etc.). */
    val imported: Boolean = false,
    val type: CacheType = CacheType.TRADITIONAL,
    val waypoints: List<Waypoint> = emptyList(),
    val hint: String = "",
    val size: ContainerSize? = null,
    /** Difficulté et terrain, de 1 à 5 par pas de 0,5. */
    val difficulty: Float? = null,
    val terrain: Float? = null,
    val status: CacheStatus = CacheStatus.PLACED,
    /** Noms des fichiers photo (dans [PhotoStore]). */
    val photos: List<String> = emptyList(),
    /** Code geocaching.com (GCxxxxx), connu après publication ou à l'import. */
    val gcCode: String = "",
    /** Caches importées : propriétaire (pseudo), son ID numérique, et « placée par ». */
    val owner: String = "",
    val ownerId: String = "",
    val placedBy: String = "",
    /** Attributs geocaching.com (ex. « accessible en fauteuil », « pas de chiens »). */
    val attributes: List<CacheAttribute> = emptyList(),
    /** Carnet de maintenance : visites du propriétaire. */
    val visits: List<Visit> = emptyList(),
) {
    /** Toutes les photos : cachette + visites d'entretien. */
    val allPhotos: List<String> get() = photos + visits.flatMap { it.photos }
}

/** Attribut geocaching.com : [id] officiel, [yes] = présent (sinon « non… »). */
data class CacheAttribute(val id: Int, val yes: Boolean, val fallback: String = "")

/** La cache appartient-elle à l'identifiant geocaching.com donné (pseudo ou ID numérique) ? */
fun Cache.isOwnedBy(myId: String): Boolean {
    val id = myId.trim()
    if (id.isEmpty() || !imported) return false
    return owner.equals(id, ignoreCase = true) || placedBy.equals(id, ignoreCase = true) || ownerId == id
}

private val GC_CODE = Regex("""GC[0-9A-Z]{1,7}""")

fun isValidGcCode(code: String) = GC_CODE.matches(code)

/** Lien geocaching.com : page de la cache si le code est connu, sinon carte centrée sur la cache. */
fun Cache.geocachingUrl(): String =
    if (isValidGcCode(gcCode)) "https://coord.info/$gcCode"
    else String.format(java.util.Locale.US, "https://www.geocaching.com/play/map?lat=%.6f&lng=%.6f&zoom=16", lat, lon)

/** Désigne un point : le point principal d'une cache (stageId null) ou une de ses étapes. */
data class PointRef(val cacheId: String, val stageId: String? = null)

/** Un point d'une cache, avec son libellé. */
data class CachePoint(
    val ref: PointRef,
    val cache: Cache,
    val label: String,
    val lat: Double,
    val lon: Double,
    /** null = point principal de la cache. */
    val kind: WaypointKind?,
) {
    /** Élément physique : la règle des 161 m s'applique (sauf cache archivée, qui libère sa zone). */
    val physical get() = (if (kind == null) cache.type.physicalMain else kind.physical) && cache.status != CacheStatus.ARCHIVED
}

/** Distance maximale plausible entre une cache et ses waypoints. */
const val MAX_WAYPOINT_DISTANCE_M = 50_000.0

/**
 * Waypoint aux coordonnées crédibles : ni 0/0 (coordonnées masquées dans les GPX geocaching.com),
 * ni à des dizaines de km de la cache.
 */
fun Cache.isPlausible(w: Waypoint): Boolean =
    kotlin.math.abs(w.lat) > 1e-6 && kotlin.math.abs(w.lon) > 1e-6 &&
            distanceMeters(lat, lon, w.lat, w.lon) < MAX_WAYPOINT_DISTANCE_M

fun Cache.points(): List<CachePoint> =
    listOf(CachePoint(PointRef(id), this, if (type == CacheType.MULTI) "$name — Étape 1" else name, lat, lon, null)) +
            waypoints.filter { !imported || isPlausible(it) }.map { w -> CachePoint(PointRef(id, w.id), this, "$name — ${w.name}", w.lat, w.lon, w.kind) }

/** Stockage local des caches dans un fichier JSON. */
class CacheRepository(context: Context, private val photos: PhotoStore) {
    private val file = File(context.filesDir, "caches.json")

    /** Liste observable par Compose. */
    val caches = mutableStateListOf<Cache>()

    init {
        load()
    }

    fun get(id: String) = caches.firstOrNull { it.id == id }

    fun add(cache: Cache) {
        caches.add(cache)
        save()
    }

    /**
     * Importe des caches (GPX). Une cache importée déjà présente (même code GC, ou même nom
     * à moins de 2 m) est mise à jour ; les caches de l'utilisateur ne sont jamais touchées.
     * Renvoie (ajoutées, mises à jour).
     */
    fun importAll(list: List<Cache>): Pair<Int, Int> {
        var added = 0
        var updated = 0
        list.forEach { n ->
            val i = caches.indexOfFirst { c ->
                (n.gcCode.isNotBlank() && c.gcCode == n.gcCode) ||
                        (c.name == n.name && distanceMeters(c.lat, c.lon, n.lat, n.lon) < 2.0)
            }
            when {
                i < 0 -> { caches.add(n); added++ }
                // Le carnet de maintenance (mes caches publiées) est conservé lors de la mise à jour.
                caches[i].imported -> { caches[i] = n.copy(id = caches[i].id, visits = caches[i].visits); updated++ }
            }
        }
        if (added + updated > 0) save()
        return added to updated
    }

    /** Remplace toutes les caches (restauration d'une sauvegarde). */
    fun replaceAll(list: List<Cache>) {
        caches.clear()
        caches.addAll(list)
        save()
    }

    fun update(cache: Cache) {
        val i = caches.indexOfFirst { it.id == cache.id }
        if (i >= 0) {
            caches[i] = cache
            save()
        }
    }

    fun delete(id: String) {
        get(id)?.allPhotos?.forEach { photos.delete(it) }
        caches.removeAll { it.id == id }
        save()
    }

    fun deleteImported() {
        caches.filter { it.imported }.flatMap { it.allPhotos }.forEach { photos.delete(it) }
        caches.removeAll { it.imported }
        save()
    }

    /** Ajoute ou remplace une visite d'entretien ; met à jour le statut si besoin. Renvoie le nouveau statut. */
    fun saveVisit(cacheId: String, visit: Visit): CacheStatus? {
        val c = get(cacheId) ?: return null
        val old = c.visits.firstOrNull { it.id == visit.id }
        old?.photos?.filterNot { it in visit.photos }?.forEach { photos.delete(it) }
        val visits = if (old != null) c.visits.map { if (it.id == visit.id) visit else it } else c.visits + visit
        // Le statut ne suit que la visite la plus récente.
        val latest = visits.maxBy { it.date }
        val status = if (latest.id == visit.id) c.statusAfterVisit(visit) else c.status
        update(c.copy(visits = visits, status = status))
        return status
    }

    fun deleteVisit(cacheId: String, visitId: String) {
        val c = get(cacheId) ?: return
        c.visits.firstOrNull { it.id == visitId }?.photos?.forEach { photos.delete(it) }
        update(c.copy(visits = c.visits.filterNot { it.id == visitId }))
    }

    fun addPhotos(cacheId: String, names: List<String>) {
        val c = get(cacheId) ?: return
        update(c.copy(photos = c.photos + names))
    }

    fun deletePhoto(cacheId: String, name: String) {
        val c = get(cacheId) ?: return
        photos.delete(name)
        update(c.copy(photos = c.photos - name))
    }

    fun movePoint(ref: PointRef, lat: Double, lon: Double, accuracy: Float?) {
        val c = get(ref.cacheId) ?: return
        update(
            if (ref.stageId == null) c.copy(lat = lat, lon = lon, accuracy = accuracy)
            else c.copy(waypoints = c.waypoints.map { if (it.id == ref.stageId) it.copy(lat = lat, lon = lon, accuracy = accuracy) else it })
        )
    }

    fun addWaypoint(cacheId: String, wp: Waypoint) {
        val c = get(cacheId) ?: return
        update(c.copy(waypoints = c.waypoints + wp))
    }

    fun renameWaypoint(ref: PointRef, name: String, kind: WaypointKind) {
        val c = get(ref.cacheId) ?: return
        update(c.copy(waypoints = c.waypoints.map { if (it.id == ref.stageId) it.copy(name = name, kind = kind) else it }))
    }

    fun deleteWaypoint(ref: PointRef) {
        val c = get(ref.cacheId) ?: return
        update(c.copy(waypoints = c.waypoints.filterNot { it.id == ref.stageId }))
    }

    /** Contenu JSON actuel (pour la sauvegarde). */
    fun toJson(): String = cachesToJson(caches)

    private fun load() {
        if (!file.exists()) return
        try {
            caches.addAll(cachesFromJson(file.readText()))
        } catch (e: Exception) {
            Log.e("CacheRepository", "Lecture de ${file.name} impossible", e)
        }
    }

    private fun save() {
        val json = cachesToJson(caches)
        // Écriture atomique : fichier temporaire puis renommage.
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(file)) {
            file.writeText(json)
            tmp.delete()
        }
    }
}
