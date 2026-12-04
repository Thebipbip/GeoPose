package fr.aurelien.geopose.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import java.io.File

private const val BASE_URL = "https://download.mapsforge.org/maps/v5/europe/france/"

/** Région téléchargeable (carte vectorielle Mapsforge). [sizeMb] est indicatif. */
data class MapRegion(val id: String, val label: String, val sizeMb: Int) {
    val url get() = "$BASE_URL$id.map"
    val fileName get() = "$id.map"
}

val FRANCE_REGIONS = listOf(
    MapRegion("alsace", "Alsace", 86),
    MapRegion("aquitaine", "Aquitaine", 212),
    MapRegion("auvergne", "Auvergne", 115),
    MapRegion("basse-normandie", "Basse-Normandie", 104),
    MapRegion("bourgogne", "Bourgogne", 153),
    MapRegion("bretagne", "Bretagne", 209),
    MapRegion("centre", "Centre", 176),
    MapRegion("champagne-ardenne", "Champagne-Ardenne", 80),
    MapRegion("corse", "Corse", 26),
    MapRegion("franche-comte", "Franche-Comté", 89),
    MapRegion("haute-normandie", "Haute-Normandie", 79),
    MapRegion("ile-de-france", "Île-de-France", 201),
    MapRegion("languedoc-roussillon", "Languedoc-Roussillon", 179),
    MapRegion("limousin", "Limousin", 73),
    MapRegion("lorraine", "Lorraine", 123),
    MapRegion("midi-pyrenees", "Midi-Pyrénées", 249),
    MapRegion("nord-pas-de-calais", "Nord-Pas-de-Calais", 160),
    MapRegion("pays-de-la-loire", "Pays de la Loire", 239),
    MapRegion("picardie", "Picardie", 106),
    MapRegion("poitou-charentes", "Poitou-Charentes", 147),
    MapRegion("provence-alpes-cote-d-azur", "Provence-Alpes-Côte d'Azur", 234),
    MapRegion("rhone-alpes", "Rhône-Alpes", 343),
    MapRegion("guadeloupe", "Guadeloupe", 17),
    MapRegion("guyane", "Guyane", 16),
    MapRegion("martinique", "Martinique", 14),
    MapRegion("mayotte", "Mayotte", 8),
    MapRegion("reunion", "La Réunion", 22),
)

/** Avancement d'un téléchargement en cours. */
data class DownloadProgress(val downloadId: Long, val bytes: Long, val total: Long) {
    val fraction: Float? get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else null
}

/**
 * Cartes hors ligne Mapsforge (.map), téléchargées par l'appli via le gestionnaire de
 * téléchargement d'Android (gros fichiers, reprise après coupure, notification).
 */
class OfflineMaps(private val context: Context) {
    private val dm = context.getSystemService(DownloadManager::class.java)
    private val prefs = context.getSharedPreferences("offline_maps", Context.MODE_PRIVATE)
    private val dir: File = (context.getExternalFilesDir("maps") ?: File(context.filesDir, "maps")).apply { mkdirs() }

    /** Cartes installées et utilisables. */
    val files = mutableStateListOf<File>()

    /** Téléchargements en cours, par identifiant de région. */
    val downloads = mutableStateMapOf<String, DownloadProgress>()

    init {
        refreshFiles()
        poll()
    }

    fun isInstalled(region: MapRegion) = files.any { it.name == region.fileName }

    fun download(region: MapRegion) {
        if (downloads.containsKey(region.id) || isInstalled(region)) return
        File(dir, region.fileName + ".download").delete()
        val request = DownloadManager.Request(Uri.parse(region.url))
            .setTitle("Carte ${region.label}")
            .setDescription("GeoPose — carte hors ligne")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(File(dir, region.fileName + ".download")))
            .addRequestHeader("User-Agent", "GeoPose/1.0 (Android)")
        val id = dm.enqueue(request)
        prefs.edit().putLong(region.id, id).apply()
        downloads[region.id] = DownloadProgress(id, 0, region.sizeMb * 1_048_576L)
    }

    fun cancel(region: MapRegion) {
        val id = prefs.getLong(region.id, -1)
        if (id >= 0) dm.remove(id)
        prefs.edit().remove(region.id).apply()
        downloads.remove(region.id)
        File(dir, region.fileName + ".download").delete()
    }

    fun delete(file: File) {
        file.delete()
        refreshFiles()
    }

    /**
     * Met à jour l'avancement des téléchargements et installe ceux qui sont terminés.
     * Renvoie les messages à afficher (carte prête, échec…). À appeler régulièrement.
     */
    fun poll(): List<String> {
        val messages = mutableListOf<String>()
        FRANCE_REGIONS.forEach { region ->
            val id = prefs.getLong(region.id, -1)
            if (id < 0) return@forEach
            val cursor = dm.query(DownloadManager.Query().setFilterById(id))
            if (cursor == null || !cursor.moveToFirst()) {
                cursor?.close()
                prefs.edit().remove(region.id).apply()
                downloads.remove(region.id)
                return@forEach
            }
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val bytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            cursor.close()
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    prefs.edit().remove(region.id).apply()
                    downloads.remove(region.id)
                    val part = File(dir, region.fileName + ".download")
                    val target = File(dir, region.fileName)
                    if (isMapsforge(part)) {
                        target.delete()
                        if (part.renameTo(target)) messages += "Carte ${region.label} prête" else messages += "Installation de ${region.label} impossible"
                    } else {
                        part.delete()
                        messages += "Fichier ${region.label} invalide"
                    }
                    refreshFiles()
                }
                DownloadManager.STATUS_FAILED -> {
                    prefs.edit().remove(region.id).apply()
                    downloads.remove(region.id)
                    dm.remove(id)
                    messages += "Échec du téléchargement de ${region.label}"
                }
                else -> downloads[region.id] = DownloadProgress(id, bytes, if (total > 0) total else region.sizeMb * 1_048_576L)
            }
        }
        return messages
    }

    private fun refreshFiles() {
        files.clear()
        files.addAll(dir.listFiles { f -> f.isFile && f.name.endsWith(".map", ignoreCase = true) }.orEmpty().sortedBy { it.name })
    }

    private fun isMapsforge(f: File): Boolean = try {
        f.inputStream().use { inp -> String(ByteArray(20).also { inp.read(it) }, Charsets.US_ASCII) == "mapsforge binary OSM" }
    } catch (_: Exception) {
        false
    }
}
