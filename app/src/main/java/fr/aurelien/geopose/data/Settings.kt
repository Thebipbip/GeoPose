package fr.aurelien.geopose.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

enum class MapStyle(val label: String) {
    STANDARD("OpenStreetMap"),
    TOPO("OpenTopoMap (relief)"),
    OFFLINE("Carte hors ligne (.map)"),
}

enum class CoordFormat(val label: String) {
    DMM("DDM  N 48° 51.396'"),
    DMS("DMS  N 48° 51' 23.76\""),
    HDD("HDD  N 48.856600°"),
    DD("DD  48.856600, 2.352200"),
}

/** Réglages de l'appli, persistés et observables par Compose. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _mapStyle = mutableStateOf(enumOr(prefs.getString("mapStyle", null), MapStyle.STANDARD))
    var mapStyle: MapStyle
        get() = _mapStyle.value
        set(v) { _mapStyle.value = v; prefs.edit().putString("mapStyle", v.name).apply() }

    private val _coordFormat = mutableStateOf(enumOr(prefs.getString("coordFormat", null), CoordFormat.DMM))
    var coordFormat: CoordFormat
        get() = _coordFormat.value
        set(v) { _coordFormat.value = v; prefs.edit().putString("coordFormat", v.name).apply() }

    private val _showCircles = mutableStateOf(prefs.getBoolean("showCircles", true))
    var showCircles: Boolean
        get() = _showCircles.value
        set(v) { _showCircles.value = v; prefs.edit().putBoolean("showCircles", v).apply() }

    private val _showImported = mutableStateOf(prefs.getBoolean("showImported", true))
    var showImported: Boolean
        get() = _showImported.value
        set(v) { _showImported.value = v; prefs.edit().putBoolean("showImported", v).apply() }

    /** Statuts masqués sur la carte (filtre). */
    private val _hiddenStatuses = mutableStateOf(
        prefs.getStringSet("hiddenStatuses", emptySet())!!.mapNotNull { n -> CacheStatus.entries.firstOrNull { it.name == n } }.toSet()
    )
    var hiddenStatuses: Set<CacheStatus>
        get() = _hiddenStatuses.value
        set(v) { _hiddenStatuses.value = v; prefs.edit().putStringSet("hiddenStatuses", v.map { it.name }.toSet()).apply() }

    /** Mon identifiant geocaching.com (pseudo ou ID numérique de propriétaire). */
    private val _ownerId = mutableStateOf(prefs.getString("ownerId", "") ?: "")
    var ownerId: String
        get() = _ownerId.value
        set(v) { _ownerId.value = v; prefs.edit().putString("ownerId", v).apply() }

    /** Mode Maintenance : la carte ne montre que mes caches à suivre, colorées selon l'urgence. */
    private val _maintenanceMode = mutableStateOf(prefs.getBoolean("maintenanceMode", false))
    var maintenanceMode: Boolean
        get() = _maintenanceMode.value
        set(v) { _maintenanceMode.value = v; prefs.edit().putBoolean("maintenanceMode", v).apply() }

    /** Dernières options de logbook papier (format texte, voir LogbookOptions). */
    var logbookOptions: String
        get() = prefs.getString("logbookOptions", "") ?: ""
        set(v) { prefs.edit().putString("logbookOptions", v).apply() }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
