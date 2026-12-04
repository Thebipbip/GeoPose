package fr.aurelien.geopose.ui

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.aurelien.geopose.R
import fr.aurelien.geopose.data.CachePoint
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.MIN_DISTANCE_M
import fr.aurelien.geopose.data.MapStyle
import fr.aurelien.geopose.data.PointRef
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.data.isOwnedBy
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.mapsforge.MapsForgeTileProvider
import org.osmdroid.mapsforge.MapsForgeTileSource
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File

/** Demande de recentrage ; [token] permet de recentrer plusieurs fois sur le même point. */
data class CenterRequest(val point: GeoPoint, val zoom: Double? = null, val token: Long = System.nanoTime())

/**
 * Couleurs par type de cache (vert traditionnelle, orange multi, bleu mystère…),
 * rouge foncé pour le final de mes multis, gris clair pour les waypoints des caches importées,
 * gris pour les caches archivées.
 */
object MapColors {
    const val FINAL = 0xFFB71C1C.toInt()
    const val SELECTED = 0xFF1976D2.toInt()
    const val CONFLICT = 0xFFD32F2F.toInt()
    const val ARCHIVED = 0xFF8D8D8D.toInt()
    const val IMPORTED_WAYPOINT = 0xFFBDBDBD.toInt()
    /** Mes caches publiées retrouvées dans un GPX (ID propriétaire). */
    const val OWNED = 0xFFFFB300.toInt()

    fun of(p: CachePoint): Int = when {
        p.cache.status == CacheStatus.ARCHIVED -> ARCHIVED
        p.cache.imported && p.kind != null -> IMPORTED_WAYPOINT
        p.kind == WaypointKind.FINAL -> FINAL
        else -> p.cache.type.color
    }
}

@Composable
fun OsmMap(
    points: List<CachePoint>,
    mapStyle: MapStyle,
    offlineMaps: List<File>,
    showCircles: Boolean,
    selected: GeoPoint?,
    selectedConflict: Boolean,
    highlightedCacheId: String?,
    showMyLocation: Boolean,
    centerRequest: CenterRequest?,
    /** Mon ID geocaching.com : mes caches importées sont distinguées (étoile dorée). */
    ownerId: String,
    /** Incrémenté à chaque appui sur le bouton « recentrer sur ma position ». */
    recenterRequest: Int,
    /** Mode Maintenance : couleur imposée par cache (urgence), à la place de la couleur du type. */
    colorOverride: Map<String, Int> = emptyMap(),
    onMapTap: (GeoPoint) -> Unit,
    onPointTap: (CachePoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnMapTap by rememberUpdatedState(onMapTap)
    val currentOnPointTap by rememberUpdatedState(onPointTap)
    val providerKey = remember { arrayOf("") }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(6.0)
            controller.setCenter(GeoPoint(46.6, 2.4)) // France
            // Couche d'événements en bas de pile : les marqueurs reçoivent le tap en premier.
            overlays.add(0, MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    currentOnMapTap(p); return true
                }
                override fun longPressHelper(p: GeoPoint): Boolean {
                    currentOnMapTap(p); return true
                }
            }))
            overlays.add(ScaleBarOverlay(this).apply {
                setAlignBottom(true)
                setScaleBarOffset(40, 220)
            })
            // Mention « © OpenStreetMap contributors » obligatoire.
            overlays.add(CopyrightOverlay(context).apply { setAlignBottom(true); setAlignRight(false) })
        }
    }

    val myLocation = remember { MyLocationNewOverlay(GpsMyLocationProvider(context), mapView) }

    // Cycle de vie de la carte.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        // Si l'écran est déjà actif, l'événement ON_RESUME est passé : on relance la carte.
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            myLocation.disableMyLocation()
            mapView.onDetach()
        }
    }

    // Position de l'utilisateur (si permission accordée).
    LaunchedEffect(showMyLocation) {
        if (showMyLocation) {
            if (!mapView.overlays.contains(myLocation)) mapView.overlays.add(1, myLocation)
            myLocation.enableMyLocation()
            myLocation.runOnFirstFix {
                val fix = myLocation.myLocation ?: return@runOnFirstFix
                mapView.post {
                    if (mapView.zoomLevelDouble < 10) {
                        mapView.controller.setZoom(17.0)
                        mapView.controller.animateTo(fix)
                    }
                }
            }
        } else {
            myLocation.disableMyLocation()
            mapView.overlays.remove(myLocation)
        }
    }

    LaunchedEffect(centerRequest) {
        centerRequest?.let { req ->
            req.zoom?.let { mapView.controller.setZoom(it) }
            mapView.controller.animateTo(req.point)
        }
    }

    // Recentrer sur ma position.
    LaunchedEffect(recenterRequest) {
        if (recenterRequest == 0) return@LaunchedEffect
        val fix = myLocation.myLocation ?: lastKnownLocation(context)
        if (fix == null) {
            android.widget.Toast.makeText(context, "Position pas encore connue… attends le signal GPS", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            if (mapView.zoomLevelDouble < 16) mapView.controller.setZoom(17.0)
            mapView.controller.animateTo(fix)
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { map ->
            applyMapSource(context, map, mapStyle, offlineMaps, providerKey)

            map.overlays.removeAll { it is Marker || it is Polygon || it is Polyline }

            // Tracé reliant les points des multi-caches.
            points.filter { it.cache.type == CacheType.MULTI && it.physical }
                .groupBy { it.cache.id }
                .filterValues { it.size > 1 }
                .forEach { (_, pts) ->
                    map.overlays.add(Polyline(map).apply {
                        setPoints(pts.map { GeoPoint(it.lat, it.lon) })
                        outlinePaint.color = MapColors.of(pts.first()) and 0x00FFFFFF or (0xAA shl 24)
                        outlinePaint.strokeWidth = 5f
                        outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(18f, 12f), 0f)
                        infoWindow = null
                        setOnClickListener { _, _, _ -> false }
                    })
                }

            // Cercles de 161 m autour des éléments physiques.
            points.forEach { p ->
                val highlighted = p.cache.id == highlightedCacheId
                if (p.physical && (showCircles || highlighted)) {
                    val owned = p.cache.isOwnedBy(ownerId)
                    val override = colorOverride[p.cache.id]
                    val color = override ?: MapColors.of(p)
                    val stroke = if (owned && override == null) MapColors.OWNED else color
                    // Caches importées : contour en pointillés ; les miennes (ID propriétaire) : contour doré plein.
                    map.overlays.add(
                        circle(
                            map, GeoPoint(p.lat, p.lon), fill = color and 0x00FFFFFF or (0x26 shl 24), stroke = stroke,
                            width = if (highlighted || owned) 6f else 3f, dashed = p.cache.imported && !owned,
                        )
                    )
                }
            }

            points.forEach { p ->
                map.overlays.add(Marker(map).apply {
                    position = GeoPoint(p.lat, p.lon)
                    title = p.label
                    // Mes caches (posées dans l'appli, ou importées à mon ID propriétaire) :
                    // même épingle que les autres, mais en pointillés, couleur du type (vert tradi, orange multi).
                    val mine = p.kind == null && (!p.cache.imported || p.cache.isOwnedBy(ownerId))
                    // Parking, début de sentier, point de référence : même icône, cache importée ou non.
                    val special = p.kind?.let { waypointIcon(context, it) }
                    if (mine) {
                        icon = pinIcon(context, colorOverride[p.cache.id] ?: p.cache.type.color, dashed = true, archived = p.cache.status == CacheStatus.ARCHIVED)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    } else if (special != null) {
                        icon = special
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    } else {
                        icon = pinIcon(context, MapColors.of(p), small = p.kind != null)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    setOnMarkerClickListener { _, _ -> currentOnPointTap(p); true }
                })
            }

            selected?.let { p ->
                val color = if (selectedConflict) MapColors.CONFLICT else MapColors.SELECTED
                map.overlays.add(circle(map, p, fill = color and 0x00FFFFFF or (0x33 shl 24), stroke = color, width = 4f))
                map.overlays.add(Marker(map).apply {
                    position = p
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = pinIcon(context, color)
                    setOnMarkerClickListener { _, _ -> true }
                })
            }
            map.invalidate()
        },
    )
}

/**
 * Épingles dessinées par l'appli, taille fixe en dp, une image par couleur.
 * (L'icône par défaut d'osmdroid est une image unique partagée : la teinter colorait toutes les épingles pareil.)
 */
private val pinCache = HashMap<String, Drawable>()

internal fun pinIcon(context: Context, color: Int, dashed: Boolean = false, archived: Boolean = false, small: Boolean = false): Drawable =
    pinCache.getOrPut("$color-$dashed-$archived-$small") {
        val d = context.resources.displayMetrics.density
        val scale = if (small) 0.7f else 1f
        val w = (22 * d * scale).toInt()
        val h = (32 * d * scale).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val stroke = 2.5f * d
        val r = w / 2f - stroke
        val cx = w / 2f
        val cy = r + stroke
        // Goutte : cercle en haut, pointe en bas.
        val path = android.graphics.Path().apply {
            val tip = h - stroke
            val a = Math.toDegrees(Math.acos((r / (tip - cy)).toDouble())).toFloat()
            moveTo(cx, tip)
            arcTo(android.graphics.RectF(cx - r, cy - r, cx + r, cy + r), 90f + a, 360f - 2 * a)
            close()
        }
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.strokeJoin = android.graphics.Paint.Join.ROUND
        if (dashed) {
            // Mes caches : contour en pointillés, intérieur clair teinté.
            paint.color = 0xFFFFFFFF.toInt()
            c.drawPath(path, paint)
            paint.color = color and 0x00FFFFFF or (0x55 shl 24)
            c.drawPath(path, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = stroke
            paint.color = color
            paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(4.5f * d, 3f * d), 0f)
            c.drawPath(path, paint)
            paint.pathEffect = null
        } else {
            // Caches des autres : épingle allégée — fond blanc voilé, hachures fines, contour net.
            paint.color = 0xB3FFFFFF.toInt()
            c.drawPath(path, paint)
            paint.color = color and 0x00FFFFFF or (0x40 shl 24)
            c.drawPath(path, paint)
            c.save()
            c.clipPath(path)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 1.2f * d
            paint.color = color and 0x00FFFFFF or (0x99 shl 24)
            val step = 4f * d
            var x = -h.toFloat()
            while (x < w + h) { c.drawLine(x, h.toFloat(), x + h, 0f, paint); x += step }
            c.restore()
            paint.strokeWidth = stroke * 0.8f
            paint.color = color
            c.drawPath(path, paint)
        }
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = color
        c.drawCircle(cx, cy, r * 0.36f, paint)
        android.graphics.drawable.BitmapDrawable(context.resources, bmp).apply { if (archived) alpha = 110 }
    }
/** Dernière position connue (GPS ou réseau), si la permission est accordée. */
@android.annotation.SuppressLint("MissingPermission")
private fun lastKnownLocation(context: Context): GeoPoint? = try {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        ?.let { GeoPoint(it.latitude, it.longitude) }
} catch (_: SecurityException) {
    null
}

private fun waypointIcon(context: Context, kind: WaypointKind?): Drawable? = when (kind) {
    WaypointKind.PARKING -> ContextCompat.getDrawable(context, R.drawable.ic_wp_parking)
    WaypointKind.TRAILHEAD -> ContextCompat.getDrawable(context, R.drawable.ic_wp_trailhead)
    WaypointKind.REFERENCE -> ContextCompat.getDrawable(context, R.drawable.ic_wp_reference)
    else -> null
}

/** Bascule entre tuiles en ligne (OSM / OpenTopoMap) et cartes Mapsforge hors ligne. */
private fun applyMapSource(context: Context, map: MapView, style: MapStyle, offlineMaps: List<File>, current: Array<String>) {
    val offline = style == MapStyle.OFFLINE && offlineMaps.isNotEmpty()
    val key = if (offline) "offline:" + offlineMaps.joinToString { it.path + it.length() } else style.name
    if (key == current[0]) return
    if (offline) {
        val source = MapsForgeTileSource.createFromFiles(offlineMaps.toTypedArray())
        map.setTileProvider(MapsForgeTileProvider(SimpleRegisterReceiver(context), source, null))
    } else {
        val source = if (style == MapStyle.TOPO) TileSourceFactory.OpenTopo else TileSourceFactory.MAPNIK
        if (current[0].startsWith("offline")) map.setTileProvider(MapTileProviderBasic(context, source))
        else map.setTileSource(source)
    }
    current[0] = key
}

private fun circle(map: MapView, center: GeoPoint, fill: Int, stroke: Int, width: Float, dashed: Boolean = false) =
    Polygon(map).apply {
        points = Polygon.pointsAsCircle(center, MIN_DISTANCE_M)
        fillPaint.color = fill
        outlinePaint.color = stroke
        outlinePaint.strokeWidth = width
        outlinePaint.isAntiAlias = true
        if (dashed) outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f)
        infoWindow = null
        // Ne pas consommer le tap : on doit pouvoir sélectionner un point dans un cercle.
        setOnClickListener { _, _, _ -> false }
    }
