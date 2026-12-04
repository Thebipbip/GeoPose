# -*- coding: utf-8 -*-
"""Génère le manuel d'utilisation de GeoPose au format PDF."""
import math
import sys
from reportlab.lib.pagesizes import A4
from reportlab.lib.units import mm
from reportlab.lib import colors
from reportlab.lib.colors import HexColor, Color
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.enums import TA_CENTER
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (BaseDocTemplate, PageTemplate, Frame, Paragraph, Spacer, Table,
                                TableStyle, PageBreak, Flowable, KeepTogether, NextPageTemplate)
from reportlab.platypus.tableofcontents import TableOfContents

# Usage : python docs/generer_manuel.py [sortie.pdf]   (prérequis : pip install reportlab)
# Sans argument, le PDF est écrit à la racine du projet.
import os
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "Manuel_utilisation_GeoPose.pdf")
F = "C:/Windows/Fonts/"
pdfmetrics.registerFont(TTFont("UI", F + "segoeui.ttf"))
pdfmetrics.registerFont(TTFont("UI-B", F + "segoeuib.ttf"))
pdfmetrics.registerFont(TTFont("UI-I", F + "segoeuii.ttf"))
pdfmetrics.registerFont(TTFont("UI-BI", F + "segoeuiz.ttf"))
pdfmetrics.registerFont(TTFont("Sym", F + "seguisym.ttf"))
pdfmetrics.registerFontFamily("UI", normal="UI", bold="UI-B", italic="UI-I", boldItalic="UI-BI")

# --- Couleurs de l'appli (CacheType / MapColors) ---
GREEN = HexColor("#2E8B3A")    # traditionnelle
ORANGE = HexColor("#EF8A00")   # multi
BLUE = HexColor("#1565C0")     # mystère
FINAL = HexColor("#B71C1C")
SELECTED = HexColor("#1976D2")
CONFLICT = HexColor("#D32F2F")
ARCHIVED = HexColor("#8D8D8D")
IMP_WP = HexColor("#BDBDBD")
OWNED = HexColor("#FFB300")
BROWN = HexColor("#7B5B3A")
INK = HexColor("#1F2A24")
MUTED = HexColor("#5B6660")
ACCENT = HexColor("#2E6B3A")
SOFT = HexColor("#EEF4EE")
LINE = HexColor("#D5DED6")
MAPBG = HexColor("#EEF0E6")

TYPE_COLORS = [
    ("Traditionnelle", "#2E8B3A"), ("Multi-cache", "#EF8A00"), ("Mystère", "#1565C0"),
    ("Letterbox", "#283593"), ("Wherigo", "#0288D1"), ("EarthCache", "#8D6E63"),
    ("Virtuelle", "#00838F"), ("Webcam", "#6A1B9A"), ("Événement", "#C62828"), ("Autre", "#546E7A"),
]

# --- Styles ---
body = ParagraphStyle("body", fontName="UI", fontSize=10, leading=14.5, textColor=INK, spaceAfter=5)
small = ParagraphStyle("small", parent=body, fontSize=8.6, leading=11.5, textColor=MUTED, spaceAfter=0)
cell = ParagraphStyle("cell", parent=body, fontSize=9, leading=12, spaceAfter=0)
cellb = ParagraphStyle("cellb", parent=cell, fontName="UI-B")
h1 = ParagraphStyle("h1", fontName="UI-B", fontSize=20, leading=24, textColor=ACCENT, spaceBefore=16, spaceAfter=10)
h2 = ParagraphStyle("h2", fontName="UI-B", fontSize=13, leading=17, textColor=INK, spaceBefore=10, spaceAfter=5)
bullet = ParagraphStyle("bullet", parent=body, leftIndent=14, bulletIndent=3, spaceAfter=3)
step = ParagraphStyle("step", parent=body, leftIndent=20, bulletIndent=2, spaceAfter=4)
note = ParagraphStyle("note", parent=body, fontSize=9.4, leading=13.5, spaceAfter=0)


def S(ch):
    """Symbole rendu avec la police Segoe UI Symbol."""
    return f'<font name="Sym">{ch}</font>'


def P(t, st=body):
    return Paragraph(t, st)


def bullets(items, st=bullet):
    return [Paragraph(t, st, bulletText="•") for t in items]


def steps(items):
    return [Paragraph(t, step, bulletText=f"{i}.") for i, t in enumerate(items, 1)]


def box(content, bg=SOFT, border=ACCENT, title=None):
    flow = []
    if title:
        flow.append(P(f"<b>{title}</b>", ParagraphStyle("bt", parent=note, textColor=border, spaceAfter=3)))
    flow += content if isinstance(content, list) else [P(content, note)]
    t = Table([[flow]], colWidths=[170 * mm])
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), bg),
        ("LINEBEFORE", (0, 0), (0, -1), 3, border),
        ("LEFTPADDING", (0, 0), (-1, -1), 10), ("RIGHTPADDING", (0, 0), (-1, -1), 10),
        ("TOPPADDING", (0, 0), (-1, -1), 7), ("BOTTOMPADDING", (0, 0), (-1, -1), 8),
    ]))
    return KeepTogether([Spacer(1, 4), t, Spacer(1, 6)])


def table(rows, widths, header=True):
    data = [[c if isinstance(c, Flowable) else P(c, cellb if (header and i == 0) else cell) for c in r]
            for i, r in enumerate(rows)]
    t = Table(data, colWidths=widths, repeatRows=1 if header else 0)
    st = [
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("LINEBELOW", (0, 0), (-1, -1), 0.5, LINE),
        ("TOPPADDING", (0, 0), (-1, -1), 5), ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
        ("LEFTPADDING", (0, 0), (-1, -1), 6), ("RIGHTPADDING", (0, 0), (-1, -1), 6),
    ]
    if header:
        st += [("BACKGROUND", (0, 0), (-1, 0), SOFT), ("LINEBELOW", (0, 0), (-1, 0), 1, ACCENT)]
    t.setStyle(TableStyle(st))
    return t


# ---------------------------------------------------------------- Dessins
def teardrop(c, cx, tip_y, w, h):
    """Chemin en goutte (épingle), pointe en bas à (cx, tip_y)."""
    r = w / 2
    cy = tip_y + h - r
    d = cy - tip_y
    th = math.degrees(math.acos(r / d))
    p = c.beginPath()
    p.moveTo(cx, tip_y)
    p.arcTo(cx - r, cy - r, cx + r, cy + r, -90 + th, 360 - 2 * th)
    p.close()
    return p, cy, r


def draw_pin(c, cx, tip_y, color, mine=False, small_=False, alpha=1.0):
    s = 0.7 if small_ else 1.0
    w, h = 13 * s, 19 * s
    p, cy, r = teardrop(c, cx, tip_y, w, h)
    c.saveState()
    c.setLineJoin(1)
    if mine:
        c.setFillColor(colors.white, alpha=alpha); c.drawPath(p, stroke=0, fill=1)
        c.setFillColor(color, alpha=0.33 * alpha); c.drawPath(p, stroke=0, fill=1)
        c.setStrokeColor(color, alpha=alpha); c.setLineWidth(1.5); c.setDash(2.6, 1.8)
        c.drawPath(p, stroke=1, fill=0); c.setDash()
    else:
        c.setFillColor(colors.white, alpha=0.7 * alpha); c.drawPath(p, stroke=0, fill=1)
        c.setFillColor(color, alpha=0.25 * alpha); c.drawPath(p, stroke=0, fill=1)
        c.saveState()
        c.clipPath(p, stroke=0, fill=0)
        c.setStrokeColor(color, alpha=0.6 * alpha); c.setLineWidth(0.7)
        x = cx - w - h
        while x < cx + w + h:
            c.line(x, tip_y, x + h, tip_y + h); x += 2.4 * s
        c.restoreState()
        c.setStrokeColor(color, alpha=alpha); c.setLineWidth(1.2); c.drawPath(p, stroke=1, fill=0)
    c.setFillColor(color, alpha=alpha)
    c.circle(cx, cy, r * 0.36, stroke=0, fill=1)
    c.restoreState()


def draw_wp_icon(c, x, y, size, kind):
    """Icônes brunes de l'appli : parking, début de sentier, point de référence."""
    k = size / 24.0
    c.saveState()
    c.translate(x, y + size)
    c.scale(k, -k)  # repère des vecteurs Android (y vers le bas)
    c.setFillColor(BROWN); c.setStrokeColor(colors.white); c.setLineWidth(1)
    c.roundRect(1.5, 1.5, 21, 21, 3.5, stroke=1, fill=1)
    c.setFillColor(colors.white); c.setStrokeColor(colors.white)
    c.setLineCap(1); c.setLineJoin(1)
    if kind == "parking":
        p = c.beginPath()
        p.moveTo(8.5, 5.5); p.lineTo(13.5, 5.5)
        p.arcTo(9.5, 5.5, 17.5, 13.5, -90, 180)
        p.lineTo(11.1, 13.5); p.lineTo(11.1, 18.5); p.lineTo(8.5, 18.5); p.close()
        c.drawPath(p, stroke=0, fill=1)
        c.setFillColor(BROWN)
        p = c.beginPath()
        p.moveTo(11.1, 8); p.lineTo(13.4, 8); p.arcTo(11.9, 8, 14.9, 11, -90, 180)
        p.lineTo(11.1, 11); p.close()
        c.drawPath(p, stroke=0, fill=1)
    elif kind == "trailhead":
        c.circle(13.2, 5.2, 1.6, stroke=0, fill=1)
        p = c.beginPath(); p.moveTo(9, 8.6); p.lineTo(11.6, 8); p.lineTo(12.4, 12); p.lineTo(9.8, 12.6); p.close()
        c.drawPath(p, stroke=0, fill=1)
        c.setLineWidth(1.7)
        c.line(12.6, 8, 11.8, 13.2); c.line(11.8, 13.2, 9.6, 18.6); c.line(11.8, 13.2, 14.4, 18.6)
        c.line(12.4, 9.4, 14.8, 11.8)
        c.setLineWidth(1.2); c.line(16, 9.4, 16.6, 19)
    elif kind == "reference":
        c.setLineWidth(1.6); c.line(8, 5, 8, 19)
        p = c.beginPath(); p.moveTo(8.8, 5.4); p.lineTo(17.2, 5.4); p.lineTo(15, 8.2); p.lineTo(17.2, 11)
        p.lineTo(8.8, 11); p.close()
        c.drawPath(p, stroke=0, fill=1)
    c.restoreState()


def draw_circle(c, cx, cy, r, color, stroke=None, width=1.0, dashed=False, fill_alpha=0.15):
    c.saveState()
    c.setFillColor(color, alpha=fill_alpha)
    c.setStrokeColor(stroke or color)
    c.setLineWidth(width)
    if dashed:
        c.setDash(4, 3)
    c.circle(cx, cy, r, stroke=1, fill=1)
    c.restoreState()


def draw_locate(c, cx, cy, r, color):
    c.saveState()
    c.setStrokeColor(color); c.setFillColor(color); c.setLineWidth(r * 0.16)
    c.circle(cx, cy, r * 0.62, stroke=1, fill=0)
    c.circle(cx, cy, r * 0.3, stroke=0, fill=1)
    for dx, dy in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        c.line(cx + dx * r * 0.62, cy + dy * r * 0.62, cx + dx * r, cy + dy * r)
    c.restoreState()


def draw_mylocation(c, cx, cy):
    """Position de l'utilisateur (personnage osmdroid simplifié : point bleu)."""
    c.saveState()
    c.setFillColor(HexColor("#2196F3"), alpha=0.18); c.circle(cx, cy, 9, stroke=0, fill=1)
    c.setFillColor(HexColor("#2196F3")); c.setStrokeColor(colors.white); c.setLineWidth(1.5)
    c.circle(cx, cy, 4.5, stroke=1, fill=1)
    c.restoreState()


class Icon(Flowable):
    def __init__(self, fn, w=34, h=28):
        super().__init__()
        self.fn, self.width, self.height = fn, w, h

    def wrap(self, *a):
        return self.width, self.height

    def draw(self):
        self.fn(self.canv, self.width, self.height)


def pin_icon(color, mine=False, small_=False, alpha=1.0):
    return Icon(lambda c, w, h: draw_pin(c, w / 2, 3 if not small_ else 6, color, mine, small_, alpha))


def wp_icon(kind):
    return Icon(lambda c, w, h: draw_wp_icon(c, w / 2 - 10, h / 2 - 10, 20, kind))


def circle_icon(color, stroke=None, width=1.0, dashed=False):
    return Icon(lambda c, w, h: draw_circle(c, w / 2, h / 2, 12, color, stroke, width, dashed), 34, 30)


def line_icon(color):
    def f(c, w, h):
        c.saveState(); c.setStrokeColor(color, alpha=0.67); c.setLineWidth(2); c.setDash(5, 3.4)
        c.line(2, h / 2, w - 2, h / 2); c.restoreState()
    return Icon(f)


class Swatches(Flowable):
    """Nuancier des couleurs par type de cache."""
    def __init__(self):
        super().__init__()
        self.width, self.height = 170 * mm, 62

    def wrap(self, *a):
        return self.width, self.height

    def draw(self):
        c = self.canv
        colw = self.width / 5
        for i, (name, hexc) in enumerate(TYPE_COLORS):
            col, row = i % 5, i // 5
            x = col * colw + 8
            y = self.height - 30 - row * 31
            draw_pin(c, x + 7, y, HexColor(hexc), mine=False)
            c.setFillColor(INK); c.setFont("UI", 9)
            c.drawString(x + 20, y + 7, name)


class ScreenDiagram(Flowable):
    """Schéma de l'écran principal avec repères numérotés."""
    def __init__(self):
        super().__init__()
        self.width, self.height = 170 * mm, 300

    def wrap(self, *a):
        return self.width, self.height

    def badge(self, x, y, n):
        c = self.canv
        c.setFillColor(ACCENT); c.circle(x, y, 7.5, stroke=0, fill=1)
        c.setFillColor(colors.white); c.setFont("UI-B", 9); c.drawCentredString(x, y - 3.2, str(n))

    def draw(self):
        c = self.canv
        pw, ph = 158, 290
        px, py = 18, 5
        # téléphone
        c.setFillColor(HexColor("#222")); c.roundRect(px - 6, py - 6, pw + 12, ph + 12, 16, stroke=0, fill=1)
        c.setFillColor(MAPBG); c.rect(px, py, pw, ph, stroke=0, fill=1)
        # fond de carte stylisé
        c.saveState()
        p = c.beginPath(); p.rect(px, py, pw, ph); c.clipPath(p, stroke=0, fill=0)
        c.setFillColor(HexColor("#CFE5C4")); c.circle(px + 30, py + 210, 45, stroke=0, fill=1)
        c.setFillColor(HexColor("#AAD3DF")); c.ellipse(px + 100, py + 40, px + 190, py + 110, stroke=0, fill=1)
        c.setStrokeColor(colors.white); c.setLineWidth(5)
        c.line(px - 5, py + 150, px + pw + 5, py + 175)
        c.line(px + 70, py - 5, px + 95, py + ph + 5)
        c.setStrokeColor(HexColor("#F7D58B")); c.setLineWidth(3)
        c.line(px - 5, py + 150, px + pw + 5, py + 175)
        # cercles et épingles
        draw_circle(c, px + 50, py + 120, 26, GREEN)
        draw_circle(c, px + 118, py + 205, 26, ORANGE, dashed=False)
        draw_circle(c, px + 112, py + 140, 22, BLUE, dashed=True)
        c.setStrokeColor(ORANGE, alpha=0.67); c.setLineWidth(1.6); c.setDash(4, 3)
        c.line(px + 118, py + 205, px + 135, py + 245); c.setDash()
        draw_circle(c, px + 135, py + 245, 26, FINAL, fill_alpha=0.1)
        draw_pin(c, px + 50, py + 120, GREEN, mine=True)
        draw_pin(c, px + 118, py + 205, ORANGE, mine=True)
        draw_pin(c, px + 135, py + 245, FINAL, small_=True)
        draw_pin(c, px + 112, py + 140, BLUE)
        draw_wp_icon(c, px + 20, py + 175, 14, "parking")
        draw_mylocation(c, px + 85, py + 95)
        c.restoreState()
        # boutons
        c.setFillColor(colors.white); c.setStrokeColor(LINE)
        c.roundRect(px + 8, py + ph - 32, 24, 24, 6, stroke=1, fill=1)
        c.setFillColor(INK); c.setFont("Sym", 13); c.drawCentredString(px + 20, py + ph - 25, "☰")
        c.setFillColor(colors.white); c.roundRect(px + pw - 32, py + ph - 32, 24, 24, 6, stroke=1, fill=1)
        draw_locate(c, px + pw - 20, py + ph - 20, 8, ACCENT)
        c.setFillColor(colors.white); c.roundRect(px + pw - 32, py + ph - 64, 24, 24, 6, stroke=1, fill=1)
        c.setFillColor(ACCENT); c.setFont("UI-B", 13); c.drawCentredString(px + pw - 20, py + ph - 57, "?")
        # bouton relevé
        c.setFillColor(HexColor("#D8EAD3")); c.roundRect(px + 22, py + 12, pw - 44, 24, 9, stroke=0, fill=1)
        c.setFillColor(INK); c.setFont("UI-B", 8); c.drawCentredString(px + pw / 2, py + 21, "Relevé de coordonnées")
        # échelle + copyright
        c.setStrokeColor(INK); c.setLineWidth(1)
        c.line(px + 10, py + 50, px + 50, py + 50); c.line(px + 10, py + 48, px + 10, py + 52); c.line(px + 50, py + 48, px + 50, py + 52)
        c.setFont("UI", 5.5); c.drawString(px + 14, py + 53, "100 m")
        c.drawString(px + 4, py + 41, "© OpenStreetMap contributors")
        # repères
        marks = [
            (px + 43, py + ph - 20), (px + pw - 43, py + ph - 20), (px + pw - 43, py + ph - 52),
            (px + 24, py + 140), (px + 101, py + 84), (px + 62, py + 52), (px + pw - 12, py + 24),
        ]
        lx = px + pw + 40
        legends = [
            "Menu : listes, import / export, sauvegarde, cartes hors ligne, réglages",
            "Recentrer la carte sur ma position",
            "<b>Légende de la carte</b> : explique chaque symbole (voir chapitre 3)",
            "Une de mes caches et son cercle de 161 m (touche-la pour ouvrir sa fiche)",
            "Ma position GPS",
            "Échelle de la carte",
            "Relevé GPS sur place pour poser une cache ou un waypoint",
        ]
        for n, ((mx, my), text) in enumerate(zip(marks, legends), 1):
            ly = ph - 20 - (n - 1) * 38
            self.badge(mx, my, n)
            self.badge(lx, py + ly, n)
            para = Paragraph(text, cell)
            w, h = para.wrap(self.width - (lx + 14), 60)
            para.drawOn(c, lx + 14, py + ly + 5 - h)


# ---------------------------------------------------------------- Mise en page
class Doc(BaseDocTemplate):
    def afterFlowable(self, f):
        if isinstance(f, Paragraph) and f.style.name in ("h1", "h2"):
            lvl = 0 if f.style.name == "h1" else 1
            text = f.getPlainText()
            key = "k" + str(self.seq.nextf("toc"))
            self.canv.bookmarkPage(key)
            self.canv.addOutlineEntry(text, key, lvl, closed=lvl > 0)
            if lvl == 0 and text != "Sommaire":
                self.notify("TOCEntry", (lvl, text, self.page, key))


def on_page(c, d):
    c.saveState()
    c.setStrokeColor(LINE); c.setLineWidth(0.6)
    c.line(20 * mm, 15 * mm, A4[0] - 20 * mm, 15 * mm)
    c.setFont("UI", 8); c.setFillColor(MUTED)
    c.drawString(20 * mm, 10.5 * mm, "GeoPose — Manuel d'utilisation")
    c.drawRightString(A4[0] - 20 * mm, 10.5 * mm, str(d.page))
    c.restoreState()


def on_cover(c, d):
    W, H = A4
    c.saveState()
    c.setFillColor(HexColor("#1E4D2B")); c.rect(0, 0, W, H, stroke=0, fill=1)
    # motif de cercles de 161 m
    for (x, y, r, col) in [(140, 610, 95, GREEN), (330, 700, 75, ORANGE), (430, 520, 85, BLUE),
                           (240, 470, 60, FINAL), (90, 410, 55, ORANGE)]:
        c.setFillColor(col, alpha=0.18); c.setStrokeColor(col, alpha=0.7); c.setLineWidth(2)
        c.circle(x, y, r, stroke=1, fill=1)
    for (x, y, col) in [(140, 610, GREEN), (330, 700, ORANGE), (430, 520, BLUE)]:
        c.saveState(); c.translate(x, y); c.scale(2.2, 2.2); draw_pin(c, 0, 0, col, mine=True); c.restoreState()
    c.setFillColor(colors.white)
    c.setFont("UI-B", 46); c.drawString(60, 250, "GeoPose")
    c.setFont("UI", 20); c.drawString(60, 218, "Manuel d'utilisation")
    c.setFillColor(HexColor("#BFD8C3")); c.setFont("UI", 11)
    c.drawString(60, 186, "Concevoir, placer et vérifier ses géocaches sur Android")
    c.setFont("UI", 9); c.drawString(60, 60, "Édition de décembre 2026")
    c.restoreState()


def build():
    doc = Doc(OUT, pagesize=A4, leftMargin=20 * mm, rightMargin=20 * mm, topMargin=18 * mm, bottomMargin=22 * mm,
              title="GeoPose — Manuel d'utilisation", author="GeoPose", subject="Manuel d'utilisation")
    frame = Frame(doc.leftMargin, doc.bottomMargin, doc.width, doc.height, id="f")
    doc.addPageTemplates([PageTemplate("cover", [frame], onPage=on_cover),
                          PageTemplate("normal", [frame], onPage=on_page)])
    s = [NextPageTemplate("normal"), PageBreak()]

    # Sommaire
    toc = TableOfContents()
    toc.levelStyles = [
        ParagraphStyle("t0", fontName="UI-B", fontSize=12, leading=16, spaceBefore=10, textColor=INK),
        ParagraphStyle("t1", fontName="UI", fontSize=9, leading=11.5, leftIndent=14, textColor=MUTED),
    ]
    toc.dotsMinLevel = 0
    s += [P("Sommaire", ParagraphStyle("toch", parent=h1)), toc, PageBreak()]

    # 1. Présentation
    s += [P("1. Présentation", h1),
          P("GeoPose est un carnet de terrain pour <b>poseurs de géocaches</b>. L'application aide à choisir "
            "l'emplacement d'une cache, à relever ses coordonnées avec précision, à respecter la règle des "
            "161 mètres de geocaching.com et à préparer la fiche avant de la soumettre à la publication."),
          P("Ce que permet l'application :", h2)]
    s += bullets([
        "afficher sur une carte OpenStreetMap vos caches et celles des autres (importées depuis un fichier GPX) ;",
        "faire un <b>relevé GPS moyenné</b> pour obtenir des coordonnées fiables ;",
        "vérifier automatiquement la <b>distance de 161 m</b> avec tous les éléments physiques voisins ;",
        "gérer les multi-caches (étapes, emplacement final) et les waypoints (parking, début de sentier, point de référence) ;",
        "rédiger la fiche (type, taille, difficulté, terrain, description, indice) et joindre des photos de la cachette ;",
        "lancer une <b>vérification avant publication</b> ;",
        "retrouver une cache sur le terrain avec la <b>boussole</b> ;",
        "exporter en GPX ou en PDF, sauvegarder sur Google Drive, et travailler <b>hors ligne</b>.",
    ])
    s += [P("Premier lancement", h2),
          P("Au premier démarrage, l'application demande l'accès à votre <b>position</b>. Acceptez : il est "
            "indispensable pour le relevé GPS, la boussole et le bouton de recentrage. Si vous l'avez refusé, "
            "il sera redemandé dès que vous toucherez un bouton qui en a besoin."),
          box("Les données (caches, photos, réglages) sont stockées uniquement sur le téléphone. "
              "Pensez à faire des sauvegardes régulières (voir chapitre 10).", title="Bon à savoir")]

    # 2. Écran principal
    s += [PageBreak(), P("2. L'écran principal", h1),
          P("L'écran principal est la carte. Déplacez-la avec un doigt, zoomez en pinçant. Tout le reste "
            "s'ouvre depuis les boutons flottants ou en touchant un élément de la carte."),
          Spacer(1, 6), ScreenDiagram(), Spacer(1, 10)]
    s += [P("Gestes sur la carte", h2)]
    s += [table([
        ["Geste", "Effet"],
        ["Toucher une épingle", "Ouvre la fiche de la cache (ou du waypoint) en bas de l'écran."],
        ["Toucher la carte (ou appui long)", "Commence un « Nouveau point » à cet endroit (voir chapitre 4)."],
        ["Bouton Retour", "Annule le placement en cours, puis ferme la fiche ouverte, puis le menu."],
    ], [55 * mm, 115 * mm])]

    # 3. Légende
    s += [PageBreak(), P("3. Légende de la carte", h1),
          P("Ce chapitre décrit chaque symbole affiché sur la carte."),
          box("Sur le terrain, touchez le bouton <b>?</b> en haut à droite de la carte (sous le bouton de "
              "recentrage), ou <b>menu › Légende de la carte</b> : la même légende s'affiche dans l'application.",
              title="La légende est aussi dans l'appli")]
    s += [P("Couleur selon le type de cache", h2),
          P("La couleur d'une épingle et de son cercle indique toujours le type de la cache :"),
          Swatches()]
    s += [P("Épingles", h2),
          table([
              ["Symbole", "Signification"],
              [pin_icon(GREEN, mine=True), "<b>Ma cache</b> (créée dans l'appli, ou importée à mon ID propriétaire) : "
               "contour en <b>pointillés</b>, intérieur clair, couleur du type."],
              [pin_icon(BLUE), "<b>Cache d'un autre poseur</b>, importée d'un GPX : épingle <b>hachurée</b> à contour plein."],
              [pin_icon(GREEN, mine=True, alpha=0.43), "Ma cache <b>archivée</b> : épingle estompée."],
              [pin_icon(ARCHIVED), "Cache importée <b>archivée</b> : grise."],
              [pin_icon(ORANGE, small_=True), "<b>Étape</b> d'une multi-cache : petite épingle de la couleur du type."],
              [pin_icon(FINAL, small_=True), "<b>Emplacement final</b> d'une multi-cache : petite épingle rouge foncé."],
              [pin_icon(IMP_WP, small_=True), "Étape ou final d'une cache <b>importée</b> : petite épingle gris clair."],
          ], [22 * mm, 148 * mm])]
    s += [P("Waypoints non physiques", h2),
          P("Ces points aident le chercheur mais ne contiennent rien : ils <b>ne sont pas soumis</b> à la règle des 161 m. "
            "Ils s'affichent avec la même icône pour vos caches et pour les caches importées."),
          table([
              ["Symbole", "Signification"],
              [wp_icon("parking"), "<b>Parking</b> conseillé pour se garer."],
              [wp_icon("trailhead"), "<b>Début de sentier</b> : point de départ de la marche."],
              [wp_icon("reference"), "<b>Point de référence</b> : repère utile (panneau, arbre remarquable…)."],
          ], [22 * mm, 148 * mm])]
    s += [PageBreak(), P("Cercles de 161 m", h2),
          P("Autour de chaque élément physique, un cercle de 161 m de rayon matérialise la zone où "
            "aucune autre cache ne peut être posée. Les cercles peuvent être masqués dans les réglages ; "
            "celui de la cache ouverte reste toujours visible."),
          table([
              ["Symbole", "Signification"],
              [circle_icon(GREEN), "Cercle d'une de <b>mes caches</b> : contour plein, fin."],
              [circle_icon(BLUE, dashed=True), "Cercle d'une cache <b>importée</b> : contour en <b>pointillés</b>."],
              [circle_icon(GREEN, stroke=OWNED, width=2.2), "Ma cache <b>publiée</b> retrouvée dans un GPX (ID propriétaire) : contour <b>doré épais</b>."],
              [circle_icon(ORANGE, width=2.2), "Cache <b>actuellement ouverte</b> : contour épais."],
          ], [22 * mm, 148 * mm])]
    s += [P("Mode Maintenance", h2),
          P("En mode Maintenance, vos caches prennent la couleur de leur urgence : vert à jour, orange visite conseillée, "
            "rouge à entretenir (voir chapitre 9).")]
    s += [P("Autres symboles", h2),
          table([
              ["Symbole", "Signification"],
              [line_icon(ORANGE), "<b>Tracé en tirets</b> reliant les étapes et le final d'une multi-cache."],
              [Icon(lambda c, w, h: (draw_circle(c, w / 2, h / 2 - 2, 11, SELECTED, fill_alpha=0.2, width=1.6),
                                    draw_pin(c, w / 2, h / 2 - 2, SELECTED)), 34, 32),
               "<b>Point en cours de placement</b> : emplacement libre."],
              [Icon(lambda c, w, h: (draw_circle(c, w / 2, h / 2 - 2, 11, CONFLICT, fill_alpha=0.2, width=1.6),
                                    draw_pin(c, w / 2, h / 2 - 2, CONFLICT)), 34, 32),
               "Point en cours de placement <b>trop proche</b> d'un autre élément physique (moins de 161 m)."],
              [Icon(lambda c, w, h: draw_mylocation(c, w / 2, h / 2)), "<b>Ma position</b> actuelle."],
              [Icon(lambda c, w, h: draw_locate(c, w / 2, h / 2, 10, ACCENT)), "Bouton <b>recentrer</b> sur ma position (en haut à droite)."],
              [Icon(lambda c, w, h: (c.setFont("UI-B", 16), c.setFillColor(ACCENT), c.drawCentredString(w / 2, h / 2 - 6, "?"))),
               "Bouton <b>légende</b> : ouvre cette légende dans l'appli (en haut à droite)."],
              [Icon(lambda c, w, h: (c.setFont("Sym", 16), c.setFillColor(INK), c.drawCentredString(w / 2, h / 2 - 6, "☰"))),
               "Bouton <b>menu</b> (en haut à gauche)."],
              [Icon(lambda c, w, h: (c.setFont("Sym", 16), c.setFillColor(OWNED), c.drawCentredString(w / 2, h / 2 - 6, "★"))),
               "Dans la fiche : « Ma cache publiée sur geocaching.com »."],
          ], [22 * mm, 148 * mm])]
    s += [box("Si un symbole manque, vérifiez les filtres du menu : <i>Statuts affichés sur la carte</i>, "
              "<i>Afficher les cercles de 161 m</i> et <i>Afficher les caches importées</i>.", title="Astuce")]

    # 4. Poser une cache
    s += [PageBreak(), P("4. Poser une nouvelle cache", h1),
          P("Deux méthodes existent : le <b>relevé GPS sur place</b> (recommandé, coordonnées précises) ou "
            "le <b>choix sur la carte</b> (pratique pour préparer un projet depuis chez soi).")]
    s += [P("Méthode A — Relevé GPS sur place", h2)]
    s += steps([
        "Placez-vous exactement à l'emplacement de la cachette.",
        f"Touchez <b>Relevé de coordonnées</b> en bas de l'écran.",
        "Restez immobile : l'appli accumule les positions et calcule une moyenne pondérée par la précision. "
        "Elle affiche le nombre de relevés, la précision du dernier et la <b>précision moyenne estimée</b>.",
        "Attendez <b>au moins 20 relevés</b> (« Bonne moyenne, tu peux valider »), puis touchez <b>Utiliser ce point</b>.",
        "Dans la fenêtre <b>Que poser à cet endroit ?</b>, choisissez <b>Nouvelle cache</b> puis <b>Continuer</b>.",
        "Remplissez la fiche (voir ci-dessous) et touchez <b>Enregistrer</b>.",
    ])
    s += [box("Pour un bon relevé : ciel dégagé, téléphone tenu immobile, loin des murs et du feuillage dense. "
              "Une précision moyenne de 10 m ou mieux est considérée comme bonne par la vérification.", title="Conseil")]
    s += [P("Méthode B — Choisir sur la carte", h2)]
    s += steps([
        "Touchez la carte à l'endroit voulu : un panneau <b>Nouveau point</b> s'ouvre avec les coordonnées.",
        "Lisez le contrôle de distance : <font color='#2E6B3A'><b>Emplacement libre</b></font> (avec la cache la plus proche) "
        "ou <font color='#D32F2F'><b>Trop proche</b></font> (avec la liste des éléments en conflit).",
        "Touchez à nouveau la carte pour ajuster, ou <b>Relevé de coordonnées</b> pour remplacer par un relevé GPS.",
        "Touchez <b>Poser ici…</b> (en rouge « Poser quand même… » s'il y a conflit), puis suivez les étapes 5 et 6 ci-dessus.",
    ])
    s += [P("La fiche de la cache", h2),
          table([
              ["Champ", "Contenu"],
              ["Nom", "Nom de la cache. Par défaut « Cache N » : la vérification vous demandera un vrai nom."],
              ["Type", "Cache traditionnelle ou multi-cache (les autres types n'existent que pour les caches importées)."],
              ["Statut", "En projet, Posée, Publiée, À entretenir ou Archivée (voir chapitre 8)."],
              ["Taille", "Micro, Petit, Normal, Grand ou Autre."],
              ["Difficulté / Terrain", "De 1 à 5 par pas de 0,5."],
              ["Description", "Texte de la fiche."],
              ["Indice", "Aide pour trouver la cachette."],
              ["Code GC", "Code geocaching.com (GC suivi de lettres/chiffres), à saisir après publication."],
          ], [38 * mm, 132 * mm])]

    # 5. Fiche ouverte
    s += [PageBreak(), P("5. Consulter et modifier une cache", h1),
          P("Touchez une épingle pour ouvrir le panneau de la cache en bas de l'écran. Il présente le type, "
            "le statut, la taille, la difficulté et le terrain, la description (« Voir toute la description » "
            "si elle est longue), l'indice et un résumé de la vérification. Fermez-le avec ✕ ou le bouton Retour.")]
    s += [P("Liste des points", h2),
          P("Chaque point de la cache (cache principale, étapes, final, waypoints) est listé avec ses coordonnées. "
            "Touchez une ligne pour centrer la carte sur ce point.")]
    s += bullets([
        "<b>Déplacer</b> : touchez la carte au nouvel emplacement (ou faites un relevé GPS) puis <b>Valider</b>.",
        f"{S('✎')} : renommer le waypoint ou changer son type.",
        f"{S('✕')} : supprimer le waypoint.",
    ])
    s += [P("Boutons d'action", h2),
          table([
              ["Bouton", "Action"],
              ["Modifier", "Rouvre la fiche (nom, type, statut, taille, D/T, description, indice, code GC)."],
              ["Boussole", "Guide vers le point sélectionné (voir chapitre 7)."],
              ["Vérifier", "Lance la vérification avant publication (voir chapitre 6)."],
              ["GPX", "Partage la cache seule au format GPX."],
              ["geocaching.com", "Ouvre la page de la cache si le code GC est connu, sinon la carte geocaching.com centrée sur la cache."],
              ["Supprimer la cache", "Supprime définitivement la cache et tous ses points (confirmation demandée)."],
          ], [38 * mm, 132 * mm])]
    s += [P("Photos de la cachette", h2),
          P("Touchez <b>Photo</b> pour prendre un cliché ou <b>Galerie</b> pour en choisir jusqu'à 10. "
            "Touchez une vignette pour l'agrandir ou la supprimer. Les photos sont incluses dans les sauvegardes "
            "et, si vous le souhaitez, dans l'export PDF.")]
    s += [P("Ajouter des waypoints", h2),
          P("En bas du panneau, touchez <b>+ Parking</b>, <b>+ Début de sentier</b> ou <b>+ Point de référence</b>, "
            "puis placez le point sur la carte ou par relevé GPS, et touchez <b>Ajouter</b>. "
            "Vous pouvez aussi faire un relevé GPS depuis l'écran principal et choisir <b>Waypoint</b> dans "
            "« Que poser à cet endroit ? » : la liste propose vos caches de la plus proche à la plus éloignée.")]
    s += [P("Multi-caches", h2)]
    s += bullets([
        "Les boutons <b>+ Étape</b> et <b>+ Final</b> n'apparaissent que pour une multi-cache.",
        "La cache principale correspond à l'<b>Étape 1</b> ; les étapes suivantes sont numérotées automatiquement.",
        "Un seul emplacement final est possible ; il s'affiche en rouge foncé.",
        "Les étapes et le final sont reliés sur la carte par un tracé en tirets.",
        "Étapes et final sont des éléments physiques : la règle des 161 m s'applique, sauf entre les points d'une même cache.",
    ])
    s += [box("Les caches importées d'un GPX sont en <b>lecture seule</b> : on peut les consulter, ouvrir la boussole, "
              "partager le GPX ou ouvrir geocaching.com, mais pas les modifier. Leur indice est masqué : touchez-le "
              "pour l'afficher. Le bouton « Retirer de la carte » les supprime de l'appli.", title="Caches importées")]

    # 6. Vérification
    s += [PageBreak(), P("6. Règle des 161 m et vérification", h1),
          P("geocaching.com impose <b>0,1 mile (161 m)</b> entre deux éléments physiques de caches différentes : "
            "cache traditionnelle, étapes et final de multi-cache. Les parkings, débuts de sentier et points "
            "de référence ne comptent pas. GeoPose contrôle cette règle en continu, contre vos caches et contre "
            "toutes les caches importées : importez les caches de votre secteur pour un contrôle complet.")]
    s += [P("La vérification avant publication", h2),
          P("Touchez <b>Vérifier</b> (ou la ligne de résumé colorée) dans la fiche. Chaque point est marqué "
            "<font color='#2E6B3A'><b>OK</b></font>, <font color='#B07800'><b>à améliorer</b></font> ou "
            "<font color='#D32F2F'><b>bloquant</b></font>."),
          table([
              ["Contrôle", "Niveau en cas de problème"],
              ["Distance de 161 m avec tout autre élément physique", "Bloquant"],
              ["Multi-cache : emplacement final défini", "Bloquant"],
              ["Multi-cache : au moins une étape intermédiaire", "À améliorer"],
              ["Relevé GPS sur place pour chaque élément physique, précision ≤ 10 m", "À améliorer"],
              ["Vrai nom (pas « Cache N »)", "À améliorer"],
              ["Taille du contenant renseignée", "Bloquant"],
              ["Difficulté et terrain renseignés", "Bloquant"],
              ["Description renseignée", "Bloquant"],
              ["Indice renseigné", "À améliorer"],
              ["Au moins une photo de la cachette", "À améliorer"],
          ], [125 * mm, 45 * mm])]
    s += [Spacer(1, 6), P("Quand tout est prêt (« Prête pour la publication »), le bouton <b>Marquer publiée</b> passe le statut "
            "de la cache à « Publiée ».")]

    # 7. Boussole
    s += [P("7. Retrouver une cache avec la boussole", h1),
          P("Dans la fiche, sélectionnez le point voulu dans la liste, puis touchez <b>Boussole</b>. "
            "La fenêtre affiche les coordonnées, la <b>distance</b> en grand, une flèche qui pointe vers le point "
            "et un repère rouge indiquant le nord.")]
    s += bullets([
        "Tenez le téléphone à plat, loin d'objets métalliques.",
        "Quand la distance devient inférieure à la précision du GPS, l'appli indique de chercher autour de vous.",
        "Sans capteur de boussole, guidez-vous avec la distance.",
        "<b>Itinéraire</b> ouvre votre application de navigation habituelle vers le point.",
    ])

    # 8. Statuts
    s += [PageBreak(), P("8. Statuts d'une cache", h1),
          P("Le statut suit la vie de la cache et sert à filtrer la carte (menu › Réglages › <i>Statuts affichés sur la carte</i>). "
            "Une cache ouverte reste visible même si son statut est masqué."),
          table([
              ["Statut", "Usage"],
              ["En projet", "Idée ou repérage, rien n'est encore posé."],
              ["Posée", "Le contenant est en place (statut par défaut à la création)."],
              ["Publiée", "La cache est en ligne sur geocaching.com."],
              ["À entretenir", "Une visite de maintenance est nécessaire."],
              ["Archivée", "La cache est retirée ; elle apparaît estompée ou grise sur la carte."],
          ], [38 * mm, 132 * mm])]

    # 9. Maintenance
    s += [PageBreak(), P("9. Maintenance et logbooks", h1),
          P("Une fois vos caches posées, GeoPose devient votre carnet de maintenance : chaque visite est notée, "
            "la carte montre les caches à visiter en priorité et l'appli imprime les logbooks de remplacement. "
            "La maintenance concerne vos caches créées dans l'appli et vos caches publiées importées à votre ID propriétaire.")]
    s += [P("Noter une visite", h2)]
    s += steps([
        "Ouvrez la fiche de la cache et touchez <b>+ Visite</b> (rubrique <i>Maintenance</i>).",
        "Vérifiez la <b>date</b> (aujourd'hui par défaut) et cochez ce qui a été fait : contrôle, logbook remplacé, "
        "réparation, contenant remplacé, cache replacée, nettoyage.",
        "Indiquez l'<b>état du contenant</b> et du <b>logbook</b> trouvés en arrivant, ajoutez des notes et des photos.",
        "Touchez <b>Enregistrer</b>.",
    ])
    s += [P("Un problème constaté et non réglé pendant la visite (logbook plein non remplacé, contenant abîmé non réparé…) "
            "fait passer la cache <b>À entretenir</b>. Une visite qui règle le problème la remet <b>Publiée</b> "
            "(ou <b>Posée</b> sans code GC). Le bouton <b>Carnet</b> affiche l'historique ; touchez une visite pour la modifier "
            "ou la supprimer.")]
    s += [P("Mode Maintenance", h2),
          P("Activez-le dans le menu (rubrique <i>Maintenance</i>). La carte n'affiche plus que vos caches à suivre, "
            "colorées selon l'urgence ; un bandeau « Mode Maintenance » en haut permet d'en sortir."),
          table([
              ["Couleur", "Signification"],
              [pin_icon(HexColor("#2E7D32"), mine=True), "<b>À jour</b> : dernière visite (ou pose) il y a moins de 6 mois."],
              [pin_icon(HexColor("#F57C00"), mine=True), "<b>Visite conseillée</b> : plus de 6 mois sans visite."],
              [pin_icon(HexColor("#D32F2F"), mine=True), "<b>À entretenir</b> : problème signalé, statut « À entretenir » ou plus d'un an sans visite."],
          ], [22 * mm, 148 * mm]),
          P("Le bouton du bas <b>Tournée de maintenance</b> liste vos caches de la plus urgente à la plus récente : "
            "touchez-en une pour la retrouver sur la carte.")]
    s += [P("Logbooks papier", h2),
          P("Touchez <b>Logbook papier</b> dans la fiche d'une cache, <b>Imprimer des logbooks</b> dans le menu, "
            "ou <b>Logbooks</b> dans la tournée. <b>Cochez les caches</b> dont vous voulez refaire le logbook : celles dont "
            "la dernière visite signale un logbook plein, presque plein ou humide sont cochées d'office. "
            "Après une visite qui signale un logbook à remplacer, l'appli propose aussi de l'imprimer."),
          table([
              ["Format", "Usage"],
              ["Bande", "Bande à rouler pour micro, nano ou film. Préréglages Nano (12 mm), Micro / PETling (22 mm) et Film (30 mm), "
               "ou largeur, nombre de lignes et interligne au choix. Les bandes de toutes les caches sont regroupées sur les feuilles A4."],
              ["Livret", "Une feuille A4 = un livret de 8 pages : plier en 8, couper la ligne ✂ au centre, replier en carnet "
               "(la moitié du haut est imprimée à l'envers, c'est normal)."],
              ["Tableau A4", "Pages à colonnes N°, Date, Pseudo et Commentaire (facultatif), pour les grands contenants."],
          ], [30 * mm, 140 * mm]),
          P("Options : infos officielles en tête (« Géocache officielle », ne pas jeter), <b>QR code</b> vers la page de la "
            "cache (si le code GC est renseigné), texte en anglais, message aux trouveurs. Un aperçu de la première page "
            "s'affiche ; <b>Créer et partager</b> produit le PDF."),
          box("Imprimez à <b>100 % (taille réelle)</b>, sans « ajuster à la page », pour que les bandes gardent leur largeur.",
              title="Impression")]

    # 10. Menu
    s += [PageBreak(), P("10. Le menu", h1),
          P(f"Touchez {S('☰')} en haut à gauche pour ouvrir le menu. Tout en bas, <b>Légende de la carte</b> "
            "ouvre la légende des symboles (comme le bouton <b>?</b> de la carte).")]
    s += [P("Mes caches", h2),
          P("Liste de toutes les caches. Touchez-en une pour centrer la carte dessus et ouvrir sa fiche.")]
    s += [P("Importer un fichier GPX", h2),
          P("Importe des caches existantes (requête geocaching.com, export d'une autre application…). "
            "Les caches déjà présentes sont mises à jour, sans doublon. Elles servent au contrôle des 161 m. "
            "<b>Supprimer les caches importées</b> les efface toutes en conservant vos propres caches.")]
    s += [P("Exporter mes caches en GPX", h2),
          P("Partage toutes vos caches (hors importées) dans un fichier GPX, avec leurs waypoints.")]
    s += [P("Envoyer mes caches en PDF", h2),
          P("Cochez les caches à inclure, choisissez d'<b>inclure toutes les photos</b> ou non, puis "
            "<b>Créer et envoyer</b> : le PDF se partage par mail, WhatsApp, etc.")]
    s += [P("Maintenance", h2),
          P("Interrupteur <b>Mode Maintenance</b>, <b>Tournée de maintenance</b> et <b>Imprimer des logbooks</b> (voir chapitre 9).")]
    s += [P("Mon compte geocaching.com", h2),
          P("Saisissez votre pseudo ou votre ID de propriétaire. Vos caches publiées présentes dans un GPX importé "
            "sont alors reconnues : épingle en pointillés, cercle doré et mention ★ dans la fiche.")]
    s += [P("Sauvegarde", h2)]
    s += bullets([
        "<b>Sauvegarder</b> crée un fichier <i>geopose_sauvegarde_AAAA-MM-JJ.zip</i> contenant caches et photos. "
        "Choisissez « Drive » dans le sélecteur de fichiers pour l'envoyer sur Google Drive.",
        "<b>Restaurer une sauvegarde</b> : choisissez le fichier .zip. Attention, la restauration "
        "<b>remplace</b> toutes les caches et photos présentes dans l'appli (confirmation demandée).",
    ])
    s += [P("Carte hors ligne", h2),
          P("Téléchargez la carte de votre région (fichiers volumineux : préférez le Wi-Fi). Une fois "
            "installée, le fond « Carte hors ligne » est activé et fonctionne sans réseau. Depuis la même "
            "fenêtre, vous pouvez annuler un téléchargement ou supprimer une carte. Les zones déjà affichées "
            "en ligne restent aussi disponibles en cache.")]
    s += [P("Réglages", h2),
          table([
              ["Réglage", "Choix"],
              ["Fond de carte", "OpenStreetMap, OpenTopoMap (relief) ou Carte hors ligne (si une carte est installée)."],
              ["Format des coordonnées", "DDM N 48° 51.396' (par défaut, format geocaching) · DMS N 48° 51' 23.76\" · "
               "HDD N 48.856600° · DD 48.856600, 2.352200"],
              ["Statuts affichés", "Masque les caches selon leur statut."],
              ["Cercles de 161 m", "Affiche ou masque les cercles (celui de la cache ouverte reste visible)."],
              ["Caches importées", "Affiche ou masque toutes les caches importées."],
          ], [42 * mm, 128 * mm])]

    # 10. FAQ
    s += [PageBreak(), P("11. Questions fréquentes", h1)]
    faq = [
        ("« Position pas encore connue » quand je recentre ?",
         "Le GPS n'a pas encore de signal. Patientez quelques secondes à découvert et vérifiez que la localisation est activée."),
        ("Le relevé indique « GPS désactivé ou permission refusée ».",
         "Activez la localisation dans les paramètres Android et autorisez GeoPose à y accéder."),
        ("Je ne vois plus certaines caches.",
         "Vérifiez les filtres du menu : statuts affichés et « Afficher les caches importées »."),
        ("Pourquoi mon parking n'affiche pas d'alerte de distance ?",
         "Parkings, débuts de sentier et points de référence ne sont pas physiques : la règle des 161 m ne s'applique pas."),
        ("Je ne peux pas modifier une cache.",
         "C'est une cache importée, en lecture seule. Si c'est la vôtre, modifiez-la sur geocaching.com puis réimportez le GPX."),
        ("J'ai changé de téléphone.",
         "Faites une sauvegarde sur Google Drive depuis l'ancien, puis « Restaurer une sauvegarde » sur le nouveau."),
    ]
    for q, a in faq:
        s += [KeepTogether([P(f"<b>{q}</b>", ParagraphStyle("q", parent=body, spaceAfter=2)), P(a), Spacer(1, 3)])]
    s += [Spacer(1, 10), P("Cartes © contributeurs OpenStreetMap. Cartes hors ligne via mapsforge.org.", small)]

    doc.multiBuild(s)


build()
print("ok", OUT)
