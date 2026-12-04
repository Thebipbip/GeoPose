package fr.aurelien.geopose.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import fr.aurelien.geopose.data.Cache
import fr.aurelien.geopose.data.CoordFormat
import fr.aurelien.geopose.data.isValidGcCode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Logbooks papier à glisser dans les caches : bande à rouler, livret 8 pages (1 feuille A4 pliée)
 * ou tableau A4. Tout est dessiné en millimètres sur une page A4 (210 × 297 mm).
 */

private const val MM = 72f / 25.4f // points PDF par mm
private const val PT = 25.4f / 72f // mm par point typographique
private const val PAGE_W = 210f
private const val PAGE_H = 297f
private const val MARGIN = 8f
private const val GAP = 3f
private const val AVAIL_W = PAGE_W - 2 * MARGIN
private const val AVAIL_H = PAGE_H - 2 * MARGIN

private const val INK = 0xFF111111.toInt()
private const val GREY = 0xFF444444.toInt()
private const val LIGHT = 0xFF888888.toInt()
private const val RULE = 0xFFBBBBBB.toInt()
private const val GREEN = 0xFF2F5D34.toInt()
private const val ORANGE = 0xFFC8742A.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

enum class LogbookFormat(val label: String, val quantityLabel: String, val defaultQuantity: Int) {
    STRIP("Bande", "Nombre de bandes", 12),
    BOOKLET("Livret", "Nombre de livrets", 1),
    SHEET("Tableau A4", "Nombre de pages", 1),
}

/** Préréglages des bandes : largeur (mm), lignes, interligne (mm). */
enum class StripPreset(val label: String, val width: Float, val lines: Int, val pitch: Float) {
    NANO("Nano", 12f, 15, 5f),
    MICRO("Micro / PETling", 22f, 16, 6f),
    FILM("Film", 30f, 13, 10f),
}

data class LogbookOptions(
    val format: LogbookFormat = LogbookFormat.STRIP,
    val header: Boolean = true,
    val qr: Boolean = true,
    val english: Boolean = true,
    val stripWidth: Float = 22f,
    val stripLines: Int = 16,
    val stripPitch: Float = 6f,
    val bookletPitch: Float = 7f,
    val sheetRows: Int = 24,
    val sheetComment: Boolean = true,
    val quantity: Int = 12,
    val message: String = "",
) {
    /** Sérialisation compacte pour les réglages (le message n'est pas conservé). */
    fun encode(): String = listOf(
        format.name, header, qr, english, stripWidth, stripLines, stripPitch, bookletPitch, sheetRows, sheetComment, quantity,
    ).joinToString(";")

    companion object {
        fun decode(s: String): LogbookOptions = runCatching {
            val p = s.split(";")
            LogbookOptions(
                LogbookFormat.valueOf(p[0]), p[1].toBoolean(), p[2].toBoolean(), p[3].toBoolean(),
                p[4].toFloat(), p[5].toInt(), p[6].toFloat(), p[7].toFloat(), p[8].toInt(), p[9].toBoolean(), p[10].toInt(),
            )
        }.getOrDefault(LogbookOptions())
    }
}

/** Données d'une cache imprimées sur le logbook. */
data class LogbookInfo(val name: String, val gc: String, val owner: String, val placed: String, val coords: String)

fun Cache.logbookInfo(myName: String): LogbookInfo = LogbookInfo(
    name = name.trim().ifBlank { "Ma géocache" },
    gc = gcCode.trim().uppercase(),
    owner = (if (imported) placedBy.ifBlank { owner } else myName).trim(),
    placed = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(createdAt)),
    coords = formatCoords(lat, lon, CoordFormat.DMM),
)

private object T {
    const val NOT = "Ceci n’est pas un déchet — merci de ne pas déplacer ni jeter"
    const val FOUND = "Félicitations, vous avez trouvé une géocache !"
    const val WHAT = "Le geocaching est une chasse au trésor mondiale : des joueurs cachent des boîtes et publient leurs coordonnées GPS sur geocaching.com."
    const val TODO = "Signez le logbook, échangez un objet si vous le souhaitez (de valeur égale ou supérieure), puis remettez la cache exactement à sa place, bien refermée."
    const val CHANCE = "Trouvée par hasard ? Vous êtes le bienvenu : jetez un œil sur geocaching.com et laissez-la en place."
    const val EN_NOT = "This is not litter — please do not move or remove"
    const val EN_FOUND = "Congratulations, you found a geocache!"
    const val EN_TODO = "Sign the log, trade if you like (trade equal or up), then put the cache back exactly where you found it."
    const val EN_CHANCE = "Found it by accident? Visit geocaching.com and please leave it in place."
}

// ------------------------------------------------------------------ outils de dessin

private val HEAVY: Typeface =
    if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 800, false) else Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
private val SEMI: Typeface =
    if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 600, false) else Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

/*
 * Le repère est en mm : une police de 7 pt y mesure ~2,5 unités. À cette taille, Android arrondit
 * l'avance de chaque glyphe et les lettres se chevauchent. Tout texte est donc mesuré et dessiné
 * [TS] fois plus grand, puis réduit d'autant.
 */
private const val TS = 20f

private inline fun <R> Paint.big(block: Paint.() -> R): R {
    val s = textSize
    textSize = s * TS
    try { return block() } finally { textSize = s }
}

private fun Paint.width(t: String): Float = big { measureText(t) } / TS
private fun Paint.breakAt(t: String, maxW: Float): Int = big { breakText(t, true, maxW * TS, null) }
private fun Paint.asc(): Float = big { fontMetrics.ascent } / TS
private fun Paint.desc(): Float = big { fontMetrics.descent } / TS

private fun Canvas.text(s: String, x: Float, y: Float, p: Paint) {
    save()
    scale(1f / TS, 1f / TS)
    p.big { drawText(s, x * TS, y * TS, this) }
    restore()
}

/** Pinceau de texte ; [pt] = taille en points typographiques. */
private fun pen(
    pt: Float, color: Int = INK, bold: Boolean = false, heavy: Boolean = false, semi: Boolean = false,
    mono: Boolean = false, italic: Boolean = false, spacing: Float = 0f,
) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
    textSize = pt * PT
    this.color = color
    letterSpacing = spacing
    typeface = when {
        mono -> Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
        heavy -> HEAVY
        semi -> SEMI
        bold && italic -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
        bold -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        italic -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        else -> Typeface.SANS_SERIF
    }
}

private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

private fun stroke(color: Int, width: Float, dash: FloatArray? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color; style = Paint.Style.STROKE; strokeWidth = width
    dash?.let { pathEffect = DashPathEffect(it, 0f) }
}

/** Réduit la taille du texte pour qu'il tienne sur une ligne de largeur [maxW]. */
private fun Paint.fit(text: String, maxW: Float): Paint {
    val w = width(text)
    if (w > maxW && w > 0) textSize *= maxW / w
    return this
}

/** Découpe en lignes (mots entiers ; un mot trop long est coupé). */
private fun wrap(text: String, p: Paint, maxW: Float): List<String> = text.split('\n').flatMap { para ->
    val out = mutableListOf<String>()
    var line = ""
    para.split(' ').filter { it.isNotEmpty() }.forEach { word ->
        val tryLine = if (line.isEmpty()) word else "$line $word"
        if (p.width(tryLine) <= maxW) line = tryLine
        else {
            if (line.isNotEmpty()) out += line
            var rest = word
            while (p.width(rest) > maxW) {
                val n = p.breakAt(rest, maxW).coerceAtLeast(1)
                out += rest.substring(0, n); rest = rest.substring(n)
            }
            line = rest
        }
    }
    if (line.isNotEmpty() || out.isEmpty()) out += line
    out
}

/**
 * Bloc de texte à partir de [top] ; renvoie sa hauteur. Avec [c] null : mesure seulement.
 */
private fun block(c: Canvas?, text: String, p: Paint, x: Float, top: Float, w: Float, center: Boolean = true, lh: Float = 1.2f): Float {
    if (text.isBlank()) return 0f
    val lines = wrap(text, p, w)
    val step = p.textSize * lh
    if (c != null) {
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        val asc = p.asc()
        val pad = (step - (p.desc() - asc)) / 2
        lines.forEachIndexed { i, s ->
            c.text(s, if (center) x + w / 2 else x, top + i * step + pad - asc, p)
        }
    }
    return lines.size * step
}

private fun qrMatrix(gc: String): BitMatrix? = if (!isValidGcCode(gc)) null else runCatching {
    QRCodeWriter().encode(
        "https://coord.info/$gc", BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
}.getOrNull()

/** QR code avec une marge blanche de 2 modules. */
private fun drawQr(c: Canvas?, m: BitMatrix, x: Float, y: Float, size: Float) {
    if (c == null) return
    val n = m.width
    val cell = size / (n + 4)
    c.drawRect(x, y, x + size, y + size, fill(WHITE))
    val black = fill(0xFF000000.toInt()).apply { isAntiAlias = false }
    for (row in 0 until n) for (col in 0 until n) if (m[col, row]) {
        val l = x + (col + 2) * cell
        val t = y + (row + 2) * cell
        c.drawRect(l, t, l + cell * 1.03f, t + cell * 1.03f, black)
    }
}

// ------------------------------------------------------------------ bandes

/** Dessine une bande en (x0, y0) et renvoie sa longueur en mm ; [c] null = mesure. */
private fun strip(c: Canvas?, d: LogbookInfo, o: LogbookOptions, x0: Float, y0: Float): Float {
    val w = o.stripWidth.coerceIn(10f, 80f)
    val lines = o.stripLines.coerceIn(1, 80)
    val pitch = o.stripPitch.coerceIn(4f, 16f)
    val fs = (w * 0.32f).coerceIn(4.5f, 8f)
    val sfs = max(4f, fs - 2.2f)
    val big = w >= 16
    val ix = x0 + 0.8f
    val iw = w - 1.6f
    val qr = if (o.header && o.qr && w >= 18) qrMatrix(d.gc) else null
    var y = y0

    if (o.header) {
        val band = pen(max(3.8f, fs - 3f), WHITE, heavy = true, spacing = 0.06f)
        val label = if (big) "GÉOCACHE OFFICIELLE" else "GÉOCACHE"
        band.fit(label, iw)
        val bandH = band.textSize * 1.1f + 1.2f
        c?.drawRect(x0, y, x0 + w, y + bandH, fill(GREEN))
        block(c, label, band, ix, y + 0.6f, iw, lh = 1.1f)
        y += bandH + 0.7f
        fun item(text: String, p: Paint, single: Boolean = false) {
            if (text.isBlank()) return
            if (single) p.fit(text, iw)
            y += block(c, text, p, ix, y, iw, lh = 1.18f) + 0.7f
        }
        item(d.gc.ifBlank { "GC" }, pen(fs, bold = true), single = true)
        item(d.name, pen(fs * 0.75f, semi = true))
        if (d.owner.isNotBlank()) item("par ${d.owner}", pen(sfs))
        if (d.placed.isNotBlank()) item((if (big) "posée le " else "") + d.placed, pen(sfs))
        if (qr != null) {
            val q = min(18f, w - 4f)
            drawQr(c, qr, x0 + (w - q) / 2, y + 0.3f, q)
            y += q + 0.6f + 0.7f
        }
        item(if (big) "Ne pas jeter ni déplacer." else "Ne pas jeter", pen(sfs, ORANGE, bold = true))
        if (big) item("Signez, puis remettez la cache exactement à sa place.", pen(sfs))
        if (o.english && big) item("Geocache — not litter. Sign & put back.", pen(sfs, 0xFF555555.toInt(), italic = true))
        if (big) item("geocaching.com", pen(sfs))
        y += 0.5f
    } else {
        val h = if (w < 16) 9f else 12f
        val gc = pen(fs, bold = true).fit(d.gc.ifBlank { "GC" }, iw)
        val nm = pen(fs * 0.75f).fit(d.name, iw)
        val th = gc.textSize * 1.15f + nm.textSize * 1.15f
        val t = y + (h - th) / 2
        block(c, d.gc.ifBlank { "GC" }, gc, ix, t, iw, lh = 1.15f)
        block(c, d.name, nm, ix, t + gc.textSize * 1.15f, iw, lh = 1.15f)
        y += h
    }
    c?.drawLine(x0, y + 0.175f, x0 + w, y + 0.175f, stroke(INK, 0.35f))
    y += 0.35f

    val rule = stroke(RULE, 0.15f)
    for (i in 1..lines) c?.drawLine(x0, y + i * pitch, x0 + w, y + i * pitch, rule)
    y += lines * pitch

    val foot = pen(max(4f, fs - 2f), 0xFF666666.toInt())
    y += 0.5f
    y += block(c, "geocaching.com", foot, ix, y, iw) + 0.5f
    c?.drawRect(x0, y0, x0 + w, y, stroke(LIGHT, 0.25f, floatArrayOf(1.2f, 0.8f)))
    return y - y0
}

/** Longueur d'une bande et nombre de lignes maximal pour tenir sur une A4. */
data class StripInfo(val length: Float, val tooLong: Boolean, val maxLines: Int, val perPage: Int)

fun stripInfo(d: LogbookInfo, o: LogbookOptions): StripInfo {
    val len = strip(null, d, o, 0f, 0f)
    val pitch = o.stripPitch.coerceIn(4f, 16f)
    val over = len - o.stripLines.coerceIn(1, 80) * pitch
    val w = o.stripWidth.coerceIn(10f, 80f)
    val perRow = max(1, floor((AVAIL_W + GAP) / (w + GAP)).toInt())
    val rows = max(1, floor((AVAIL_H + GAP) / (min(len, AVAIL_H) + GAP)).toInt())
    return StripInfo(len, len > AVAIL_H, max(1, floor((AVAIL_H - over) / pitch).toInt()), perRow * rows)
}

private fun stripPages(infos: List<LogbookInfo>, o: LogbookOptions): List<(Canvas) -> Unit> {
    val w = o.stripWidth.coerceIn(10f, 80f)
    data class Item(val d: LogbookInfo, val len: Float)
    val items = infos.flatMap { d -> val len = min(strip(null, d, o, 0f, 0f), AVAIL_H); List(o.quantity.coerceIn(1, 200)) { Item(d, len) } }
        .sortedByDescending { it.len }
    // Rangées (étagères), puis pages.
    val shelves = mutableListOf<MutableList<Item>>()
    items.forEach { it ->
        val cur = shelves.lastOrNull()
        if (cur == null || cur.size * (w + GAP) + w > AVAIL_W + 0.01f) shelves += mutableListOf(it) else cur += it
    }
    val pages = mutableListOf<MutableList<MutableList<Item>>>()
    var used = 0f
    shelves.forEach { sh ->
        val h = sh.maxOf { it.len }
        val cur = pages.lastOrNull()
        if (cur == null || used + GAP + h > AVAIL_H + 0.5f) { pages += mutableListOf(sh); used = h } else { cur += sh; used += GAP + h }
    }
    return pages.map { page ->
        { c: Canvas ->
            var y = MARGIN
            page.forEach { sh ->
                var x = MARGIN
                sh.forEach { strip(c, it.d, o, x, y); x += w + GAP }
                y += sh.maxOf { it.len } + GAP
            }
        }
    }
}

// ------------------------------------------------------------------ livret 8 pages

private const val CELL_W = 297f / 4
private const val CELL_H = 105f
private const val PAD_X = 5.5f
private const val PAD_Y = 6f

/** Couverture (page 1). */
private fun cover(c: Canvas, d: LogbookInfo, o: LogbookOptions, x: Float, y: Float, w: Float, h: Float) {
    val off = o.header
    c.drawRect(x, y, x + w, y + h, stroke(if (off) GREEN else INK, 0.5f))
    val iw = w - 6f
    val ix = x + 3f
    fun stack(cc: Canvas?, top: Float): Float {
        var yy = top
        fun add(text: String, p: Paint, gap: Float = 1.6f) { if (text.isNotBlank()) yy += block(cc, text, p, ix, yy, iw, lh = 1.15f) + gap }
        if (!off) add("LOGBOOK", pen(7f, GREEN, heavy = true, spacing = 0.25f))
        add(d.name, pen(13f, heavy = true))
        if (d.gc.isNotBlank()) {
            val p = pen(12f, WHITE, bold = true, mono = true)
            val tw = p.width(d.gc) + 6f
            val th = p.textSize * 1.15f + 2f
            cc?.drawRoundRect(RectF(x + (w - tw) / 2, yy, x + (w + tw) / 2, yy + th), 1f, 1f, fill(INK))
            block(cc, d.gc, p, ix, yy + 1f, iw, lh = 1.15f)
            yy += th + 1.6f
        }
        if (d.owner.isNotBlank()) add("par ${d.owner}", pen(7f, GREY))
        if (d.placed.isNotBlank()) add("posée le ${d.placed}", pen(7f, GREY))
        if (off && d.coords.isNotBlank()) add(d.coords, pen(7f, GREY, mono = true))
        if (!off) add("Géocache — merci de ne pas jeter", pen(6.5f, GREEN, semi = true), 0f)
        return yy - top
    }
    if (off) {
        val band = pen(7f, WHITE, heavy = true, spacing = 0.1f)
        val en = pen(7f, 0xBFFFFFFF.toInt(), semi = true, spacing = 0.1f)
        val bh = 4f + band.textSize * 1.3f * (if (o.english) 2 else 1)
        c.drawRect(x, y, x + w, y + bh, fill(GREEN))
        block(c, "GÉOCACHE OFFICIELLE", band, x, y + 2f, w, lh = 1.3f)
        if (o.english) block(c, "OFFICIAL GEOCACHE", en, x, y + 2f + band.textSize * 1.3f, w, lh = 1.3f)
        stack(c, y + bh + 3f)
        // Bas de couverture : avertissement puis LOGBOOK
        val tag = pen(7f, GREEN, heavy = true, spacing = 0.25f)
        val warn = pen(6.5f, ORANGE, heavy = true)
        val warnText = "CECI N’EST PAS UN DÉCHET\nNE PAS JETER NI DÉPLACER"
        val tagH = tag.textSize * 1.2f
        val warnH = block(null, warnText, warn, ix, 0f, iw, lh = 1.25f)
        block(c, "LOGBOOK", tag, ix, y + h - 4f - tagH, iw)
        block(c, warnText, warn, ix, y + h - 4f - tagH - 1.6f - warnH, iw, lh = 1.25f)
    } else {
        val total = stack(null, 0f)
        stack(c, y + (h - total) / 2)
    }
}

/** Page 2 : mode d'emploi pour le trouveur. */
private fun instructions(c: Canvas, d: LogbookInfo, o: LogbookOptions, msg: String, x: Float, y: Float, w: Float, h: Float) {
    var yy = y
    fun para(text: String, p: Paint) { yy += block(c, text, p, x, yy, w, center = false, lh = 1.3f) + 1.5f }
    para(T.FOUND, pen(7f, bold = true))
    if (o.header) para(T.WHAT, pen(7f))
    para(T.TODO, pen(7f))
    if (msg.isNotBlank()) {
        val p = pen(7f)
        val hh = block(null, msg, p, x + 2f, 0f, w - 2f, center = false, lh = 1.3f)
        c.drawRect(x, yy, x + 0.5f, yy + hh, fill(GREEN))
        block(c, msg, p, x + 2f, yy, w - 2f, center = false, lh = 1.3f)
        yy += hh + 1.5f
    }
    if (o.english) para("${T.EN_FOUND} ${T.EN_TODO}", pen(7f, 0xFF555555.toInt(), italic = true))
    val foot = pen(6f, LIGHT)
    block(c, "Date · Pseudo", foot, x, y + h - foot.textSize * 1.2f, w)
}

/** Page 8 : dos du livret. */
private fun back(c: Canvas, d: LogbookInfo, o: LogbookOptions, x: Float, y: Float, w: Float, h: Float) {
    val qr = if (o.qr) qrMatrix(d.gc) else null
    fun stack(cc: Canvas?, top: Float): Float {
        var yy = top
        fun add(text: String, p: Paint) { if (text.isNotBlank()) yy += block(cc, text, p, x, yy, w, lh = 1.3f) + 1.5f }
        if (qr != null) { drawQr(cc, qr, x + (w - 20f) / 2, yy, 20f); yy += 21.5f }
        add(d.gc, pen(7f, bold = true, mono = true))
        add(d.coords, pen(7f, GREY, mono = true))
        add(T.CHANCE, pen(6.5f))
        if (o.english) add(T.EN_CHANCE, pen(6.5f, 0xFF555555.toInt(), italic = true))
        add("geocaching.com", pen(7f, GREY))
        return yy - top
    }
    stack(c, y + (h - stack(null, 0f)) / 2)
}

/** Pages 3 à 7 : lignes à signer. */
private fun logPage(c: Canvas, o: LogbookOptions, n: Int, x: Float, y: Float, w: Float, h: Float) {
    val pitch = o.bookletPitch.coerceIn(5f, 12f)
    val count = max(3, floor((h - 6f) / pitch).toInt())
    val rule = stroke(RULE, 0.15f)
    for (i in 1..count) c.drawLine(x, y + i * pitch, x + w, y + i * pitch, rule)
    val p = pen(6f, LIGHT)
    block(c, n.toString(), p, x, y + h - p.textSize * 1.2f, w)
}

private fun bookletPage(d: LogbookInfo, o: LogbookOptions): (Canvas) -> Unit = { c ->
    c.save()
    // Feuille A4 en paysage : tourné de 90° sur la page portrait.
    c.translate(PAGE_W, 0f)
    c.rotate(90f)
    // Haut (tête-bêche) : 5 4 3 2 · bas : 6 7 8 1
    val top = listOf(5, 4, 3, 2)
    val bottom = listOf(6, 7, 8, 1)
    listOf(top to 0f, bottom to CELL_H).forEach { (row, rowY) ->
        row.forEachIndexed { col, n ->
            val cx = col * CELL_W
            c.save()
            if (rowY == 0f) c.rotate(180f, cx + CELL_W / 2, rowY + CELL_H / 2)
            val x = cx + PAD_X
            val y = rowY + PAD_Y
            val w = CELL_W - 2 * PAD_X
            val h = CELL_H - 2 * PAD_Y
            when (n) {
                1 -> cover(c, d, o, x, y, w, h)
                2 -> instructions(c, d, o, o.message, x, y, w, h)
                8 -> back(c, d, o, x, y, w, h)
                else -> logPage(c, o, n, x, y, w, h)
            }
            c.restore()
        }
    }
    // Pliures et découpe
    val dotted = stroke(RULE, 0.15f, floatArrayOf(0.4f, 0.6f))
    for (i in 1..3) c.drawLine(i * CELL_W, 0f, i * CELL_W, 2 * CELL_H, dotted)
    c.drawLine(0f, CELL_H, CELL_W, CELL_H, dotted)
    c.drawLine(3 * CELL_W, CELL_H, 4 * CELL_W, CELL_H, dotted)
    c.drawLine(CELL_W, CELL_H, 3 * CELL_W, CELL_H, stroke(ORANGE, 0.4f, floatArrayOf(1.6f, 1.2f)))
    val sc = pen(10f, ORANGE)
    c.drawRect(CELL_W - 3f, CELL_H - 2.6f, CELL_W + 1f, CELL_H + 1.4f, fill(WHITE))
    block(c, "✂", sc, CELL_W - 3f, CELL_H - 2.6f, 4f, lh = 1f)
    c.restore()
}

// ------------------------------------------------------------------ tableau A4

private fun sheetPages(d: LogbookInfo, o: LogbookOptions): List<(Canvas) -> Unit> {
    val rowsWanted = o.sheetRows.coerceIn(5, 45)
    val n = o.quantity.coerceIn(1, 200)
    val rowH = max(5.5f, (PAGE_H - 16f - 40f) / (rowsWanted + 1))
    val qr = if (o.header && o.qr) qrMatrix(d.gc) else null
    var counter = 0
    return (0 until n).map { pageIdx ->
        val first = pageIdx == 0 && o.header
        val rows = if (first) max(3, rowsWanted - ceil(48f / rowH).toInt()) else rowsWanted
        val startNo = counter
        counter += rows
        val draw: (Canvas) -> Unit = { c ->
            val x0 = 10f
            val w = PAGE_W - 20f
            var y = 10f
            // En-tête
            val tag = pen(7f, GREEN, heavy = true, spacing = 0.25f)
            val name = pen(18f, heavy = true)
            val gc = pen(16f, bold = true, mono = true)
            val meta = pen(7f, GREY)
            val leftW = w * 0.62f
            val nameH = block(null, d.name, name, x0, 0f, leftW, center = false, lh = 1.1f)
            val leftH = tag.textSize * 1.2f + nameH
            val metaText = listOfNotNull(d.owner.takeIf { it.isNotBlank() }?.let { "par $it" }, d.placed.takeIf { it.isNotBlank() }?.let { "posée le $it" }).joinToString(" · ")
            val rightH = gc.textSize * 1.2f + meta.textSize * 1.2f
            val headH = max(leftH, rightH)
            block(c, "LOGBOOK", tag, x0, y + headH - leftH, leftW, center = false)
            block(c, d.name, name, x0, y + headH - nameH, leftW, center = false, lh = 1.1f)
            gc.textAlign = Paint.Align.RIGHT
            if (d.gc.isNotBlank()) c.text(d.gc, x0 + w, y + headH - meta.textSize * 1.2f - gc.desc(), gc)
            meta.textAlign = Paint.Align.RIGHT
            c.text(metaText, x0 + w, y + headH - meta.desc(), meta)
            y += headH + 2.5f
            c.drawLine(x0, y + 0.3f, x0 + w, y + 0.3f, stroke(INK, 0.6f))
            y += 0.6f + 3f

            if (first) {
                val bh = 44f
                c.drawRoundRect(RectF(x0, y, x0 + w, y + bh), 1.5f, 1.5f, stroke(GREEN, 0.5f))
                val band = pen(9f, WHITE, heavy = true, spacing = 0.12f)
                val bandH = band.textSize * 1.2f + 3.6f
                c.save()
                c.clipRect(x0, y, x0 + w, y + bh)
                c.drawRoundRect(RectF(x0, y, x0 + w, y + bandH + 1.5f), 1.5f, 1.5f, fill(GREEN))
                c.drawRect(x0, y + bandH, x0 + w, y + bandH + 1.5f, fill(WHITE))
                block(c, "GÉOCACHE OFFICIELLE" + if (o.english) " · OFFICIAL GEOCACHE" else "", band, x0 + 3.5f, y + 1.8f, w - 7f, center = false)
                val qrSize = 30f
                val tw = w - 7f - (if (qr != null) qrSize + 4f else 0f)
                var ty = y + bandH + 2.5f
                fun para(text: String, p: Paint) { ty += block(c, text, p, x0 + 3.5f, ty, tw, center = false, lh = 1.35f) + 1.3f }
                para(T.NOT.uppercase(Locale.FRANCE), pen(7.6f, ORANGE, bold = true))
                para("${T.FOUND} ${T.WHAT}", pen(7.6f))
                para(T.TODO, pen(7.6f))
                if (o.message.isNotBlank()) para(o.message, pen(7.6f, GREEN))
                if (o.english) para("${T.EN_FOUND} ${T.EN_NOT}. ${T.EN_TODO}", pen(7.6f, 0xFF555555.toInt(), italic = true))
                if (d.coords.isNotBlank()) para(d.coords, pen(7.6f, mono = true))
                if (qr != null) {
                    val qx = x0 + w - 3.5f - qrSize
                    drawQr(c, qr, qx, y + bandH + 1.5f, qrSize)
                    block(c, "coord.info/${d.gc}", pen(6f, 0xFF555555.toInt()), qx - 4f, y + bandH + 1.5f + qrSize + 0.3f, qrSize + 8f)
                }
                c.restore()
                y += bh + 4f
            }

            // Tableau
            val numW = 9f
            val dateW = w * 0.22f
            val nameW = if (o.sheetComment) w * 0.30f else w - numW - dateW
            val cols = listOfNotNull(numW, dateW, nameW, if (o.sheetComment) w - numW - dateW - nameW else null)
            val th = pen(7.5f, GREEN, bold = true, spacing = 0.08f)
            val headers = listOfNotNull("N°", "DATE", "PSEUDO", if (o.sheetComment) "COMMENTAIRE" else null)
            val thH = th.textSize * 1.2f + 3f
            var cx = x0
            headers.forEachIndexed { i, s ->
                th.textAlign = if (i == 0) Paint.Align.CENTER else Paint.Align.LEFT
                c.text(s, if (i == 0) cx + cols[i] / 2 else cx + 2f, y + 1.5f - th.asc(), th)
                cx += cols[i]
            }
            y += thH
            c.drawLine(x0, y, x0 + w, y, stroke(INK, 0.3f))
            val rule = stroke(RULE, 0.15f)
            val sep = stroke(0xFFE2E2E2.toInt(), 0.15f)
            val num = pen(7f, 0xFF999999.toInt()).apply { textAlign = Paint.Align.CENTER }
            val tableTop = y
            for (r in 1..rows) {
                val by = tableTop + r * rowH
                c.drawLine(x0, by, x0 + w, by, rule)
                c.text((startNo + r).toString(), x0 + numW / 2, by - rowH / 2 + num.textSize * 0.35f, num)
            }
            var sx = x0
            cols.dropLast(1).forEach { cw -> sx += cw; c.drawLine(sx, tableTop, sx, tableTop + rows * rowH, sep) }

            val foot = pen(7f, 0xFF777777.toInt())
            block(c, "Page ${pageIdx + 1}/$n · Merci de remettre la cache exactement à sa place · geocaching.com", foot, x0, PAGE_H - 8f - foot.textSize * 1.2f, w)
        }
        draw
    }
}

// ------------------------------------------------------------------ document

/** Pages à dessiner (repère en mm, page A4). */
fun logbookPages(infos: List<LogbookInfo>, o: LogbookOptions): List<(Canvas) -> Unit> = when (o.format) {
    LogbookFormat.STRIP -> stripPages(infos, o)
    LogbookFormat.BOOKLET -> infos.flatMap { d -> List(o.quantity.coerceIn(1, 200)) { bookletPage(d, o) } }
    LogbookFormat.SHEET -> infos.flatMap { sheetPages(it, o) }
}

/** Aperçu d'une page en image ([pxPerMm] pixels par mm). */
fun renderLogbookPreview(page: (Canvas) -> Unit, pxPerMm: Float = 2f): Bitmap {
    val bmp = Bitmap.createBitmap((PAGE_W * pxPerMm).toInt(), (PAGE_H * pxPerMm).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(WHITE)
    c.scale(pxPerMm, pxPerMm)
    page(c)
    return bmp
}

/** Écrit le PDF des logbooks et renvoie le fichier. */
fun buildLogbookPdf(context: Context, infos: List<LogbookInfo>, o: LogbookOptions): File {
    val doc = PdfDocument()
    val pageW = (PAGE_W * MM).toInt() // 595
    val pageH = (PAGE_H * MM).toInt() // 842
    logbookPages(infos, o).forEachIndexed { i, draw ->
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, i + 1).create())
        page.canvas.scale(MM, MM)
        draw(page.canvas)
        doc.finishPage(page)
    }
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val one = if (infos.size == 1) infos[0].gc.ifBlank { infos[0].name } else "${infos.size}-caches"
    val file = File(dir, "logbook-${one.replace(Regex("""[^\w-]+"""), "_")}.pdf")
    file.outputStream().use { doc.writeTo(it) }
    doc.close()
    return file
}
