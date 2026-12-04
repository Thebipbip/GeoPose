package fr.aurelien.geopose.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import fr.aurelien.geopose.R
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.data.PhotoStore
import fr.aurelien.geopose.data.fmtNote
import fr.aurelien.geopose.data.isValidGcCode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val GREEN_DARK = 0xFF1B5E20.toInt()
private const val GREEN = 0xFF2E7D32.toInt()
private const val GREEN_LIGHT = 0xFFE8F5E9.toInt()
private const val GREEN_RULE = 0xFFB7E4B0.toInt()

/** Logo de l'appli (icône adaptative fond + premier plan), rendu dans un bitmap carré arrondi. */
private fun appLogo(context: Context, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val clip = Path().apply { addRoundRect(RectF(0f, 0f, px.toFloat(), px.toFloat()), px * 0.22f, px * 0.22f, Path.Direction.CW) }
    c.clipPath(clip)
    listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach { id ->
        ContextCompat.getDrawable(context, id)?.apply { setBounds(0, 0, px, px); draw(c) }
    }
    return bmp
}

/**
 * Génère le PDF (A4) des caches choisies : en-tête avec logo et date, fiche de chaque cache,
 * et si [withPhotos] toutes ses photos. Renvoie le fichier.
 */
fun buildCachesPdf(
    context: Context,
    caches: List<Cache>,
    coordFormat: CoordFormat,
    photos: PhotoStore,
    withPhotos: Boolean = true,
): File {
    val pageW = 595 // A4 en points (1/72 pouce)
    val pageH = 842
    val margin = 42f
    val contentW = pageW - 2 * margin
    val doc = PdfDocument()
    val now = Date()
    val longDate = SimpleDateFormat("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRANCE).format(now)
        .replaceFirstChar { it.uppercase() }
    val shortDate = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)

    fun paint(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false) = Paint().apply {
        textSize = size
        this.color = color
        isAntiAlias = true
        typeface = when {
            mono -> Typeface.MONOSPACE
            bold -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            else -> Typeface.DEFAULT
        }
    }
    val white = paint(11f, 0xFFFFFFFF.toInt())
    val whiteTitle = paint(22f, 0xFFFFFFFF.toInt(), bold = true)
    val h2 = paint(14f, GREEN_DARK, bold = true)
    val body = paint(10.5f, 0xFF222222.toInt())
    val mono = paint(10.5f, 0xFF222222.toInt(), mono = true)
    val small = paint(9f, 0xFF666666.toInt())
    val fill = Paint().apply { isAntiAlias = true }
    val rule = Paint().apply { color = GREEN_RULE; strokeWidth = 1f }
    val logo = appLogo(context, 160)

    var pageNo = 0
    lateinit var page: PdfDocument.Page
    lateinit var canvas: Canvas
    var y = 0f

    fun footer() {
        canvas.drawLine(margin, pageH - 34f, pageW - margin, pageH - 34f, rule)
        canvas.drawText("GeoPose · ${shortDate.format(now)}", margin, pageH - 20f, small)
        val label = "Page $pageNo"
        canvas.drawText(label, pageW - margin - small.measureText(label), pageH - 20f, small)
    }

    fun newPage() {
        if (pageNo > 0) doc.finishPage(page)
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        canvas = page.canvas
        if (pageNo == 1) {
            // Grand en-tête : bandeau vert, logo, titre, date
            val bandH = 96f
            fill.color = GREEN
            canvas.drawRect(0f, 0f, pageW.toFloat(), bandH, fill)
            fill.color = GREEN_DARK
            canvas.drawRect(0f, bandH - 6f, pageW.toFloat(), bandH, fill)
            canvas.drawBitmap(logo, null, RectF(margin, 18f, margin + 60f, 78f), null)
            canvas.drawText("Mes caches posées", margin + 76f, 44f, whiteTitle)
            canvas.drawText(longDate, margin + 76f, 64f, white)
            val count = "${caches.size} cache(s)"
            canvas.drawText(count, pageW - margin - white.measureText(count), 44f, white)
            y = bandH + 18f
        } else {
            // Rappel discret sur les pages suivantes
            fill.color = GREEN
            canvas.drawRect(0f, 0f, pageW.toFloat(), 26f, fill)
            canvas.drawBitmap(logo, null, RectF(margin, 4f, margin + 18f, 22f), null)
            canvas.drawText("Mes caches posées · ${shortDate.format(now)}", margin + 26f, 17f, white)
            y = 44f
        }
        footer()
    }

    fun ensure(space: Float) { if (y + space > pageH - 46f) newPage() }

    /** Texte avec retour à la ligne automatique. */
    fun para(text: String, p: Paint, indent: Float = 0f) {
        val maxW = contentW - indent
        text.split('\n').forEach { line ->
            var rest = line
            if (rest.isEmpty()) { y += p.textSize * 0.6f; return@forEach }
            while (rest.isNotEmpty()) {
                val n = p.breakText(rest, true, maxW, null).coerceAtLeast(1)
                var cut = n
                if (n < rest.length) {
                    val space = rest.lastIndexOf(' ', n)
                    if (space > 0) cut = space
                }
                ensure(p.textSize + 4)
                y += p.textSize + 3
                canvas.drawText(rest.substring(0, cut).trimEnd(), margin + indent, y, p)
                rest = rest.substring(cut).trimStart()
            }
        }
    }

    newPage()

    caches.sortedBy { it.createdAt }.forEachIndexed { index, c ->
        ensure(110f)
        if (index > 0) { y += 6; canvas.drawLine(margin, y, pageW - margin, y, rule); y += 10 }

        // Titre de la cache avec pastille de la couleur du type
        fill.color = c.type.color
        canvas.drawRoundRect(RectF(margin, y + 2, margin + 5, y + 20), 2f, 2f, fill)
        canvas.drawText(c.name, margin + 12, y + 16, h2)
        y += 22
        para(
            listOfNotNull(
                c.type.label,
                c.status.label,
                c.gcCode.takeIf { isValidGcCode(it) },
                "créée le ${shortDate.format(Date(c.createdAt))}",
            ).joinToString("  ·  "),
            small,
        )

        val facts = listOfNotNull(
            c.size?.let { "Taille : ${it.label}" },
            c.difficulty?.let { "Difficulté : ${fmtNote(it)}" },
            c.terrain?.let { "Terrain : ${fmtNote(it)}" },
        )
        if (facts.isNotEmpty()) para(facts.joinToString("   ·   "), body)

        // Encadré des coordonnées
        y += 4
        val coordLines = buildList {
            val principal = if (c.waypoints.isEmpty()) "Coordonnées" else "Étape 1"
            add("$principal : ${formatCoords(c.lat, c.lon, coordFormat)}")
            if (coordFormat != CoordFormat.DD) add("               ${formatCoords(c.lat, c.lon, CoordFormat.DD)}")
            c.waypoints.forEach { w -> add("${w.name} (${w.kind.label}) : ${formatCoords(w.lat, w.lon, coordFormat)}") }
        }
        val boxH = coordLines.size * (mono.textSize + 3) + 10
        ensure(boxH + 4)
        fill.color = GREEN_LIGHT
        canvas.drawRoundRect(RectF(margin, y, pageW - margin, y + boxH), 4f, 4f, fill)
        y += 3
        coordLines.forEach { para(it, mono, indent = 8f) }
        y += 7
        c.accuracy?.let { para("Relevé GPS moyenné ±${"%.1f".format(it)} m", small) }

        if (c.description.isNotBlank()) { y += 4; para(c.description, body) }
        if (c.hint.isNotBlank()) {
            y += 4
            para("Indice : ${c.hint}", body)
            para("Indice (ROT13) : ${rot13(c.hint)}", small)
        }

        // Photos : 2 par ligne, toutes les photos de la cache
        if (withPhotos && c.photos.isNotEmpty()) {
            y += 8
            val gap = 10f
            val cellW = (contentW - gap) / 2
            val maxH = 210f
            c.photos.chunked(2).forEach { row ->
                val bitmaps = row.mapNotNull { photos.loadThumbnail(it, 900) }
                if (bitmaps.isEmpty()) return@forEach
                val rowH = bitmaps.maxOf { (cellW * it.height / it.width).coerceAtMost(maxH) }
                ensure(rowH + gap)
                bitmaps.forEachIndexed { i, bmp ->
                    val h = (cellW * bmp.height / bmp.width).coerceAtMost(maxH)
                    val w = h * bmp.width / bmp.height
                    val left = margin + i * (cellW + gap) + (cellW - w) / 2
                    canvas.drawBitmap(bmp, null, RectF(left, y, left + w, y + h), null)
                    bmp.recycle()
                }
                y += rowH + gap
            }
        }
        y += 6
    }
    doc.finishPage(page)
    logo.recycle()

    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "mes_caches_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(now)}.pdf")
    file.outputStream().use { doc.writeTo(it) }
    doc.close()
    return file
}

/** Chiffrement ROT13, utilisé par geocaching.com pour masquer les indices. */
fun rot13(s: String): String = s.map { ch ->
    when (ch) {
        in 'a'..'z' -> 'a' + (ch - 'a' + 13) % 26
        in 'A'..'Z' -> 'A' + (ch - 'A' + 13) % 26
        else -> ch
    }
}.joinToString("")

/**
 * Partage le PDF via la fenêtre de partage Android : mail (Gmail, Outlook…), WhatsApp,
 * Messenger, Drive… selon les applis installées.
 */
fun sharePdf(
    context: Context,
    file: File,
    count: Int,
    subject: String = "Mes caches posées ($count)",
    text: String = "Ci-joint la liste de mes caches posées, générée par GeoPose.",
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_STREAM, uri)
        // ClipData : nécessaire pour que l'autorisation de lecture passe à travers le sélecteur.
        clipData = ClipData.newRawUri("PDF", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(send, "Envoyer le PDF (mail, WhatsApp, Messenger…)"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Aucune appli ne peut envoyer ce PDF", Toast.LENGTH_LONG).show()
    }
}
