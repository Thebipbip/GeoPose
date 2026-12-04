package fr.aurelien.geopose.data

import fr.aurelien.geopose.util.distanceMeters
import fr.aurelien.geopose.util.formatDistance

enum class CheckLevel { OK, WARNING, ERROR }

data class CheckItem(val level: CheckLevel, val text: String)

/** Précision GPS au-delà de laquelle on conseille un nouveau relevé. */
const val GOOD_ACCURACY_M = 10f

/**
 * Vérifie qu'une cache est prête à être soumise à la publication.
 * [others] : tous les points connus (y compris caches importées) pour la règle des 161 m.
 */
fun checkCache(cache: Cache, others: List<CachePoint>): List<CheckItem> {
    val items = mutableListOf<CheckItem>()
    fun ok(t: String) = items.add(CheckItem(CheckLevel.OK, t))
    fun warn(t: String) = items.add(CheckItem(CheckLevel.WARNING, t))
    fun error(t: String) = items.add(CheckItem(CheckLevel.ERROR, t))

    // Règle des 161 m
    val mine = cache.points().filter { it.kind == null || it.kind.physical }
    val foreign = others.filter { it.physical && it.cache.id != cache.id }
    val conflicts = mine.flatMap { p ->
        foreign.map { o -> Triple(p, o, distanceMeters(p.lat, p.lon, o.lat, o.lon)) }
    }.filter { it.third < MIN_DISTANCE_M }
    if (conflicts.isEmpty()) ok("Distance de 161 m respectée")
    else conflicts.sortedBy { it.third }.forEach { (p, o, d) ->
        error("« ${p.label} » est à ${formatDistance(d)} de « ${o.label} » (161 m minimum)")
    }

    // Multi-cache : étapes et final
    if (cache.type == CacheType.MULTI) {
        if (cache.waypoints.none { it.kind == WaypointKind.FINAL }) error("Multi-cache sans emplacement final")
        else ok("Emplacement final défini")
        if (cache.waypoints.none { it.kind == WaypointKind.STAGE } && cache.waypoints.none { it.kind == WaypointKind.FINAL }) {
            warn("Multi-cache sans étape intermédiaire")
        }
    }

    // Précision des coordonnées des éléments physiques
    val physical = listOf(Triple("Coordonnées de la cache", cache.accuracy, true)) +
            cache.waypoints.filter { it.kind.physical }.map { Triple(it.name, it.accuracy, false) }
    val unmeasured = physical.filter { it.second == null }.map { it.first }
    val imprecise = physical.filter { (it.second ?: 0f) > GOOD_ACCURACY_M }
    when {
        unmeasured.isNotEmpty() -> warn("Pas de relevé GPS sur place : ${unmeasured.joinToString()}")
        imprecise.isNotEmpty() -> warn(
            "Précision GPS faible : " + imprecise.joinToString { "${it.first} (±${it.second!!.toInt()} m)" }
        )
        else -> ok("Coordonnées relevées au GPS (≤ ${GOOD_ACCURACY_M.toInt()} m)")
    }

    // Fiche
    if (cache.name.isBlank() || Regex("""Cache \d+""").matches(cache.name)) warn("Donne un vrai nom à la cache")
    else ok("Nom : ${cache.name}")
    if (cache.size == null) error("Taille du contenant non renseignée") else ok("Taille : ${cache.size.label}")
    if (cache.difficulty == null || cache.terrain == null) error("Difficulté / terrain non renseignés")
    else ok("Difficulté ${fmtNote(cache.difficulty)} / Terrain ${fmtNote(cache.terrain)}")
    if (cache.description.isBlank()) error("Description vide") else ok("Description renseignée")
    if (cache.hint.isBlank()) warn("Pas d'indice") else ok("Indice renseigné")
    if (cache.photos.isEmpty()) warn("Aucune photo de la cachette") else ok("${cache.photos.size} photo(s)")
    return items
}

fun fmtNote(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString().replace('.', ',')
