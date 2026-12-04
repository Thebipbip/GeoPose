package fr.aurelien.geopose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import fr.aurelien.geopose.data.CacheRepository
import fr.aurelien.geopose.data.OfflineMaps
import fr.aurelien.geopose.data.PhotoStore
import fr.aurelien.geopose.data.Settings
import fr.aurelien.geopose.ui.GeoPoseApp
import fr.aurelien.geopose.ui.theme.GeoPoseTheme
import org.osmdroid.config.Configuration
import org.osmdroid.mapsforge.MapsForgeTileSource
import java.io.File

class MainActivity : ComponentActivity() {
    private val photos by lazy { PhotoStore(applicationContext) }
    private val repo by lazy { CacheRepository(applicationContext, photos) }
    private val settings by lazy { Settings(applicationContext) }
    private val offlineMaps by lazy { OfflineMaps(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // osmdroid : configuration + User-Agent obligatoire pour les tuiles OpenStreetMap.
        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = "GeoPose/1.0 (Android; osmdroid)"
            // Sur Android 10+, le stockage externe par défaut n'est plus accessible :
            // on place le cache des tuiles dans le dossier privé de l'appli.
            osmdroidBasePath = File(filesDir, "osmdroid").apply { mkdirs() }
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles").apply { mkdirs() }
            tileDownloadThreads = 4
            tileFileSystemCacheMaxBytes = 200L * 1024 * 1024
        }
        // Moteur de rendu des cartes hors ligne Mapsforge.
        MapsForgeTileSource.createInstance(application)

        enableEdgeToEdge()
        setContent {
            GeoPoseTheme {
                GeoPoseApp(repo, settings, offlineMaps, photos)
            }
        }
    }
}
