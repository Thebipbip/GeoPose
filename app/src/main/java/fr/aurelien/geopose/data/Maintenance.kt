package fr.aurelien.geopose.data

import java.util.UUID

/** Ce qui a été fait lors d'une visite d'entretien. */
enum class VisitAction(val label: String) {
    CHECK("Contrôle"),
    LOGBOOK("Logbook remplacé"),
    REPAIR("Réparation"),
    CONTAINER("Contenant remplacé"),
    MOVED("Cache replacée / déplacée"),
    CLEANED("Nettoyage"),
}

/** État du contenant constaté en arrivant. */
enum class ContainerState(val label: String, val problem: Boolean) {
    OK("Bon état", false),
    DAMAGED("Abîmé", true),
    MISSING("Disparu", true),
}

/** État du logbook constaté en arrivant. */
enum class LogbookState(val label: String, val problem: Boolean) {
    OK("OK", false),
    ALMOST_FULL("Presque plein", true),
    FULL("Plein", true),
    WET("Humide / abîmé", true),
}

/** Une visite d'entretien d'une cache (carnet de maintenance du propriétaire). */
data class Visit(
    val id: String = UUID.randomUUID().toString(),
    val date: Long = System.currentTimeMillis(),
    val actions: Set<VisitAction> = setOf(VisitAction.CHECK),
    val container: ContainerState? = null,
    val logbook: LogbookState? = null,
    val notes: String = "",
    val photos: List<String> = emptyList(),
) {
    /** Problème constaté et non réglé pendant la visite : une nouvelle intervention est nécessaire. */
    val openProblems: List<String>
        get() = buildList {
            when (container) {
                ContainerState.DAMAGED -> if (VisitAction.REPAIR !in actions && VisitAction.CONTAINER !in actions) add("contenant abîmé")
                ContainerState.MISSING -> if (VisitAction.CONTAINER !in actions) add("contenant disparu")
                else -> Unit
            }
            if (logbook?.problem == true && VisitAction.LOGBOOK !in actions) add("logbook ${logbook.label.lowercase()}")
        }

    /** Résumé d'une ligne : actions et états. */
    fun summary(): String = buildList {
        addAll(actions.sortedBy { it.ordinal }.map { it.label })
        container?.takeIf { it != ContainerState.OK }?.let { add("contenant ${it.label.lowercase()}") }
        logbook?.takeIf { it != LogbookState.OK }?.let { add("logbook ${it.label.lowercase()}") }
    }.joinToString(" · ")
}

/** Dernière visite (la plus récente). */
val Cache.lastVisit: Visit? get() = visits.maxByOrNull { it.date }

/** Date de la dernière intervention connue : dernière visite, sinon date de pose. */
val Cache.lastServiceDate: Long get() = maxOf(lastVisit?.date ?: 0L, createdAt)

/** Caches concernées par l'entretien : les miennes (créées ou publiées à mon ID), posées, publiées ou à entretenir. */
fun Cache.isMaintainable(ownerId: String): Boolean =
    (!imported || isOwnedBy(ownerId)) &&
            status in setOf(CacheStatus.PLACED, CacheStatus.PUBLISHED, CacheStatus.MAINTENANCE)

/** Urgence d'entretien, de la plus urgente à la moins urgente. */
enum class Urgency(val label: String, val color: Int) {
    URGENT("À entretenir", 0xFFD32F2F.toInt()),
    SOON("Visite conseillée", 0xFFF57C00.toInt()),
    OK("À jour", 0xFF2E7D32.toInt()),
}

const val VISIT_SOON_DAYS = 180L
const val VISIT_URGENT_DAYS = 365L
private const val DAY_MS = 24L * 3600 * 1000

fun Cache.urgency(now: Long = System.currentTimeMillis()): Urgency {
    val days = (now - lastServiceDate) / DAY_MS
    return when {
        status == CacheStatus.MAINTENANCE || lastVisit?.openProblems?.isNotEmpty() == true -> Urgency.URGENT
        days >= VISIT_URGENT_DAYS -> Urgency.URGENT
        days >= VISIT_SOON_DAYS -> Urgency.SOON
        else -> Urgency.OK
    }
}

/** Texte « il y a 3 mois » pour une date passée. */
fun agoLabel(time: Long, now: Long = System.currentTimeMillis()): String {
    val days = ((now - time) / DAY_MS).coerceAtLeast(0)
    return when {
        days == 0L -> "aujourd'hui"
        days == 1L -> "hier"
        days < 31 -> "il y a $days jours"
        days < 365 -> "il y a ${days / 30} mois"
        else -> "il y a ${days / 365} an" + if (days >= 730) "s" else ""
    }
}

/**
 * Statut après une visite (caches créées dans l'appli seulement) : problème non réglé → « À entretenir » ;
 * cache « À entretenir » remise en état → « Publiée » (ou « Posée » sans code GC).
 */
fun Cache.statusAfterVisit(v: Visit): CacheStatus = when {
    imported -> status
    v.openProblems.isNotEmpty() && status in setOf(CacheStatus.PLACED, CacheStatus.PUBLISHED) -> CacheStatus.MAINTENANCE
    v.openProblems.isEmpty() && status == CacheStatus.MAINTENANCE -> if (isValidGcCode(gcCode)) CacheStatus.PUBLISHED else CacheStatus.PLACED
    else -> status
}
