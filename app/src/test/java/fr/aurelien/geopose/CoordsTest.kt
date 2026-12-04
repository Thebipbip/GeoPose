package fr.aurelien.geopose

import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.util.formatCoords
import org.junit.Assert.assertEquals
import org.junit.Test

class CoordsTest {
    @Test fun ddm() = assertEquals("N 48° 51.396'  E 002° 21.132'", formatCoords(48.8566, 2.3522, CoordFormat.DMM))

    @Test fun dms() = assertEquals(
        "S 40° 01' 50.00\"  W 145° 01' 10.00\"",
        formatCoords(-(40 + 1 / 60.0 + 50 / 3600.0), -(145 + 1 / 60.0 + 10 / 3600.0), CoordFormat.DMS),
    )

    @Test fun hdd() = assertEquals("S 45.789000°  E 003.876500°", formatCoords(-45.789, 3.8765, CoordFormat.HDD))

    @Test fun dd() = assertEquals("40.054321, -145.234567", formatCoords(40.054321, -145.234567, CoordFormat.DD))

    /** Arrondi : 59.9999' doit passer au degré suivant, pas afficher 60.000'. */
    @Test fun arrondiMinutes() = assertEquals("N 49° 00.000'  E 002° 00.000'", formatCoords(48.9999999, 2.0, CoordFormat.DMM))
}