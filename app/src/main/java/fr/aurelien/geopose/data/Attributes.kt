package fr.aurelien.geopose.data

/** Libellés français des attributs geocaching.com (identifiants officiels). */
private val ATTRIBUTE_LABELS = mapOf(
    1 to "Chiens admis",
    2 to "Accès ou parking payant",
    3 to "Matériel d'escalade requis",
    4 to "Bateau nécessaire",
    5 to "Équipement de plongée requis",
    6 to "Adaptée aux enfants",
    7 to "Moins d'une heure",
    8 to "Beau point de vue",
    9 to "Randonnée importante",
    10 to "Escalade difficile",
    11 to "Peut nécessiter de marcher dans l'eau",
    12 to "Peut nécessiter de nager",
    13 to "Accessible 24h/24",
    14 to "Recommandée de nuit",
    15 to "Accessible en hiver",
    17 to "Plantes toxiques",
    18 to "Animaux dangereux",
    19 to "Tiques",
    20 to "Mines abandonnées",
    21 to "Falaises / chutes de pierres",
    22 to "Zone de chasse",
    23 to "Zone dangereuse",
    24 to "Accessible en fauteuil roulant",
    25 to "Parking à proximité",
    26 to "Transports en commun",
    27 to "Eau potable à proximité",
    28 to "Toilettes publiques à proximité",
    29 to "Téléphone à proximité",
    30 to "Tables de pique-nique",
    31 to "Camping possible",
    32 to "Vélos autorisés",
    33 to "Motos autorisées",
    34 to "Quads autorisés",
    35 to "Véhicules tout-terrain autorisés",
    36 to "Motoneiges autorisées",
    37 to "Chevaux autorisés",
    38 to "Feux de camp autorisés",
    39 to "Épines / ronces",
    40 to "Discrétion requise",
    41 to "Accessible en poussette",
    42 to "Nécessite une maintenance",
    43 to "Attention au bétail",
    44 to "Lampe torche requise",
    45 to "Lost and Found",
    46 to "Accessible en camping-car",
    47 to "Énigme sur le terrain",
    48 to "Lampe UV requise",
    49 to "Raquettes nécessaires",
    50 to "Skis de fond nécessaires",
    51 to "Outil spécial requis",
    52 to "Cache de nuit",
    53 to "Park and grab (accès rapide)",
    54 to "Bâtiment abandonné",
    55 to "Courte randonnée (< 1 km)",
    56 to "Randonnée moyenne (1–10 km)",
    57 to "Longue randonnée (> 10 km)",
    58 to "Station-service à proximité",
    59 to "Restauration à proximité",
    60 to "Balise sans fil",
    61 to "Cache partenaire",
    62 to "Accès saisonnier",
    63 to "Adaptée aux touristes",
    64 to "Grimper aux arbres",
    65 to "Jardin privé",
    66 to "Travail d'équipe requis",
    67 to "GeoTour",
    69 to "Cache bonus",
    70 to "Power trail",
    71 to "Cache défi (challenge)",
    72 to "Vérificateur de solution geocaching.com",
)

/** Attributs « interdits » dont la forme négative se dit mieux autrement. */
private val NEGATIVE_LABELS = mapOf(
    1 to "Chiens interdits",
    13 to "Pas accessible 24h/24",
    15 to "Pas accessible en hiver",
    32 to "Vélos interdits",
    33 to "Motos interdites",
    34 to "Quads interdits",
    35 to "Véhicules tout-terrain interdits",
    37 to "Chevaux interdits",
    38 to "Feux de camp interdits",
)

/** Libellé lisible d'un attribut (« Non : … » quand il est absent). */
fun CacheAttribute.label(): String {
    val base = ATTRIBUTE_LABELS[id] ?: fallback.ifBlank { "Attribut $id" }
    return if (yes) base else NEGATIVE_LABELS[id] ?: "Non : ${base.replaceFirstChar { it.lowercase() }}"
}

/** Convertit une description HTML (pocket query) en texte lisible. */
fun htmlToText(html: String): String {
    if (html.isBlank()) return ""
    var s = html
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "")
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(p|div|h[1-6]|li|tr)>"), "\n")
        .replace(Regex("(?i)<li[^>]*>"), "• ")
        .replace(Regex("<[^>]+>"), "")
    s = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
    s = Regex("&#(x?)([0-9a-fA-F]+);").replace(s) { m ->
        val code = m.groupValues[2].toIntOrNull(if (m.groupValues[1].isNotEmpty()) 16 else 10)
        code?.let { String(Character.toChars(it)) } ?: m.value
    }
    s = s.replace("&amp;", "&")
    return s.lines().joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}
