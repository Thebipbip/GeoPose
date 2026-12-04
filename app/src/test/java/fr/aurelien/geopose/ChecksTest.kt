package fr.aurelien.geopose

import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CacheStatus
import fr.aurelien.geopose.data.CacheType
import fr.aurelien.geopose.data.CheckLevel
import fr.aurelien.geopose.data.ContainerSize
import fr.aurelien.geopose.data.Waypoint
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.data.checkCache
import fr.aurelien.geopose.data.points
import fr.aurelien.geopose.util.rot13
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecksTest {
    // ~0,001° de latitude ≈ 111 m
    private fun complete(name: String, lat: Double, lon: Double = 2.0) = Cache(
        name = name, lat = lat, lon = lon, accuracy = 4f,
        size = ContainerSize.SMALL, difficulty = 1.5f, terrain = 2f,
        description = "Une belle cache", hint = "Sous la pierre", photos = listOf("a.jpg"),
    )

    private fun errors(c: Cache, others: List<Cache>) =
        checkCache(c, (others + c).flatMap { it.points() }).filter { it.level == CheckLevel.ERROR }

    @Test fun cacheCompleteEtIsoleeEstPrete() {
        val c = complete("Le vieux chêne", 48.0)
        val items = checkCache(c, c.points())
        assertTrue(items.all { it.level == CheckLevel.OK })
    }

    @Test fun troppProcheDUneAutreCache() {
        val a = complete("A", 48.0)
        val b = complete("B", 48.001) // ~111 m
        assertTrue(errors(a, listOf(b)).any { it.text.contains("161 m") })
    }

    @Test fun cacheArchiveeLibereLaZone() {
        val a = complete("A", 48.0)
        val b = complete("B", 48.001).copy(status = CacheStatus.ARCHIVED)
        assertTrue(errors(a, listOf(b)).none { it.text.contains("161 m") })
    }

    @Test fun parkingNonSoumisAux161m() {
        val a = complete("A", 48.0)
        val b = complete("B", 48.01).copy(
            waypoints = listOf(Waypoint(kind = WaypointKind.PARKING, name = "Parking", lat = 48.0005, lon = 2.0)),
        )
        assertTrue(errors(a, listOf(b)).isEmpty())
    }

    @Test fun etapeDeMultiSoumiseAux161m() {
        val a = complete("A", 48.0)
        val b = complete("B", 48.01).copy(
            type = CacheType.MULTI,
            waypoints = listOf(Waypoint(kind = WaypointKind.FINAL, name = "Final", lat = 48.0005, lon = 2.0)),
        )
        assertTrue(errors(a, listOf(b)).any { it.text.contains("161 m") })
    }

    @Test fun multiSansFinal() {
        val c = complete("M", 48.0).copy(type = CacheType.MULTI)
        assertTrue(errors(c, emptyList()).any { it.text.contains("final") })
    }

    @Test fun champsManquants() {
        val c = Cache(name = "Cache 3", lat = 48.0, lon = 2.0)
        val texts = errors(c, emptyList()).map { it.text }
        assertTrue(texts.any { it.contains("Taille") })
        assertTrue(texts.any { it.contains("Difficulté") })
        assertTrue(texts.any { it.contains("Description") })
    }

    @Test fun indiceRot13() {
        assertEquals("Fbhf yn cvreer", rot13("Sous la pierre"))
        assertEquals("Sous la pierre", rot13(rot13("Sous la pierre")))
    }
}
