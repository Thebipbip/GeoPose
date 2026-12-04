package fr.aurelien.geopose.data

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val CACHES_ENTRY = "caches.json"
private const val PHOTOS_PREFIX = "photos/"
private val SAFE_PHOTO_NAME = Regex("""[A-Za-z0-9._-]{1,100}\.jpg""")

/**
 * Sauvegarde complète (caches + photos) dans un fichier .zip. Le fichier est écrit là où
 * l'utilisateur l'a choisi dans le sélecteur Android (Google Drive, stockage local…).
 */
fun writeBackup(out: OutputStream, repo: CacheRepository, photos: PhotoStore): Int {
    val caches = repo.caches.toList()
    ZipOutputStream(out.buffered()).use { zip ->
        zip.putNextEntry(ZipEntry(CACHES_ENTRY))
        zip.write(cachesToJson(caches).toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        caches.flatMap { it.allPhotos }.distinct().forEach { name ->
            val f = photos.file(name)
            if (f.exists()) {
                zip.putNextEntry(ZipEntry(PHOTOS_PREFIX + name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
    return caches.size
}

/** Contenu lu d'une sauvegarde, pas encore appliqué. */
class BackupContent(val caches: List<Cache>, private val photoFiles: Map<String, File>) {
    /** Remplace les données actuelles par celles de la sauvegarde. */
    fun apply(repo: CacheRepository, photos: PhotoStore) {
        // Supprime les anciennes photos, installe celles de la sauvegarde.
        photos.dir.listFiles()?.forEach { it.delete() }
        photoFiles.forEach { (name, tmp) ->
            tmp.copyTo(photos.file(name), overwrite = true)
            tmp.delete()
        }
        repo.replaceAll(caches.map { c ->
            c.copy(
                photos = c.photos.filter { photos.file(it).exists() },
                visits = c.visits.map { v -> v.copy(photos = v.photos.filter { photos.file(it).exists() }) },
            )
        })
    }

    fun discard() = photoFiles.values.forEach { it.delete() }
}

/**
 * Lit une sauvegarde .zip. Les photos sont extraites dans [tmpDir] ; seuls les noms de
 * fichiers sûrs sont acceptés (pas de chemin, pas de « .. »).
 */
fun readBackup(input: InputStream, tmpDir: File): BackupContent {
    tmpDir.deleteRecursively()
    tmpDir.mkdirs()
    var caches: List<Cache>? = null
    val photoFiles = mutableMapOf<String, File>()
    ZipInputStream(input.buffered()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            when {
                entry.isDirectory -> Unit
                entry.name == CACHES_ENTRY -> caches = cachesFromJson(zip.readBytes().toString(Charsets.UTF_8))
                entry.name.startsWith(PHOTOS_PREFIX) -> {
                    val name = entry.name.removePrefix(PHOTOS_PREFIX)
                    if (SAFE_PHOTO_NAME.matches(name)) {
                        val f = File(tmpDir, name)
                        f.outputStream().use { zip.copyTo(it) }
                        photoFiles[name] = f
                    }
                }
            }
            zip.closeEntry()
        }
    }
    return BackupContent(caches ?: throw IllegalArgumentException("Ce fichier n'est pas une sauvegarde GeoPose"), photoFiles)
}
