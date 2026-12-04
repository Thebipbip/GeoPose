package fr.aurelien.geopose

import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.ContainerSize
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.data.geocachingUrl
import fr.aurelien.geopose.data.points
import fr.aurelien.geopose.util.GpxPoint
import fr.aurelien.geopose.util.buildCaches
import fr.aurelien.geopose.util.cacheTypeFromGpx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxImportTest {
    private val trad = GpxPoint(
        lat = 49.4, lon = 2.8, name = "GC1A2B3", urlName = "Le vieux chêne", type = "Geocache|Traditional Cache",
        hasCacheExtension = true, gsName = "Le vieux chêne", gsType = "Traditional Cache",
        gsContainer = "Small", gsDifficulty = "1.5", gsTerrain = "2", gsHint = "Sous la souche",
    )
    private val parking = GpxPoint(lat = 49.401, lon = 2.8, name = "PK1A2B3", desc = "Parking", type = "Waypoint|Parking Area")

    @Test fun cacheEtWaypointRattache() {
        val caches = buildCaches(listOf(trad, parking))
        assertEquals(1, caches.size)
        val c = caches.first()
        assertEquals("GC1A2B3", c.gcCode)
        assertEquals(CacheType.TRADITIONAL, c.type)
        assertEquals(ContainerSize.SMALL, c.size)
        assertEquals(1.5f, c.difficulty)
        assertEquals("Sous la souche", c.hint)
        assertEquals(CacheStatus.PUBLISHED, c.status)
        assertTrue(c.imported)
        assertEquals(WaypointKind.PARKING, c.waypoints.single().kind)
        assertEquals("https://coord.info/GC1A2B3", c.geocachingUrl())
    }

    @Test fun parentGsak() {
        val wp = GpxPoint(lat = 49.4, lon = 2.8, name = "XY", type = "Waypoint|Final Location", parent = "GC1A2B3")
        assertEquals(WaypointKind.FINAL, buildCaches(listOf(trad, wp)).single().waypoints.single().kind)
    }

    @Test fun cacheArchivee() {
        assertEquals(CacheStatus.ARCHIVED, buildCaches(listOf(trad.copy(gsArchived = true))).single().status)
    }

    @Test fun typesGeocaching() {
        assertEquals(CacheType.MULTI, cacheTypeFromGpx("Multi-cache"))
        assertEquals(CacheType.MYSTERY, cacheTypeFromGpx("Unknown Cache"))
        assertEquals(CacheType.EARTH, cacheTypeFromGpx("Earthcache"))
        assertEquals(CacheType.EVENT, cacheTypeFromGpx("Mega-Event Cache"))
        assertEquals(CacheType.LETTERBOX, cacheTypeFromGpx("Letterbox Hybrid"))
    }

    @Test fun mystereNonPhysique() {
        // Les coordonnées publiées d'une mystère sont fictives : pas de règle des 161 m dessus.
        val m = buildCaches(listOf(trad.copy(gsType = "Unknown Cache"))).single()
        assertFalse(m.points().first().physical)
    }

    @Test fun waypointOrphelinIgnore() {
        val orphan = parking.copy(name = "PKZZZZZ")
        assertTrue(buildCaches(listOf(trad, orphan)).single().waypoints.isEmpty())
    }
}
