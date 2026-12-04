package fr.aurelien.geopose

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.aurelien.geopose.util.LogbookFormat
import fr.aurelien.geopose.util.LogbookInfo
import fr.aurelien.geopose.util.LogbookOptions
import fr.aurelien.geopose.util.buildLogbookPdf
import fr.aurelien.geopose.util.logbookPages
import fr.aurelien.geopose.util.renderLogbookPreview
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Génère les trois formats de logbook (PDF + aperçus PNG) pour contrôle visuel. */
@RunWith(AndroidJUnit4::class)
class LogbookRenderTest {
    private val infos = listOf(
        LogbookInfo("Le trésor du moulin", "GC0A1B2", "Aurélien", "04/12/2026", "N 50° 28.123 E 001° 46.456"),
        LogbookInfo("La cabane du garde-forestier", "GC9XYZ", "Aurélien", "01/06/2025", "N 50° 29.001 E 001° 47.320"),
    )

    @Test
    fun renderAllFormats() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val out = File(ctx.filesDir, "logbook-test").apply { deleteRecursively(); mkdirs() }
        listOf(
            "strip" to LogbookOptions(format = LogbookFormat.STRIP, quantity = 6),
            "strip-nano" to LogbookOptions(format = LogbookFormat.STRIP, stripWidth = 12f, stripLines = 15, stripPitch = 5f, quantity = 6),
            "booklet" to LogbookOptions(format = LogbookFormat.BOOKLET, quantity = 1, message = "Merci de bien refermer la boîte."),
            "sheet" to LogbookOptions(format = LogbookFormat.SHEET, quantity = 2, message = "Merci de bien refermer la boîte."),
        ).forEach { (name, o) ->
            val pages = logbookPages(infos, o)
            assertTrue(pages.isNotEmpty())
            pages.take(2).forEachIndexed { i, p ->
                File(out, "$name-$i.png").outputStream().use { renderLogbookPreview(p, 4f).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            buildLogbookPdf(ctx, infos, o).copyTo(File(out, "$name.pdf"), overwrite = true)
        }
    }
}
