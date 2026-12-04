package fr.aurelien.geopose.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.aurelien.geopose.data.BackupContent
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CacheAttribute
import fr.aurelien.geopose.data.isOwnedBy
import fr.aurelien.geopose.data.label
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CheckItem
import fr.aurelien.geopose.data.CheckLevel
import fr.aurelien.geopose.data.PhotoStore
import fr.aurelien.geopose.data.checkCache
import fr.aurelien.geopose.data.geocachingUrl
import fr.aurelien.geopose.data.isValidGcCode
import fr.aurelien.geopose.data.fmtNote
import fr.aurelien.geopose.data.readBackup
import fr.aurelien.geopose.data.writeBackup
import fr.aurelien.geopose.data.CachePoint
import fr.aurelien.geopose.data.CacheRepository
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.data.MIN_DISTANCE_M
import fr.aurelien.geopose.data.MapStyle
import fr.aurelien.geopose.data.OfflineMaps
import fr.aurelien.geopose.data.PointRef
import fr.aurelien.geopose.data.Settings
import fr.aurelien.geopose.data.Waypoint
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.data.points
import fr.aurelien.geopose.data.Urgency
import fr.aurelien.geopose.data.Visit
import fr.aurelien.geopose.data.isMaintainable
import fr.aurelien.geopose.data.lastVisit
import fr.aurelien.geopose.data.urgency
import fr.aurelien.geopose.util.LogbookOptions
import fr.aurelien.geopose.util.buildLogbookPdf
import fr.aurelien.geopose.util.logbookInfo
import fr.aurelien.geopose.util.distanceMeters
import fr.aurelien.geopose.util.formatCoords
import fr.aurelien.geopose.util.formatDistance
import fr.aurelien.geopose.util.navigateTo
import fr.aurelien.geopose.util.openUrl
import fr.aurelien.geopose.util.buildCachesPdf
import fr.aurelien.geopose.util.sharePdf
import fr.aurelien.geopose.util.parseGpx
import fr.aurelien.geopose.util.shareGpx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint

/** Point en cours de placement (pas encore enregistré). */
private data class Selection(val point: GeoPoint, val accuracy: Float? = null)

/** Ce que l'on est en train de placer sur la carte. */
private sealed interface Placing {
    /** La règle des 161 m s'applique-t-elle au point placé ? */
    val physical: Boolean

    data object NewCache : Placing { override val physical = true }
    data class AddWaypoint(val cacheId: String, val kind: WaypointKind) : Placing { override val physical = kind.physical }
    data class Move(val ref: PointRef, override val physical: Boolean) : Placing
}

@Composable
fun GeoPoseApp(repo: CacheRepository, settings: Settings, offlineMaps: OfflineMaps, photos: PhotoStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    // --- Permissions de localisation ---
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    var hasLocation by remember { mutableStateOf(granted()) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasLocation = granted()
    }
    val locationPerms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    LaunchedEffect(Unit) { if (!hasLocation) permLauncher.launch(locationPerms) }

    // --- Imports de fichiers ---
    val gpxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { parseGpx(it) } ?: emptyList() }
            }
            parsed.onSuccess { list ->
                val (added, updated) = repo.importAll(list)
                toast(
                    when {
                        list.isEmpty() -> "Aucune cache trouvée dans ce fichier"
                        added == 0 && updated == 0 -> "Toutes ces caches sont déjà présentes"
                        updated == 0 -> "$added cache(s) importée(s)"
                        else -> "$added cache(s) importée(s), $updated mise(s) à jour"
                    }
                )
            }.onFailure { toast("Fichier GPX illisible") }
        }
    }
    // --- Photos ---
    var photoTargetCacheId by remember { mutableStateOf<String?>(null) }
    var pendingCamera by remember { mutableStateOf<Pair<java.io.File, android.net.Uri>?>(null) }
    fun importPhotos(cacheId: String, uris: List<android.net.Uri>, cleanup: () -> Unit = {}) {
        scope.launch {
            val names = withContext(Dispatchers.IO) {
                uris.mapNotNull { runCatching { photos.importImage(it) }.getOrNull() }.also { cleanup() }
            }
            if (names.isNotEmpty()) repo.addPhotos(cacheId, names)
            if (names.size < uris.size) toast("Certaines photos n'ont pas pu être ajoutées")
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val target = pendingCamera
        val cacheId = photoTargetCacheId
        pendingCamera = null
        if (ok && target != null && cacheId != null) importPhotos(cacheId, listOf(target.second)) { target.first.delete() }
        else target?.first?.delete()
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        val cacheId = photoTargetCacheId
        if (uris.isNotEmpty() && cacheId != null) importPhotos(cacheId, uris)
    }

    // --- Sauvegarde / restauration (Google Drive via le sélecteur Android) ---
    var pendingRestore by remember { mutableStateOf<BackupContent?>(null) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { writeBackup(it, repo, photos) } }
            }
            result.onSuccess { toast("Sauvegarde terminée ($it caches)") }.onFailure { toast("Échec de la sauvegarde") }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { readBackup(it, java.io.File(context.cacheDir, "restore")) }
                }
            }
            result.onSuccess { pendingRestore = it }.onFailure { toast(it.message ?: "Sauvegarde illisible") }
        }
    }

    // Suivi des téléchargements de cartes hors ligne.
    LaunchedEffect(Unit) {
        while (true) {
            val messages = offlineMaps.poll()
            messages.forEach { toast(it) }
            if (messages.any { it.endsWith("prête") }) settings.mapStyle = MapStyle.OFFLINE
            delay(if (offlineMaps.downloads.isEmpty()) 5_000 else 1_000)
        }
    }

    // --- État de l'écran ---
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var placing by remember { mutableStateOf<Placing?>(null) }
    var selection by remember { mutableStateOf<Selection?>(null) }
    var opened by remember { mutableStateOf<PointRef?>(null) }
    var editingCache by remember { mutableStateOf<Cache?>(null) }
    var editingWaypoint by remember { mutableStateOf<Pair<PointRef, Waypoint>?>(null) }
    var creatingCache by remember { mutableStateOf(false) }
    var showGps by remember { mutableStateOf(false) }
    var showTarget by remember { mutableStateOf(false) }
    var showOfflineMaps by remember { mutableStateOf(false) }
    var showList by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Cache?>(null) }
    var confirmDeleteWaypoint by remember { mutableStateOf<CachePoint?>(null) }
    var confirmDeleteImported by remember { mutableStateOf(false) }
    var centerRequest by remember { mutableStateOf<CenterRequest?>(null) }
    var recenterRequest by remember { mutableIntStateOf(0) }
    var viewingPhoto by remember { mutableStateOf<Pair<String, String>?>(null) } // cacheId, photo
    var compassTarget by remember { mutableStateOf<CachePoint?>(null) }
    var verifyingCacheId by remember { mutableStateOf<String?>(null) }
    var showPdfSelection by remember { mutableStateOf(false) }
    var showLegend by remember { mutableStateOf(false) }
    // Entretien : visite en cours de saisie (cache, visite existante ou null), carnet, tournée, logbooks.
    var editingVisit by remember { mutableStateOf<Pair<String, Visit?>?>(null) }
    var historyCacheId by remember { mutableStateOf<String?>(null) }
    var showMaintenanceList by remember { mutableStateOf(false) }
    var logbookPreselect by remember { mutableStateOf<Set<String>?>(null) }
    var suggestLogbookFor by remember { mutableStateOf<String?>(null) }

    val fmt = settings.coordFormat
    val allCaches = repo.caches.toList()
    val allPoints = allCaches.flatMap { it.points() }
    val maintenance = settings.maintenanceMode
    val maintainable = allCaches.filter { it.isMaintainable(settings.ownerId) }
    val visiblePoints = allPoints.filter { p ->
        when {
            p.cache.id == opened?.cacheId -> true
            // Mode Maintenance : seulement mes caches à suivre.
            maintenance -> p.cache.isMaintainable(settings.ownerId)
            p.cache.imported -> settings.showImported
            else -> p.cache.status !in settings.hiddenStatuses
        }
    }
    val urgencyColors = if (maintenance) maintainable.associate { it.id to it.urgency().color } else emptyMap()
    // Caches pour lesquelles on peut imprimer un logbook : les miennes, non archivées.
    val logbookCandidates = allCaches.filter { (!it.imported || it.isOwnedBy(settings.ownerId)) && it.status != CacheStatus.ARCHIVED }
    val openedCache = opened?.let { ref -> allCaches.firstOrNull { it.id == ref.cacheId } }
    val importedCount = allCaches.count { it.imported }
    val ownedCount = allCaches.count { it.isOwnedBy(settings.ownerId) }

    fun startPlacing(p: Placing) {
        placing = p; selection = null
        if (p !is Placing.Move) opened = null
    }

    fun cancelPlacing() {
        val p = placing
        placing = null; selection = null
        if (p is Placing.AddWaypoint) opened = PointRef(p.cacheId)
        if (p is Placing.Move) opened = p.ref
    }

    fun setSelection(point: GeoPoint, accuracy: Float? = null, center: Boolean = false) {
        if (placing == null) { placing = Placing.NewCache; opened = null }
        selection = Selection(point, accuracy)
        if (center) centerRequest = CenterRequest(point, zoom = 17.0)
    }

    // Règle des 161 m : seulement entre éléments physiques de caches différentes.
    val excludedCacheId = when (val p = placing) {
        is Placing.AddWaypoint -> p.cacheId
        is Placing.Move -> p.ref.cacheId
        else -> null
    }
    val conflicts = selection?.takeIf { placing?.physical == true }?.let { s ->
        allPoints.filter { it.physical && it.cache.id != excludedCacheId }
            .map { it to distanceMeters(s.point.latitude, s.point.longitude, it.lat, it.lon) }
            .sortedBy { it.second }
    } ?: emptyList()
    val tooClose = conflicts.filter { it.second < MIN_DISTANCE_M }

    BackHandler(enabled = placing != null) { cancelPlacing() }
    BackHandler(enabled = placing == null && opened != null) { opened = null }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    fun closeDrawerThen(action: () -> Unit) {
        scope.launch { drawerState.close() }
        action()
    }

    fun addWaypointAt(cacheId: String, kind: WaypointKind, s: Selection) {
        val c = repo.get(cacheId) ?: return
        val name = when (kind) {
            WaypointKind.STAGE -> "Étape ${c.waypoints.count { it.kind == WaypointKind.STAGE } + 2}"
            WaypointKind.FINAL -> "Final"
            else -> kind.label
        }
        val wp = Waypoint(kind = kind, name = name, lat = s.point.latitude, lon = s.point.longitude, accuracy = s.accuracy)
        repo.addWaypoint(cacheId, wp)
        placing = null; selection = null
        opened = PointRef(cacheId, wp.id)
    }

    fun confirmPlacement() {
        val s = selection ?: return
        when (val p = placing) {
            Placing.NewCache -> showTarget = true
            is Placing.AddWaypoint -> addWaypointAt(p.cacheId, p.kind, s)
            is Placing.Move -> {
                repo.movePoint(p.ref, s.point.latitude, s.point.longitude, s.accuracy)
                placing = null; selection = null
                opened = p.ref
            }
            null -> Unit
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Pas de glissement quand le menu est fermé : le geste sert à déplacer la carte.
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            SideMenu(
                settings = settings,
                cacheCount = allCaches.size,
                importedCount = importedCount,
                ownedCount = ownedCount,
                offlineMaps = offlineMaps.files.toList(),
                downloadingCount = offlineMaps.downloads.size,
                onList = { closeDrawerThen { showList = true } },
                onImportGpx = { closeDrawerThen { gpxLauncher.launch(arrayOf("*/*")) } },
                onExportGpx = {
                    closeDrawerThen {
                        val mine = allCaches.filter { !it.imported }
                        if (mine.isEmpty()) toast("Aucune cache à exporter") else shareGpx(context, mine, "mes_caches")
                    }
                },
                onEmailPdf = {
                    closeDrawerThen {
                        if (allCaches.none { !it.imported }) toast("Aucune cache créée à envoyer") else showPdfSelection = true
                    }
                },
                onDeleteImported = { closeDrawerThen { confirmDeleteImported = true } },
                onOfflineMaps = { closeDrawerThen { showOfflineMaps = true } },
                onBackup = {
                    closeDrawerThen {
                        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                        backupLauncher.launch("geopose_sauvegarde_$date.zip")
                    }
                },
                onRestore = { closeDrawerThen { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) } },
                onLegend = { closeDrawerThen { showLegend = true } },
                onMaintenanceList = { closeDrawerThen { settings.maintenanceMode = true; showMaintenanceList = true } },
                onLogbooks = {
                    closeDrawerThen {
                        logbookPreselect = logbookCandidates.filter { it.needsNewLogbook() }.map { it.id }.toSet()
                    }
                },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            OsmMap(
                points = visiblePoints,
                mapStyle = settings.mapStyle,
                offlineMaps = offlineMaps.files.toList(),
                showCircles = settings.showCircles,
                selected = selection?.point,
                selectedConflict = tooClose.isNotEmpty(),
                highlightedCacheId = openedCache?.id ?: excludedCacheId,
                showMyLocation = hasLocation,
                centerRequest = centerRequest,
                ownerId = settings.ownerId,
                recenterRequest = recenterRequest,
                colorOverride = urgencyColors,
                onMapTap = { p -> setSelection(p) },
                onPointTap = { pt ->
                    if (placing != null) setSelection(GeoPoint(pt.lat, pt.lon)) else opened = pt.ref
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Menu en haut à gauche
            SmallFloatingActionButton(
                onClick = { scope.launch { drawerState.open() } },
                modifier = Modifier.safeDrawingPadding().padding(12.dp).align(Alignment.TopStart),
            ) { Text("☰", style = MaterialTheme.typography.titleLarge) }

            // Bandeau du mode Maintenance (en haut au centre) : touche pour quitter.
            if (maintenance) {
                Card(
                    onClick = { settings.maintenanceMode = false },
                    modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    elevation = CardDefaults.cardElevation(4.dp),
                ) {
                    Text(
                        "🔧 Mode Maintenance  ✕", fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            // En haut à droite : recentrer sur ma position, puis légende de la carte.
            Column(
                Modifier.safeDrawingPadding().padding(12.dp).align(Alignment.TopEnd),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = { if (hasLocation) recenterRequest++ else permLauncher.launch(locationPerms) },
                ) { MyLocationIcon(MaterialTheme.colorScheme.primary) }
                SmallFloatingActionButton(onClick = { showLegend = true }) {
                    Text("?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }

            Box(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp)) {
                val p = placing
                when {
                    p != null -> PlacementPanel(
                        title = when (p) {
                            Placing.NewCache -> "Nouveau point"
                            is Placing.AddWaypoint -> "${p.kind.label} — ${repo.get(p.cacheId)?.name.orEmpty()}"
                            is Placing.Move -> "Déplacer : " + (allPoints.firstOrNull { it.ref == p.ref }?.label ?: "")
                        },
                        physical = p.physical,
                        selection = selection,
                        coordFormat = fmt,
                        tooClose = tooClose.map { it.first.label to it.second },
                        nearest = conflicts.firstOrNull()?.let { it.first.label to it.second },
                        confirmLabel = when (p) {
                            Placing.NewCache -> if (tooClose.isNotEmpty()) "Poser quand même…" else "Poser ici…"
                            is Placing.AddWaypoint -> "Ajouter"
                            is Placing.Move -> "Valider"
                        },
                        onGps = { if (hasLocation) showGps = true else permLauncher.launch(locationPerms) },
                        onConfirm = { confirmPlacement() },
                        onCancel = { cancelPlacing() },
                    )
                    openedCache != null -> CachePanel(
                        cache = openedCache,
                        owned = openedCache.isOwnedBy(settings.ownerId),
                        focused = opened!!,
                        coordFormat = fmt,
                        onFocus = { pt ->
                            opened = pt.ref
                            centerRequest = CenterRequest(GeoPoint(pt.lat, pt.lon))
                        },
                        onEdit = { editingCache = openedCache },
                        onMove = { pt ->
                            startPlacing(Placing.Move(pt.ref, pt.physical))
                            centerRequest = CenterRequest(GeoPoint(pt.lat, pt.lon))
                        },
                        onEditWaypoint = { pt -> openedCache.waypoints.firstOrNull { it.id == pt.ref.stageId }?.let { editingWaypoint = pt.ref to it } },
                        onDeleteWaypoint = { pt -> confirmDeleteWaypoint = pt },
                        onAddWaypoint = { kind -> startPlacing(Placing.AddWaypoint(openedCache.id, kind)) },
                        onCompass = { pt -> compassTarget = pt },
                        onVerify = { verifyingCacheId = openedCache.id },
                        checkSummary = if (openedCache.imported) null else checkCache(openedCache, allPoints),
                        photoStore = photos,
                        onTakePhoto = {
                            photoTargetCacheId = openedCache.id
                            val target = photos.newCameraTarget()
                            pendingCamera = target
                            try { cameraLauncher.launch(target.second) } catch (_: Exception) { toast("Aucun appareil photo disponible") }
                        },
                        onPickPhotos = {
                            photoTargetCacheId = openedCache.id
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onOpenPhoto = { name -> viewingPhoto = openedCache.id to name },
                        showMaintenance = !openedCache.imported || openedCache.isOwnedBy(settings.ownerId),
                        onAddVisit = { editingVisit = openedCache.id to null },
                        onVisitHistory = { historyCacheId = openedCache.id },
                        onLogbook = { logbookPreselect = setOf(openedCache.id) },
                        onShare = { shareGpx(context, listOf(openedCache), openedCache.name) },
                        onGeocaching = { openUrl(context, openedCache.geocachingUrl()) },
                        onDelete = { confirmDelete = openedCache },
                        onClose = { opened = null },
                    )
                    maintenance -> ExtendedFloatingActionButton(onClick = { showMaintenanceList = true }) {
                        val todo = maintainable.count { it.urgency() != Urgency.OK }
                        Text("🔧 Tournée de maintenance" + if (todo > 0) " ($todo à visiter)" else "")
                    }
                    else -> ExtendedFloatingActionButton(onClick = {
                        if (hasLocation) showGps = true else permLauncher.launch(locationPerms)
                    }) { Text("📍 Relevé de coordonnées") }
                }
            }
        }
    }

    // --- Dialogues ---
    if (showGps) {
        GpsAveragingDialog(
            coordFormat = fmt,
            onUse = { p, acc ->
                showGps = false
                val free = placing == null || placing == Placing.NewCache
                setSelection(p, acc, center = true)
                if (free) showTarget = true
            },
            onDismiss = { showGps = false },
        )
    }

    if (showTarget && selection != null) {
        val s = selection!!
        PointTargetDialog(
            lat = s.point.latitude,
            lon = s.point.longitude,
            myCaches = allCaches.filter { !it.imported },
            allPoints = allPoints,
            onNewCache = { showTarget = false; creatingCache = true },
            onWaypoint = { cacheId, kind -> showTarget = false; addWaypointAt(cacheId, kind, s) },
            onDismiss = { showTarget = false },
        )
    }

    if (showOfflineMaps) {
        OfflineMapsDialog(
            installed = offlineMaps.files.toList(),
            downloads = offlineMaps.downloads.toMap(),
            onDownload = { offlineMaps.download(it); toast("Téléchargement de ${it.label} lancé") },
            onCancel = { offlineMaps.cancel(it) },
            onDelete = { f ->
                offlineMaps.delete(f)
                if (offlineMaps.files.isEmpty() && settings.mapStyle == MapStyle.OFFLINE) settings.mapStyle = MapStyle.STANDARD
            },
            onDismiss = { showOfflineMaps = false },
        )
    }

    if (creatingCache && selection != null) {
        CacheDialog(
            title = "Nouvelle cache",
            initial = null,
            defaultName = "Cache ${allCaches.count { !it.imported } + 1}",
            warning = tooClose.firstOrNull()?.let { "⚠ À ${formatDistance(it.second)} de « ${it.first.label} » (minimum 161 m)" },
            onConfirm = { d ->
                val s = selection!!
                val c = Cache(
                    name = d.name, type = d.type, description = d.description, hint = d.hint, status = d.status,
                    size = d.size, difficulty = d.difficulty, terrain = d.terrain, gcCode = d.gcCode,
                    lat = s.point.latitude, lon = s.point.longitude, accuracy = s.accuracy,
                )
                repo.add(c)
                creatingCache = false; placing = null; selection = null
                opened = PointRef(c.id)
            },
            onDismiss = { creatingCache = false },
        )
    }

    editingCache?.let { c ->
        CacheDialog(
            title = "Modifier la cache",
            initial = c,
            defaultName = c.name,
            warning = null,
            onConfirm = { d ->
                repo.update(
                    c.copy(
                        name = d.name, type = d.type, description = d.description, hint = d.hint, status = d.status,
                        size = d.size, difficulty = d.difficulty, terrain = d.terrain, gcCode = d.gcCode,
                    )
                )
                editingCache = null
            },
            onDismiss = { editingCache = null },
        )
    }

    editingWaypoint?.let { (ref, wp) ->
        WaypointDialog(
            initialName = wp.name,
            initialKind = wp.kind,
            onConfirm = { name, kind -> repo.renameWaypoint(ref, name, kind); editingWaypoint = null },
            onDismiss = { editingWaypoint = null },
        )
    }

    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Supprimer « ${c.name} » ?") },
            text = { Text(if (c.waypoints.isEmpty()) "Cette action est définitive." else "La cache et ses ${c.waypoints.size} point(s) seront supprimés définitivement.") },
            confirmButton = {
                TextButton(onClick = { repo.delete(c.id); confirmDelete = null; opened = null }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Annuler") } },
        )
    }

    confirmDeleteWaypoint?.let { pt ->
        AlertDialog(
            onDismissRequest = { confirmDeleteWaypoint = null },
            title = { Text("Supprimer « ${pt.label} » ?") },
            confirmButton = {
                TextButton(onClick = {
                    repo.deleteWaypoint(pt.ref); confirmDeleteWaypoint = null; opened = PointRef(pt.ref.cacheId)
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteWaypoint = null }) { Text("Annuler") } },
        )
    }

    if (confirmDeleteImported) {
        AlertDialog(
            onDismissRequest = { confirmDeleteImported = false },
            title = { Text("Supprimer les $importedCount caches importées ?") },
            text = { Text("Tes propres caches sont conservées.") },
            confirmButton = {
                TextButton(onClick = {
                    repo.deleteImported(); confirmDeleteImported = false
                    if (openedCache?.imported == true) opened = null
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteImported = false }) { Text("Annuler") } },
        )
    }

    viewingPhoto?.let { (cacheId, name) ->
        PhotoViewerDialog(
            store = photos, name = name,
            onDelete = { repo.deletePhoto(cacheId, name); viewingPhoto = null },
            onDismiss = { viewingPhoto = null },
        )
    }

    compassTarget?.let { pt ->
        CompassDialog(
            target = pt, coordFormat = fmt,
            onExternalNav = { navigateTo(context, pt.lat, pt.lon, pt.label) },
            onDismiss = { compassTarget = null },
        )
    }

    verifyingCacheId?.let { id ->
        val c = repo.get(id)
        if (c != null) {
            VerificationDialog(
                cacheName = c.name,
                items = checkCache(c, allPoints),
                status = c.status,
                onMarkPublished = { repo.update(c.copy(status = CacheStatus.PUBLISHED)); verifyingCacheId = null },
                onDismiss = { verifyingCacheId = null },
            )
        }
    }

    pendingRestore?.let { content ->
        AlertDialog(
            onDismissRequest = { content.discard(); pendingRestore = null },
            title = { Text("Restaurer la sauvegarde ?") },
            text = {
                Text(
                    "La sauvegarde contient ${content.caches.size} cache(s). " +
                            "Elle remplacera les ${allCaches.size} cache(s) et les photos actuellement dans l'appli."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    content.apply(repo, photos)
                    pendingRestore = null; opened = null; placing = null; selection = null
                    toast("Sauvegarde restaurée")
                }) { Text("Restaurer") }
            },
            dismissButton = { TextButton(onClick = { content.discard(); pendingRestore = null }) { Text("Annuler") } },
        )
    }

    if (showPdfSelection) {
        PdfSelectionDialog(
            caches = allCaches.filter { !it.imported },
            onConfirm = { selected, withPhotos ->
                showPdfSelection = false
                scope.launch {
                    val pdf = withContext(Dispatchers.IO) {
                        runCatching { buildCachesPdf(context, selected, fmt, photos, withPhotos) }
                    }
                    pdf.onSuccess { sharePdf(context, it, selected.size) }.onFailure { toast("Création du PDF impossible") }
                }
            },
            onDismiss = { showPdfSelection = false },
        )
    }

    if (showLegend) MapLegendDialog(onDismiss = { showLegend = false })

    // --- Entretien ---
    editingVisit?.let { (cacheId, visit) ->
        val c = repo.get(cacheId)
        if (c == null) editingVisit = null else VisitDialog(
            cacheName = c.name,
            initial = visit,
            photoStore = photos,
            onSave = { v ->
                val before = c.status
                val after = repo.saveVisit(cacheId, v)
                editingVisit = null
                if (after != null && after != before) toast("Statut : ${after.label}")
                val saved = repo.get(cacheId)
                if (saved != null && saved.lastVisit?.id == v.id && saved.needsNewLogbook()) suggestLogbookFor = cacheId
            },
            onDelete = visit?.let { v -> { repo.deleteVisit(cacheId, v.id); editingVisit = null } },
            onDismiss = { editingVisit = null },
        )
    }

    historyCacheId?.let { id ->
        val c = repo.get(id)
        if (c == null) historyCacheId = null else VisitHistoryDialog(
            cache = c, photoStore = photos,
            onEdit = { v -> historyCacheId = null; editingVisit = id to v },
            onAdd = { historyCacheId = null; editingVisit = id to null },
            onDismiss = { historyCacheId = null },
        )
    }

    if (showMaintenanceList) {
        MaintenanceListDialog(
            caches = maintainable,
            onPick = { c ->
                showMaintenanceList = false
                placing = null; selection = null
                opened = PointRef(c.id)
                centerRequest = CenterRequest(GeoPoint(c.lat, c.lon), zoom = 16.0)
            },
            onLogbooks = {
                showMaintenanceList = false
                logbookPreselect = logbookCandidates.filter { it.needsNewLogbook() }.map { it.id }.toSet()
            },
            onDismiss = { showMaintenanceList = false },
        )
    }

    suggestLogbookFor?.let { id ->
        AlertDialog(
            onDismissRequest = { suggestLogbookFor = null },
            title = { Text("Logbook à remplacer") },
            text = { Text("Le logbook de « ${repo.get(id)?.name.orEmpty()} » est à remplacer. Imprimer un nouveau logbook maintenant ?") },
            confirmButton = { TextButton(onClick = { suggestLogbookFor = null; logbookPreselect = setOf(id) }) { Text("Créer le logbook") } },
            dismissButton = { TextButton(onClick = { suggestLogbookFor = null }) { Text("Plus tard") } },
        )
    }

    logbookPreselect?.let { pre ->
        LogbookDialog(
            caches = logbookCandidates,
            preselected = pre,
            myName = settings.ownerId,
            ownerId = settings.ownerId,
            initialOptions = LogbookOptions.decode(settings.logbookOptions),
            onCreate = { chosen, opts ->
                logbookPreselect = null
                settings.logbookOptions = opts.encode()
                scope.launch {
                    val pdf = withContext(Dispatchers.IO) {
                        runCatching { buildLogbookPdf(context, chosen.map { it.logbookInfo(settings.ownerId) }, opts) }
                    }
                    pdf.onSuccess {
                        sharePdf(
                            context, it, chosen.size,
                            subject = "Logbooks (${chosen.size} cache(s))",
                            text = "Logbooks à imprimer à 100 % (taille réelle), générés par GeoPose.",
                        )
                    }.onFailure { toast("Création des logbooks impossible") }
                }
            },
            onDismiss = { logbookPreselect = null },
        )
    }

    if (showList) {
        CacheListDialog(
            caches = allCaches,
            coordFormat = fmt,
            ownerId = settings.ownerId,
            onPick = { c ->
                showList = false
                placing = null; selection = null
                opened = PointRef(c.id)
                centerRequest = CenterRequest(GeoPoint(c.lat, c.lon), zoom = 17.0)
            },
            onDismiss = { showList = false },
        )
    }
}

@Composable
private fun PlacementPanel(
    title: String,
    physical: Boolean,
    selection: Selection?,
    coordFormat: CoordFormat,
    tooClose: List<Pair<String, Double>>,
    nearest: Pair<String, Double>?,
    confirmLabel: String,
    onGps: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(6.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (selection == null) {
                Text("Touche la carte à l'emplacement voulu ou fais un relevé GPS sur place.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(formatCoords(selection.point.latitude, selection.point.longitude, coordFormat), style = MaterialTheme.typography.bodyLarge)
                selection.accuracy?.let { Text("Relevé moyenné ±${"%.1f".format(it)} m", style = MaterialTheme.typography.bodySmall) }
                when {
                    !physical -> Text(
                        "Point non physique : la règle des 161 m ne s'applique pas.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    tooClose.isNotEmpty() -> Text(
                        "⚠ Trop proche : " + tooClose.joinToString { "« ${it.first} » à ${formatDistance(it.second)}" } +
                                "\nIl faut au moins 161 m entre deux éléments physiques.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                    )
                    else -> Text(
                        "✓ Emplacement libre" + (nearest?.let { " — le plus proche : « ${it.first} » à ${formatDistance(it.second)}" } ?: ""),
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            OutlinedButton(onClick = onGps) { Text("📍 Relevé de coordonnées") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCancel) { Text("Annuler") }
                Button(
                    onClick = onConfirm,
                    enabled = selection != null,
                    colors = if (physical && tooClose.isNotEmpty()) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    else ButtonDefaults.buttonColors(),
                ) { Text(confirmLabel) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CachePanel(
    cache: Cache,
    owned: Boolean,
    focused: PointRef,
    coordFormat: CoordFormat,
    onFocus: (CachePoint) -> Unit,
    onEdit: () -> Unit,
    onMove: (CachePoint) -> Unit,
    onEditWaypoint: (CachePoint) -> Unit,
    onDeleteWaypoint: (CachePoint) -> Unit,
    onAddWaypoint: (WaypointKind) -> Unit,
    onCompass: (CachePoint) -> Unit,
    onVerify: () -> Unit,
    checkSummary: List<CheckItem>?,
    photoStore: PhotoStore,
    onTakePhoto: () -> Unit,
    onPickPhotos: () -> Unit,
    onOpenPhoto: (String) -> Unit,
    showMaintenance: Boolean,
    onAddVisit: () -> Unit,
    onVisitHistory: () -> Unit,
    onLogbook: () -> Unit,
    onShare: () -> Unit,
    onGeocaching: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val points = cache.points()
    val focusedPoint = points.firstOrNull { it.ref == focused } ?: points.first()
    // Les caches importées (geocaching.com, GPX) ne sont pas modifiables.
    val readOnly = cache.imported
    Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(6.dp)) {
        Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CacheTypeBadge(cache.type, 32.dp)
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(cache.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        cache.type.label + when {
                            owned -> " · " + (if (cache.status == CacheStatus.ARCHIVED) "archivée" else "publiée")
                            cache.imported -> " · importée" + if (cache.status == CacheStatus.ARCHIVED) " · archivée" else ""
                            else -> " · ${cache.status.label}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = onClose) { Text("✕") }
            }
            if (owned) {
                Text(
                    "★ Ma cache publiée sur geocaching.com",
                    color = Color(0xFFB07800), fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
            val facts = listOfNotNull(
                cache.size?.let { "Taille : ${it.label}" },
                cache.difficulty?.let { "D ${fmtNote(it)}" },
                cache.terrain?.let { "T ${fmtNote(it)}" },
            )
            if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (cache.imported) {
                val by = cache.placedBy.ifBlank { cache.owner }
                val df = java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG, java.util.Locale.FRANCE)
                val info = listOfNotNull(
                    by.takeIf { it.isNotBlank() }?.let { "Posée par $it" },
                    cache.owner.takeIf { it.isNotBlank() && it != by }?.let { "propriétaire $it" },
                    "le " + df.format(java.util.Date(cache.createdAt)),
                )
                Text(info.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (cache.attributes.isNotEmpty()) {
                Text(
                    "Caractéristiques", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cache.attributes.forEach { a -> AttributeChip(a) }
                }
            }
            if (cache.description.isNotBlank()) {
                var expanded by remember(cache.id) { mutableStateOf(false) }
                val long = cache.description.length > 220 || cache.description.count { it == '\n' } > 3
                Text(
                    cache.description, style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (long) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (expanded) "Réduire la description" else "Voir toute la description")
                }
            }
            if (cache.hint.isNotBlank()) {
                // Indice masqué par défaut pour les caches des autres (ne pas se spoiler).
                var showHint by remember(cache.id) { mutableStateOf(!cache.imported || owned) }
                Text(
                    if (showHint) "Indice : ${cache.hint}" else "Indice : touche pour l'afficher",
                    style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic,
                    modifier = Modifier.clickable { showHint = !showHint }.padding(vertical = 4.dp),
                )
            }
            checkSummary?.let { items ->
                val errors = items.count { it.level == CheckLevel.ERROR }
                val warnings = items.count { it.level == CheckLevel.WARNING }
                Text(
                    when {
                        errors > 0 -> "✗ $errors point(s) bloquant(s) pour la publication"
                        warnings > 0 -> "⚠ $warnings point(s) à améliorer"
                        else -> "✓ Prête pour la publication"
                    },
                    color = when {
                        errors > 0 -> MaterialTheme.colorScheme.error
                        warnings > 0 -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onVerify).padding(vertical = 4.dp),
                )
            }

            // Liste des points de la cache
            points.forEach { pt ->
                val isFocused = pt.ref == focusedPoint.ref
                Row(
                    Modifier.fillMaxWidth().clickable { onFocus(pt) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = pt.kind?.icon()
                    if (icon != null) Image(painterResource(icon), null, Modifier.size(22.dp))
                    else Box(
                        Modifier.size(22.dp), contentAlignment = Alignment.Center,
                    ) { Text("●", color = Color(MapColors.of(pt))) }
                    Spacer(Modifier.size(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (pt.kind == null) (if (cache.type == CacheType.MULTI) "Étape 1" else "Cache") else pt.label.substringAfter(" — "),
                            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(formatCoords(pt.lat, pt.lon, coordFormat), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!readOnly) TextButton(onClick = { onMove(pt) }) { Text("Déplacer") }
                    if (!readOnly && pt.kind != null) {
                        TextButton(onClick = { onEditWaypoint(pt) }) { Text("✎") }
                        TextButton(onClick = { onDeleteWaypoint(pt) }) { Text("✕", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                if (!readOnly) OutlinedButton(onClick = onEdit) { Text("Modifier") }
                OutlinedButton(onClick = { onCompass(focusedPoint) }) { Text("🧭 Boussole") }
                if (!readOnly) OutlinedButton(onClick = onVerify) { Text("Vérifier") }
                OutlinedButton(onClick = onShare) { Text("GPX") }
                OutlinedButton(onClick = onGeocaching) {
                    Text(if (isValidGcCode(cache.gcCode)) "🌐 ${cache.gcCode}" else "🌐 geocaching.com")
                }
            }
            if (readOnly) {
                Text(
                    "Cache importée : consultation uniquement." + if (owned) " Modifie-la sur geocaching.com." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (showMaintenance) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Maintenance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                MaintenanceSummary(cache, onAddVisit, onVisitHistory, onLogbook)
            }

            if (!cache.imported) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Photos de la cachette", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                PhotoStrip(photoStore, cache.photos, onTakePhoto, onPickPhotos, onOpenPhoto)
            }

            if (!readOnly) HorizontalDivider(Modifier.padding(vertical = 10.dp))
            if (!readOnly) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (cache.type == CacheType.MULTI) {
                    OutlinedButton(onClick = { onAddWaypoint(WaypointKind.STAGE) }) { Text("+ Étape") }
                    if (cache.waypoints.none { it.kind == WaypointKind.FINAL }) {
                        OutlinedButton(onClick = { onAddWaypoint(WaypointKind.FINAL) }) { Text("+ Final") }
                    }
                }
                listOf(WaypointKind.PARKING, WaypointKind.TRAILHEAD, WaypointKind.REFERENCE).forEach { k ->
                    AddWaypointCard(k) { onAddWaypoint(k) }
                }
            }
            TextButton(onClick = onDelete, modifier = Modifier.padding(top = 4.dp)) {
                Text(if (readOnly) "Retirer de la carte" else "Supprimer la cache", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Pastille d'attribut : verte si présent, rouge si « non ». */
@Composable
private fun AttributeChip(a: CacheAttribute) {
    val bg = if (a.yes) Color(0xFFE3F1DC) else Color(0xFFFBE3E1)
    val fg = if (a.yes) Color(0xFF1B5E20) else Color(0xFFB71C1C)
    Text(
        (if (a.yes) "✓ " else "✗ ") + a.label(),
        color = fg, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Icône « ma position » (cible) dessinée. */
@Composable
private fun MyLocationIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val c = center
        val r = size.minDimension / 2
        drawCircle(color, radius = r * 0.62f, center = c, style = Stroke(width = r * 0.16f))
        drawCircle(color, radius = r * 0.3f, center = c)
        val w = r * 0.16f
        drawLine(color, Offset(c.x, 0f), Offset(c.x, c.y - r * 0.62f), w)
        drawLine(color, Offset(c.x, c.y + r * 0.62f), Offset(c.x, size.height), w)
        drawLine(color, Offset(0f, c.y), Offset(c.x - r * 0.62f, c.y), w)
        drawLine(color, Offset(c.x + r * 0.62f, c.y), Offset(size.width, c.y), w)
    }
}

/** Bouton « + Ajouter un Parking » etc., avec l'icône du type de point. */
@Composable
private fun AddWaypointCard(kind: WaypointKind, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            kind.icon()?.let { Image(painterResource(it), null, Modifier.size(28.dp)) }
            Text("+ ${kind.label}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
