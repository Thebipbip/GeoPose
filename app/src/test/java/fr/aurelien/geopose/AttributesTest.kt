package fr.aurelien.geopose

import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CacheAttribute
import fr.aurelien.geopose.data.htmlToText
import fr.aurelien.geopose.data.isOwnedBy
import fr.aurelien.geopose.data.isPlausible
import fr.aurelien.geopose.data.Waypoint
import fr.aurelien.geopose.data.WaypointKind
import fr.aurelien.geopose.data.points
import fr.aurelien.geopose.data.label
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttributesTest {
    @Test
    fun attributeLabels() {
        assertEquals("Chiens admis", CacheAttribute(1, true).label())
        assertEquals("Chiens interdits", CacheAttribute(1, false).label())
        assertEquals("Non : lampe torche requise", CacheAttribute(44, false).label())
        assertEquals("Mystery attr", CacheAttribute(999, true, "Mystery attr").label())
    }

    @Test
    fun htmlIsConverted() {
        val txt = htmlToText("<p>Bonjour&nbsp;&amp; bienvenue</p><ul><li>Un</li><li>Deux</li></ul>Fin&#233;<br/>ligne")
        assertEquals("Bonjour & bienvenue\n• Un\n• Deux\nFiné\nligne", txt)
    }

    @Test
    fun ownership() {
        val c = Cache(name = "x", lat = 0.0, lon = 0.0, imported = true, owner = "Aurel", ownerId = "12345", placedBy = "Aurel & co")
        assertTrue(c.isOwnedBy("aurel"))
        assertTrue(c.isOwnedBy(" 12345 "))
        assertTrue(c.isOwnedBy("Aurel & co"))
        assertFalse(c.isOwnedBy(""))
        assertFalse(c.isOwnedBy("autre"))
        assertFalse(c.copy(imported = false).isOwnedBy("Aurel"))
    }

    @Test
    fun implausibleWaypointsAreHidden() {
        val c = Cache(name = "m", lat = 50.5, lon = 1.6, imported = true)
        val ok = Waypoint(kind = WaypointKind.STAGE, name = "ok", lat = 50.51, lon = 1.61)
        val zero = Waypoint(kind = WaypointKind.FINAL, name = "zero", lat = 0.0, lon = 0.0)
        val far = Waypoint(kind = WaypointKind.FINAL, name = "loin", lat = 45.0, lon = 1.6)
        assertTrue(c.isPlausible(ok))
        assertFalse(c.isPlausible(zero))
        assertFalse(c.isPlausible(far))
        assertEquals(2, c.copy(waypoints = listOf(ok, zero, far)).points().size)
    }
}