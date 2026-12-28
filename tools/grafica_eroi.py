"""Genera Spider-Man, Doctor Strange e Hulk: modelli, texture, animazioni, icone ed effetti magici.

ATTENZIONE: rilanciandolo si sovrascrivono i file, comprese le modifiche fatte in Blockbench.
Uso: python tools/grafica_eroi.py   (richiede Pillow)
"""
import math
import random

from PIL import Image, ImageDraw, ImageFilter

from grafica import BLACK, GOLD, LEATHER, Model, limbs, save_image, shade, write_json
from grafica_mark import BLUE, CYAN, GREEN, INK, ORANGE, PALE, RED_LIGHT, STEEL, VIOLET, YELLOW, Pictogram, bolt, shield

WEB_RED = (190, 26, 34)
WEB_BLUE = (32, 56, 140)
WEB_LINE = (112, 12, 22)
EYE_WHITE = (238, 244, 248)

TUNIC = (38, 66, 104)
SASH = (74, 48, 34)
CLOAK = (158, 22, 34)
CLOAK_GOLD = (216, 160, 62)
HAIR = (34, 26, 24)
EMERALD = (70, 255, 140)

SKIN = (92, 158, 66)
SKIN_DARK = (54, 104, 40)
HULK_HAIR = (24, 30, 22)
SHORTS = (92, 58, 140)

DENSITY = 2


def outer_sides():
    """Il lato esterno di ogni arto: prima il destro, poi il sinistro, nell'ordine in cui limbs li costruisce."""
    return iter(("right", "left"))


# ---------------------------------------------------------------- Spider-Man

def is_red(color):
    return color[0] > color[2] + 30


def web(face, center_x, center_y, spokes=16, spacing=5.0, sag=1.4):
    """La ragnatela: raggi da un centro e fili che si incurvano fra un raggio e l'altro. Solo sulle parti rosse."""
    spacing *= 1.35
    for y in range(face.height * DENSITY):
        for x in range(face.width * DENSITY):
            dx, dy = x + 0.5 - center_x, y + 0.5 - center_y
            radius = math.hypot(dx, dy)
            turn = math.atan2(dy, dx) / (2 * math.pi) * spokes
            across = abs(turn - round(turn)) / spokes * 2 * math.pi * radius
            between = math.cos((turn - math.floor(turn)) * 2 * math.pi) * 0.5 + 0.5
            ring = (radius + sag * (1 - between) * min(1, radius / 8)) % spacing
            if is_red(face.color_at(x, y)) and (across < 0.45 and radius > 1.5 or ring < 0.8 and radius > 2.5):
                face.pixel(x, y, WEB_LINE)


def spider_emblem(face, center_x, top, scale=1.0, color=(18, 16, 22), long_legs=False):
    """Il ragno sul petto, a risoluzione piena."""
    for y in range(int(3 * scale)):
        for x in (-1, 0):
            face.pixel(center_x + x, top + y, color)
    for y in range(int(5 * scale)):
        half = 1 if y in (0, int(5 * scale) - 1) else 2
        for x in range(-half, half):
            face.pixel(center_x + x, top + int(3 * scale) + y, color)
    reach = 6 if long_legs else 4
    for side in (-1, 1):
        base = center_x + (1 if side > 0 else -2)
        for index, (rise, drop) in enumerate(((-3, -4), (-1, -3), (1, 3), (3, 6 if long_legs else 4))):
            for step in range(1, reach):
                bend = rise + (drop - rise) * max(0, step - 1) // max(1, reach - 2)
                face.pixel(base + side * step, top + 3 + bend + (1 if index > 1 else 0), color)


def spider_man():
    model = Model("spider_man", 21)

    head = model.bone("armorHead", [0, 24, 0])

    def eyes(faces):
        web(faces["front"], 8, 8, 16, 4.0)
        for name in ("right", "left"):
            web(faces[name], 16 if name == "right" else 0, 8, 16, 4.0)
        web(faces["back"], 8, 8, 16, 4.5)
        web(faces["top"], 8, 16, 16, 4.5)
        front = faces["front"]
        # Lenti a goccia con la montatura nera, inclinate verso il naso
        shape = ("..kkkk.", ".kwwwwk", "kwwwwwk", "kwwwwwk", ".kwwwk.", "..kkk..")
        for y, row in enumerate(shape):
            for x, key in enumerate(row):
                if key != ".":
                    color = (16, 16, 20) if key == "k" else shade(EYE_WHITE, -22 if y == 4 else 0)
                    front.pixel(0 + x, 5 + y, color)
                    front.pixel(15 - x, 5 + y, color)

    model.cube(head, [-4, 24, -4], [8, 8, 8], WEB_RED, inflate=0.42, style="weave", fine=eyes)
    model.cube(head, [-3, 32, -3], [6, 1, 6], WEB_RED, inflate=0.05, style="weave", fine=lambda faces: web(faces["top"], 6, 10, 14, 4.0))

    body = model.bone("armorBody", [0, 24, 0])

    def suit(faces):
        for name in ("front", "back"):
            face = faces[name]
            for row in range(12):
                # Il rosso scende stringendosi verso la cintura
                blue = 0 if row < 4 else min(2, (row - 2) // 2) if name == "front" else 3 if row < 10 else 2
                for column in range(8):
                    if column < blue or column >= 8 - blue:
                        face.set(column, row, shade(WEB_BLUE, 8 - row))
            face.rect(0, 10, 8, 2, WEB_RED)
        for name in ("right", "left"):
            faces[name].rect(0, 3, 4, 7, WEB_BLUE)

    def suit_web(faces):
        web(faces["front"], 8, 7, 14, 4.6)
        web(faces["back"], 8, 4, 14, 4.6)
        for name in ("right", "left", "top"):
            web(faces[name], 4, -6, 12, 4.2)
        spider_emblem(faces["front"], 8, 4, long_legs=True)
        spider_emblem(faces["back"], 8, 5, color=(18, 16, 22), long_legs=True)

    model.cube(body, [-4, 12, -2], [8, 12, 4], WEB_RED, inflate=0.3, style="weave", details=suit, fine=suit_web)

    sides = outer_sides()

    def arm(cube):
        outer = next(sides)

        def sleeve(faces):
            inner = "left" if outer == "right" else "right"
            faces[inner].rect(0, 2, 4, 5, WEB_BLUE)
            for name in ("front", "back"):
                near_body = 2 if inner == "left" and name == "front" or inner == "right" and name == "back" else 0
                faces[name].rect(near_body, 3, 2, 4, WEB_BLUE)

        def sleeve_web(faces):
            for name in ("front", "back", "right", "left"):
                web(faces[name], 4, -6, 12, 4.2)

        cube([-8, 17, -2], [4, 7, 4], WEB_RED, inflate=0.26, style="weave", details=sleeve, fine=sleeve_web)

        def glove(faces):
            inner = "left" if outer == "right" else "right"
            faces[inner].rect(0, 0, 4, 2, WEB_BLUE)

        def glove_web(faces):
            for name in ("front", "back", "right", "left", "bottom"):
                web(faces[name], 4, 18, 12, 4.2)

        cube([-8, 12, -2], [4, 6, 4], WEB_RED, inflate=0.24, style="weave", details=glove, fine=glove_web, lower=True)

        def nozzle(faces):
            faces["front"].rect(1, 0, 1, 1, CYAN)

        # Lo sparatele al polso
        cube([-7.5, 13.4, -2.6], [3, 1, 1], (70, 74, 86), inflate=0.08, details=nozzle, lower=True)
        cube([-8, 13.4, -2], [4, 1, 4], (52, 56, 68), inflate=0.34, lower=True)

    limbs(model, "armorRightArm", "armorLeftArm", [-5, 22, 0], arm, joint=("Elbow", 17.5), jet=("Palm", 11.6))

    def leg(cube):
        def trousers(faces):
            for name in ("front", "back"):
                faces[name].rect(0, 0, 4, 1, WEB_RED)

        cube([-4, 6, -2], [4, 6, 4], WEB_BLUE, inflate=0.24, style="weave", details=trousers)
        cube([-4, 0, -2], [4, 7, 4], WEB_BLUE, inflate=0.2, style="weave", lower=True)

    limbs(model, "armorRightLeg", "armorLeftLeg", [-2, 12, 0], leg, joint=("Knee", 6))

    def boot(cube):
        def boot_web(faces):
            for name in ("front", "back", "right", "left", "bottom"):
                web(faces[name], 4, -6, 12, 4.2)

        cube([-4, 0, -2], [4, 6, 4], WEB_RED, inflate=0.36, style="weave", fine=boot_web, lower=True)
        cube([-4, 0, -3.2], [4, 2, 1], WEB_RED, inflate=0.2, style="weave", fine=boot_web, lower=True)

    limbs(model, "armorRightBoot", "armorLeftBoot", [-2, 12, 0], boot, joint=("BootShin", 6), jet=("Boot", -0.6))
    model.save()
    return model


# ---------------------------------------------------------------- Doctor Strange

def doctor_strange():
    model = Model("doctor_strange", 22)

    head = model.bone("armorHead", [0, 24, 0])
    gray = (150, 148, 150)

    def hair(faces):
        for face in faces.values():
            for column in range(0, face.width):
                face.rect(column, 0, 1, face.height, shade(HAIR, (column * 7) % 5 * 5 - 8))

    def temples(faces):
        hair(faces)
        for name in ("right", "left", "front"):
            faces[name].rect(0, 1, faces[name].width, 2, gray)

    pale = (222, 176, 144)

    def visage(faces):
        front = faces["front"]
        front.rect(0, 0, 8, 2, shade(HAIR, 6))
        for name in ("right", "left", "back"):
            faces[name].rect(0, 0, 8, 3, HAIR)

    def features(faces):
        front = faces["front"]
        brown, dark = shade(HAIR, 14), shade(pale, -48)
        for side in (0, 1):
            def spot(x):
                return 15 - x if side else x
            for x in range(2, 7):
                front.pixel(spot(x), 6 if x > 3 else 7, brown)
            for x, color in ((3, (240, 240, 240)), (4, (86, 140, 160)), (5, (24, 40, 52)), (6, (240, 240, 240))):
                front.pixel(spot(x), 8, color)
                front.pixel(spot(x), 9, shade(color, -30) if x in (4, 5) else color)
            for x, y in ((3, 10), (6, 10), (2, 12), (3, 13)):
                front.pixel(spot(x), y, dark)
            # Baffi che scendono a incorniciare il pizzetto
            for x, y in ((7, 12), (6, 12), (5, 12), (4, 13), (7, 15), (6, 15), (5, 15), (7, 14)):
                front.pixel(spot(x), y, brown)
            front.pixel(spot(6), 13, (178, 108, 98))
            front.pixel(spot(7), 13, (178, 108, 98))
        for y in (9, 10):
            front.pixel(7, y, shade(pale, -26))
        front.pixel(8, 11, dark)

    model.cube(head, [-4, 24, -4], [8, 8, 8], pale, inflate=0.02, style="flesh", details=visage, fine=features)
    model.cube(head, [-4, 30, -4], [8, 2, 8], HAIR, inflate=0.5, style="weave", details=hair)
    model.cube(head, [-4, 25, 0], [8, 6, 4], HAIR, inflate=0.42, style="weave", details=hair)
    for x in (-4.45, 3.45):
        model.cube(head, [x, 27, -3], [1, 4, 4], HAIR, inflate=0.05, style="weave", details=temples)
    # Il ciuffo all'indietro
    model.cube(head, [-3, 32.2, -4.6], [6, 1, 6], HAIR, inflate=0.12, style="weave", details=hair)

    body = model.bone("armorBody", [0, 24, 0])

    def tunic(faces):
        front, back = faces["front"], faces["back"]
        for row in range(9):
            # La tunica si incrocia sul petto
            column = 1 + row // 2
            front.set(column, row, shade(TUNIC, 46))
            front.set(7 - column, row, shade(TUNIC, -26))
        for column in (1, 6):
            back.rect(column, 0, 1, 9, shade(TUNIC, -22))

    def stitches(faces):
        for name in ("front", "back"):
            for y in range(1, 17, 2):
                for x in (1, 14):
                    faces[name].pixel(x, y, shade(TUNIC, 60))

    model.cube(body, [-4, 12, -2], [8, 12, 4], TUNIC, inflate=0.34, style="weave", details=tunic, fine=stitches)

    def straps(faces):
        for name in ("front", "back", "right", "left"):
            faces[name].rect(0, 1, faces[name].width, 1, shade(SASH, -26))
        faces["front"].rect(3, 0, 2, 3, shade(GOLD, -30))
        faces["front"].set(3, 1, shade(SASH, -20))

    model.cube(body, [-4, 13, -2], [8, 3, 4], SASH, inflate=0.46, style="weave", details=straps)
    for x in (-3.4, 0.6, 2.2):
        model.cube(body, [x, 11.2, -2.7], [1, 2, 1], SASH, inflate=0.02, style="weave")

    # L'Occhio di Agamotto: palpebre d'oro attorno alla gemma del tempo
    def amulet(faces):
        front = faces["front"]
        front.rect(0, 0, 4, 3, GOLD)
        front.rect(1, 1, 2, 1, EMERALD, glow=True)

    def lids(faces):
        front = faces["front"]
        for x, y in ((0, 0), (1, 0), (0, 1), (7, 0), (6, 0), (7, 1), (0, 5), (1, 5), (0, 4), (7, 5), (6, 5), (7, 4)):
            front.pixel(x, y, shade(GOLD, -90))
        for x in range(2, 6):
            for y in (2, 3):
                front.pixel(x, y, EMERALD if x in (2, 5) else (220, 255, 232), glow=True)

    model.cube(body, [-2, 19, -3.1], [4, 3, 1], GOLD, inflate=0.05, details=amulet, fine=lids)
    for x in (-3.3, 2.3):
        model.cube(body, [x, 21.6, -2.75], [1, 2, 1], GOLD, inflate=-0.22)

    # Il Mantello della Levitazione: colletto alto, spalle, e il telo che si muove da solo
    def trim(faces):
        for name in ("front", "back"):
            faces[name].rect(0, 0, faces[name].width, 1, CLOAK_GOLD)

    def lattice(faces):
        for name in ("front", "back"):
            face = faces[name]
            for y in range(4, face.height * DENSITY - 4):
                for x in range(face.width * DENSITY):
                    if (x + y) % 10 == 0 or (x - y) % 10 == 0:
                        face.pixel(x, y, shade(CLOAK, -52 if name == "front" else -44))

    def edged(faces):
        for name in ("front", "back"):
            face = faces[name]
            face.rect(0, 0, 1, face.height, CLOAK_GOLD)
            face.rect(face.width - 1, 0, 1, face.height, CLOAK_GOLD)
            face.rect(0, face.height - 1, face.width, 1, CLOAK_GOLD)

    collar = model.bone("collar", [0, 24, 2], parent="armorBody")
    model.cube(collar, [-4, 23.6, 2.6], [8, 5, 1], CLOAK, inflate=0.12, style="weave", details=trim)
    for x in (-5.4, 4.4):
        model.cube(collar, [x, 23.6, -1.6], [1, 4, 5], CLOAK, inflate=0.1, style="weave", details=lambda faces: (
            faces["right"].rect(0, 0, 5, 1, CLOAK_GOLD), faces["left"].rect(0, 0, 5, 1, CLOAK_GOLD)))
    for x in (-5.2, 1.2):
        model.cube(body, [x, 22.4, -2.5], [4, 2, 6], CLOAK, inflate=0.16, style="weave", details=trim)
    for x in (-2.6, 1.6):
        model.cube(body, [x, 21.7, -3.05], [1, 1, 1], GOLD, inflate=0.18)

    cape = model.bone("cape", [0, 24, 2.8], parent="armorBody")
    model.cube(cape, [-5, 13, 2.9], [10, 11, 1], CLOAK, inflate=0.05, style="cloth", details=edged, fine=lattice)
    lower = model.bone("capeLower", [0, 13, 3.2], parent="cape")
    model.cube(lower, [-6, 2, 2.9], [12, 11, 1], CLOAK, inflate=0.04, style="cloth", details=edged, fine=lattice)

    def arm(cube):
        cube([-8, 17, -2], [4, 7, 4], TUNIC, inflate=0.3, style="weave")

        def wraps(faces):
            for name in ("front", "back", "right", "left"):
                for row in range(0, 4):
                    faces[name].rect(0, row, 4, 1, shade(SASH, 24 if row % 2 else -12))

        cube([-8, 12, -2], [4, 6, 4], (196, 150, 118), inflate=0.2, style="weave", lower=True)
        cube([-8, 14, -2], [4, 4, 4], SASH, inflate=0.36, style="weave", details=wraps, lower=True)

    limbs(model, "armorRightArm", "armorLeftArm", [-5, 22, 0], arm, joint=("Elbow", 17.5), jet=("Palm", 11.6))

    def leg(cube):
        cube([-4, 6, -2], [4, 6, 4], (34, 44, 66), inflate=0.28, style="weave")
        cube([-4, 0, -2], [4, 7, 4], (34, 44, 66), inflate=0.22, style="weave", lower=True)

        def skirt(faces):
            for face in faces.values():
                face.rect(0, face.height - 1, face.width, 1, shade(TUNIC, 40))

        # Le falde della tunica si aprono camminando
        cube([-4.2, 6.6, -2.4], [4, 6, 1], TUNIC, inflate=0.08, style="cloth", details=skirt)
        cube([-4.2, 6.6, 1.4], [4, 6, 1], TUNIC, inflate=0.08, style="cloth", details=skirt)

    limbs(model, "armorRightLeg", "armorLeftLeg", [-2, 12, 0], leg, joint=("Knee", 6))

    def boot(cube):
        def straps(faces):
            for name in ("front", "back", "right", "left"):
                for row in (0, 2, 4):
                    faces[name].rect(0, row, 4, 1, shade(LEATHER, -34))
            faces["front"].rect(1, 2, 1, 1, GOLD)

        cube([-4, 0, -2], [4, 6, 4], shade(LEATHER, -46), inflate=0.42, style="weave", details=straps, lower=True)
        cube([-4, 0, -3.3], [4, 2, 1], shade(LEATHER, -56), inflate=0.24, style="weave", lower=True)

    limbs(model, "armorRightBoot", "armorLeftBoot", [-2, 12, 0], boot, joint=("BootShin", 6), jet=("Boot", -0.6))
    model.save()
    return model


# ---------------------------------------------------------------- Hulk

def lines(face, color, *strokes):
    """Pieghe e solchi a risoluzione piena: ogni tratto è una spezzata."""
    for stroke in strokes:
        for (x0, y0), (x1, y1) in zip(stroke, stroke[1:]):
            steps = max(abs(x1 - x0), abs(y1 - y0), 1)
            for step in range(steps + 1):
                face.pixel(round(x0 + (x1 - x0) * step / steps), round(y0 + (y1 - y0) * step / steps), color)


def hulk():
    model = Model("hulk", 23)
    head = model.bone("armorHead", [0, 24, 0])

    def face_details(faces):
        front = faces["front"]
        front.rect(0, 0, 8, 2, HULK_HAIR)
        for x in (0, 7):
            front.set(x, 2, HULK_HAIR)
        for name in ("right", "left", "back"):
            faces[name].rect(0, 0, 8, 3, HULK_HAIR)
        faces["back"].rect(0, 3, 8, 3, HULK_HAIR)
        faces["right"].rect(4, 3, 4, 2, HULK_HAIR)
        faces["left"].rect(0, 3, 4, 2, HULK_HAIR)
        faces["top"].rect(0, 0, 8, 8, HULK_HAIR)

    def features(faces):
        front = faces["front"]
        dark, black = shade(SKIN, -66), (22, 34, 18)
        # Occhi piccoli sotto l'arcata, naso schiacciato, denti digrignati
        for side in (0, 1):
            def spot(x):
                return 15 - x if side else x
            for x in range(3, 7):
                front.pixel(spot(x), 8, black)
            for x, color in ((3, (226, 238, 214)), (4, (120, 255, 90)), (5, (20, 60, 16)), (6, (226, 238, 214))):
                front.pixel(spot(x), 9, color)
            for x, y in ((2, 9), (2, 10), (3, 10), (6, 11), (4, 12), (3, 13)):
                front.pixel(spot(x), y, dark)
        for x in (6, 9):
            front.pixel(x, 11, black)
        lines(front, black, [(4, 13), (11, 13)], [(4, 15), (11, 15)])
        for x in range(4, 12):
            front.pixel(x, 14, (228, 226, 200) if x % 2 else (190, 188, 160))
        front.pixel(3, 14, black)
        front.pixel(12, 14, black)
        for name in ("right", "left"):
            lines(faces[name], dark, [(7, 8), (8, 10), (7, 12)])

    model.cube(head, [-4, 24, -4.4], [8, 8, 8], SKIN, inflate=0.1, style="flesh", details=face_details, fine=features)
    # Arcata sopraccigliare e mascella sporgono dal cubo della testa
    model.cube(head, [-3.5, 27.9, -5.1], [7, 1, 1], shade(SKIN, -16), inflate=0.14, style="flesh")
    model.cube(head, [-0.5, 26.2, -5.0], [1, 2, 1], SKIN, inflate=0.1, style="flesh")
    model.cube(head, [-3.5, 23.4, -4.7], [7, 1, 6], shade(SKIN, -12), inflate=0.12, style="flesh")
    model.cube(head, [-4, 31, -4.6], [8, 2, 8], HULK_HAIR, inflate=0.22, style="weave")
    model.cube(head, [-3, 30.6, -5.3], [5, 2, 1], HULK_HAIR, inflate=0.06, style="weave")

    body = model.bone("armorBody", [0, 24, 0])
    dark = shade(SKIN, -58)
    light = shade(SKIN, 34)

    def pectorals(faces):
        front, back = faces["front"], faces["back"]
        lines(front, dark, [(10, 0), (10, 9)], [(1, 9), (4, 11), (9, 10)], [(11, 10), (15, 11), (18, 9)])
        lines(front, light, [(3, 2), (8, 3)], [(12, 3), (17, 2)])
        for x, y in ((5, 8), (14, 8)):
            front.pixel(x, y, shade(SKIN, -80))
        lines(back, dark, [(10, 0), (10, 11)], [(3, 2), (6, 6), (4, 10)], [(16, 2), (13, 6), (15, 10)])
        lines(front, shade(SKIN, 46), [(2, 5), (3, 4), (5, 5)])

    model.cube(body, [-5, 18, -3], [10, 6, 6], SKIN, inflate=0.3, style="flesh", fine=pectorals)

    def abdomen(faces):
        front, back = faces["front"], faces["back"]
        lines(front, dark, [(8, 0), (8, 13)], *[[(3, y), (12, y)] for y in (4, 8, 12)], [(1, 1), (2, 6), (1, 11)], [(14, 1), (13, 6), (14, 11)])
        for x in (4, 10):
            for y in (1, 5, 9):
                lines(front, light, [(x, y), (x + 2, y)])
        lines(back, dark, [(8, 0), (8, 13)])

    model.cube(body, [-4, 12, -2.2], [8, 7, 5], SKIN, inflate=0.2, style="flesh", fine=abdomen)
    # Trapezi e dorsali
    model.cube(body, [-3, 23.6, -1.6], [6, 1, 4], SKIN, inflate=0.42, style="flesh")
    for x in (-5.8, 4.8):
        model.cube(body, [x, 16, -1.5], [1, 5, 5], shade(SKIN, -10), inflate=0.16, style="flesh")

    def arm(cube):
        def deltoid(faces):
            for name in ("front", "back", "right", "left"):
                lines(faces[name], dark, [(1, 7), (4, 9), (8, 7)])
                lines(faces[name], light, [(3, 2), (6, 2)])

        cube([-9.6, 20.4, -2.6], [5, 5, 5], SKIN, inflate=0.42, style="flesh", fine=deltoid)

        def biceps(faces):
            lines(faces["front"], light, [(3, 2), (6, 2), (7, 4)])
            lines(faces["front"], dark, [(2, 7), (5, 8), (8, 7)])
            lines(faces["right"], shade(SKIN, 40), [(2, 1), (3, 4), (2, 7), (4, 9)])
            lines(faces["left"], shade(SKIN, 40), [(6, 1), (5, 4), (6, 7), (4, 9)])

        cube([-9.2, 16.6, -2.4], [5, 5, 5], SKIN, inflate=0.2, style="flesh", fine=biceps)

        def forearm(faces):
            for name in ("front", "back", "right", "left"):
                lines(faces[name], dark, [(2, 1), (3, 5), (2, 8)])
                lines(faces[name], shade(SKIN, 40), [(6, 1), (5, 3), (7, 6)])

        cube([-9.4, 13, -2.6], [5, 5, 5], SKIN, inflate=0.34, style="flesh", fine=forearm, lower=True)

        def fist(faces):
            for name in ("front", "right", "left", "back"):
                for x in (2, 5, 8):
                    lines(faces[name], dark, [(x, 3), (x, 6)])

        cube([-9.2, 9.6, -2.6], [5, 4, 5], shade(SKIN, -8), inflate=0.22, style="flesh", fine=fist, lower=True)

    limbs(model, "armorRightArm", "armorLeftArm", [-5, 22, 0], arm, joint=("Elbow", 17.5), jet=("Palm", 9.6))

    def leg(cube):
        def shorts(faces):
            for name in ("front", "back", "right", "left"):
                face = faces[name]
                # L'orlo strappato lascia vedere la pelle
                for column, length in enumerate((2, 1, 2, 0, 1)[:face.width]):
                    face.rect(column, face.height - length, 1, length, shade(SKIN, -14))
                face.rect(0, 0, face.width, 1, shade(SHORTS, -36))

        def seams(faces):
            for name in ("front", "back"):
                lines(faces[name], shade(SHORTS, -46), [(2, 3), (3, 8)], [(7, 2), (6, 6)])
                lines(faces[name], shade(SHORTS, 30), [(5, 3), (5, 9)])

        cube([-4.3, 4.6, -2.4], [4, 8, 5], SHORTS, inflate=0.32, style="weave", details=shorts, fine=seams)

        def calf(faces):
            lines(faces["front"], dark, [(2, 1), (4, 3), (6, 1)], [(3, 6), (4, 11)])
            lines(faces["back"], dark, [(4, 1), (4, 8)], [(1, 7), (3, 9)])

        cube([-4.2, 0, -2.2], [4, 7, 4], SKIN, inflate=0.34, style="flesh", fine=calf, lower=True)

    limbs(model, "armorRightLeg", "armorLeftLeg", [-2, 12, 0], leg, joint=("Knee", 6))

    def boot(cube):
        def toes(faces):
            for x in (1, 3, 5, 7):
                lines(faces["front"], dark, [(x, 0), (x, 3)])
                lines(faces["top"], dark, [(x, 1), (x, 4)])

        cube([-4.2, 0, -2.2], [4, 3, 4], shade(SKIN, -6), inflate=0.44, style="flesh", lower=True)
        cube([-4.2, 0, -4.4], [4, 2, 3], shade(SKIN, -6), inflate=0.36, style="flesh", fine=toes, lower=True)

    limbs(model, "armorRightBoot", "armorLeftBoot", [-2, 12, 0], boot, joint=("BootShin", 6), jet=("Boot", -0.6))
    model.save()
    return model


# ---------------------------------------------------------------- Animazioni

def animations():
    def animation(length, bones):
        return {"loop": True, "animation_length": length, "bones": bones}

    def save(name, idle, move, fly):
        write_json(f"animations/item/armor/{name}.animation.json", {
            "format_version": "1.8.0",
            "animations": {"suit.idle": idle, "suit.move": move, "suit.fly": fly},
        })

    still = animation(1.0, {})
    save("spider_man", still, still, still)
    save("hulk", still, still, still)

    def sway(length, low, high, lower_low, lower_high, twist):
        """Il telo in due parti: quella bassa segue in ritardo, come se il Mantello avesse vita propria."""
        def track(first, second, delay, side):
            return {"rotation": {
                "0.0": {"vector": [first, 0, -side]},
                str(round(length * (0.25 + delay), 3)): {"vector": [(first + second) / 2 + 2, 0, 0]},
                str(round(length * (0.5 + delay), 3)): {"vector": [second, 0, side]},
                str(length): {"vector": [first, 0, -side]},
            }}
        return {"cape": track(low, high, 0.0, twist), "capeLower": track(lower_low, lower_high, 0.15, twist * 1.6)}

    save("doctor_strange",
         animation(4.0, sway(4.0, 5, 9, 2, 8, 1.5)),
         animation(1.0, sway(1.0, 24, 34, 6, 18, 2.5)),
         animation(1.6, sway(1.6, 30, 46, -14, 24, 4.0)))


# ---------------------------------------------------------------- Icone dei costumi

PIECES = {
    "helmet": (("armorHead",), 24, 34),
    "chestplate": (("armorBody", "collar", "armorRightArm", "armorLeftArm", "rightElbow", "leftElbow"), 11, 26),
    "leggings": (("armorRightLeg", "armorLeftLeg", "rightKnee", "leftKnee"), 0, 13),
    "boots": (("armorRightBoot", "armorLeftBoot", "rightBootShin", "leftBootShin"), 0, 7),
}


def outlined(image, color=(16, 14, 20)):
    """Un contorno scuro di un pixel, come nelle icone di Minecraft."""
    result = image.copy()
    for y in range(image.height):
        for x in range(image.width):
            if image.getpixel((x, y))[3]:
                continue
            near = any(0 <= x + dx < image.width and 0 <= y + dy < image.height and image.getpixel((x + dx, y + dy))[3]
                       for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if near:
                result.putpixel((x, y), (*color, 255))
    return result


def costume_icons(model):
    """Le icone sono il costume stesso visto di fronte: così restano sempre uguali al modello."""
    for piece, (bones, _, _) in PIECES.items():
        cubes = [cube for bone in model.bones if bone["name"] in bones for cube in bone["cubes"]]
        cubes.sort(key=lambda cube: -(cube["origin"][2] - cube.get("inflate", 0)))
        left = min(cube["origin"][0] for cube in cubes)
        right = max(cube["origin"][0] + cube["size"][0] for cube in cubes)
        bottom = min(cube["origin"][1] for cube in cubes)
        top = max(cube["origin"][1] + cube["size"][1] for cube in cubes)
        scale = min(28 / (right - left), 28 / (top - bottom), 3.0)
        icon = Image.new("RGBA", (32, 32))
        shift_x = (32 - (right - left) * scale) / 2
        shift_y = (32 - (top - bottom) * scale) / 2
        for cube in cubes:
            width, height, depth = cube["size"]
            u, v = cube["uv"]
            face = model.texture.image.crop(((u + depth) * DENSITY, (v + depth) * DENSITY,
                                             (u + depth + width) * DENSITY, (v + depth + height) * DENSITY))
            x0 = round(shift_x + (cube["origin"][0] - left) * scale)
            x1 = round(shift_x + (cube["origin"][0] + width - left) * scale)
            y0 = round(shift_y + (top - cube["origin"][1] - height) * scale)
            y1 = round(shift_y + (top - cube["origin"][1]) * scale)
            if x1 > x0 and y1 > y0:
                icon.paste(face.resize((x1 - x0, y1 - y0), Image.NEAREST), (x0, y0))
        name = f"{model.name}_{piece}"
        save_image(outlined(icon), f"textures/item/{name}.png")
        generated(name)


def generated(name):
    write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"legacyheroes:item/{name}"}})


def item(name):
    def register(function):
        picture = Pictogram()
        function(picture)
        small = picture.image.resize((32, 32), Image.BOX)
        pixels = small.load()
        for y in range(32):
            for x in range(32):
                red, green, blue, alpha = pixels[x, y]
                pixels[x, y] = (red, green, blue, 255) if alpha > 110 else (0, 0, 0, 0)
        save_image(outlined(small), f"textures/item/{name}.png")
        generated(name)
    return register


def item_icons():
    @item("web_shooter")
    def _(p):
        p.poly((58, 62, 74), (3, 7), (17, 7), (17, 14), (3, 14))
        p.poly((84, 90, 104), (3, 7), (17, 7), (17, 8.6), (3, 8.6))
        p.poly(WEB_RED, (6, 5.4), (14, 5.4), (14, 12), (6, 12))
        p.poly(shade(WEB_RED, 40), (6, 5.4), (14, 5.4), (14, 6.6), (6, 6.6))
        for x in (7.4, 9.4, 11.4):
            p.line((210, 224, 236), 1.1, (x, 8), (x, 11))
        p.disc(STEEL, 10, 3.9, 1.7)
        p.disc((30, 34, 42), 10, 3.6, 0.9)
        p.line((244, 248, 252), 0.8, (10, 3), (12, 1), (15, 0.6))
        p.line((40, 44, 54), 1.6, (4, 14.6), (7, 17.6), (13, 17.6), (16, 14.6))
        p.disc(YELLOW, 10, 15.4, 1.1)

    @item("sling_ring")
    def _(p):
        brass, dark = (214, 164, 72), (132, 88, 32)
        for x in (6.4, 13.6):
            p.ring(dark, x, 13, 5, 2.6)
            p.ring(brass, x, 12.6, 4.8, 1.9)
        p.poly(dark, (2, 4), (18, 4), (18, 8.6), (2, 8.6))
        p.poly(brass, (2, 3.4), (18, 3.4), (18, 7.6), (2, 7.6))
        p.poly(shade(brass, 36), (2, 3.4), (18, 3.4), (18, 4.4), (2, 4.4))
        for x in (5, 8.3, 11.6, 15):
            p.line(dark, 0.8, (x, 4.8), (x, 7))

    @item("eye_of_agamotto")
    def _(p):
        brass, dark = (222, 172, 78), (128, 84, 30)
        p.arc((150, 112, 60), 10, 2, 8, 0, 180, 1.0)
        p.poly(dark, (0.6, 11.6), (5, 6.4), (10, 4.8), (15, 6.4), (19.4, 11.6), (15, 17), (10, 18.8), (5, 17))
        p.poly(brass, (2, 11.4), (5.6, 7.4), (10, 6), (14.4, 7.4), (18, 11.4), (14.4, 15.8), (10, 17.4), (5.6, 15.8))
        p.poly((26, 62, 40), (4.6, 11.5), (10, 7.8), (15.4, 11.5), (10, 15.2))
        p.disc((40, 190, 96), 10, 11.5, 3)
        p.disc(EMERALD, 10, 11.5, 2.2)
        p.disc((226, 255, 236), 9.4, 10.9, 1)

    @item("gamma_serum")
    def _(p):
        p.line((190, 204, 214), 1, (2.5, 17.5), (6, 14))
        p.line((118, 128, 142), 6.4, (6.4, 13.6), (14.4, 5.6))
        p.line((52, 200, 60), 4.6, (7, 13), (13, 7))
        p.line((150, 255, 120), 1.5, (7.2, 11.4), (12, 6.6))
        p.line((86, 94, 108), 2, (14, 6), (17, 3))
        p.line((60, 66, 78), 2.4, (15, 1.4), (18.6, 5))
        for x, y in ((9, 12.4), (11.4, 9.2)):
            p.disc((214, 255, 190), x, y, 0.7)
        p.disc(YELLOW, 14, 14.6, 3.6)
        p.disc(INK, 14, 14.6, 0.9)
        for angle in (90, 210, 330):
            p.arc(INK, 14, 14.6, 2.7, angle - 28, angle + 28, 1.5)


# ---------------------------------------------------------------- Icone dei poteri

def mandala_mark(p, x, y, radius, color=ORANGE, light=YELLOW):
    p.ring(color, x, y, radius, 1.1)
    corners = [(x + radius * 0.86 * math.cos(math.radians(a)), y + radius * 0.86 * math.sin(math.radians(a))) for a in range(-90, 270, 90)]
    p.line(light, 0.8, *corners, corners[0])
    turned = [(x + radius * 0.86 * math.cos(math.radians(a)), y + radius * 0.86 * math.sin(math.radians(a))) for a in range(-45, 315, 90)]
    p.line(color, 0.8, *turned, turned[0])
    p.disc(light, x, y, radius * 0.2)


def fist(p, x, y, size, color):
    p.poly(color, (x, y), (x + 8 * size, y), (x + 9 * size, y + 3 * size), (x + 9 * size, y + 7 * size), (x + size, y + 8 * size), (x - size, y + 5 * size))
    for row in (2.2, 4.2, 6.2):
        p.line(shade(color, -70), 0.8 * size, (x + 5 * size, y + row * size), (x + 9 * size, y + row * size))
    p.line(shade(color, 40), 0.9 * size, (x + size, y + 0.7 * size), (x + 7.6 * size, y + 0.7 * size))


def ability_icons():
    web = (236, 242, 248)
    skin = (104, 190, 74)

    def art(name):
        def register(function):
            p = Pictogram()
            function(p)
            p.save(name)
        return register

    @art("heavy_repulsor")
    def _(p):
        p.disc(BLUE, 8, 10, 8)
        p.disc(CYAN, 8, 10, 6)
        p.disc(PALE, 8, 10, 3.4)
        for angle in (-40, -20, 0, 20, 40):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(PALE, 1.6, (8 + x * 8.6, 10 + y * 8.6), (8 + x * 12, 10 + y * 12))

    @art("power_punch")
    def _(p):
        fist(p, 7, 5, 1.1, (196, 40, 40))
        p.disc(CYAN, 7, 9.5, 1.8)
        for y in (5, 9.6, 14):
            p.line(PALE, 1.4, (0.5, y), (4, y))

    @art("eject")
    def _(p):
        p.poly((170, 28, 30), (1, 4), (4, 2), (8, 2), (11, 4), (9.6, 9), (9, 18), (3, 18), (2.4, 9))
        p.disc(CYAN, 6, 6.6, 1.8)
        p.disc(PALE, 14, 5.6, 2.4)
        p.poly(PALE, (12, 8.6), (16, 8.6), (16.6, 13), (15.4, 18), (12.6, 18), (11.4, 13))
        p.line(YELLOW, 1.4, (16.4, 3), (19.4, 6), (16.4, 9))

    @art("orders")
    def _(p):
        p.poly((170, 28, 30), (6, 3), (14, 3), (14, 9), (10, 12), (6, 9))
        p.poly((222, 168, 58), (7.2, 4.2), (12.8, 4.2), (12.2, 8.4), (10, 10.4), (7.8, 8.4))
        for x in (8, 11):
            p.line(PALE, 0.9, (x, 6.4), (x + 1.2, 6.4))
        for x, y in ((3, 16), (10, 17), (17, 16)):
            p.disc(CYAN, x, y, 1.7)
        p.arc(CYAN, 10, 6, 9, 20, 160, 1)

    @art("lightning_bolt")
    def _(p):
        p.line(BLUE, 3.4, (1, 16), (7, 11), (8.4, 13), (19, 3))
        p.line(PALE, 1.5, (1, 16), (7, 11), (8.4, 13), (19, 3))
        p.line(CYAN, 1, (7, 11), (9, 5))
        p.line(CYAN, 1, (12, 9.6), (17, 13))

    # Spider-Man
    @art("web_shot")
    def _(p):
        p.line(web, 1.4, (1, 18), (11, 8))
        for angle in range(0, 360, 45):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(web, 0.9, (13, 6.6), (13 + x * 6.4, 6.6 + y * 6.4))
        for radius in (2.4, 4.6):
            points = [(13 + radius * math.cos(math.radians(a)), 6.6 + radius * math.sin(math.radians(a))) for a in range(0, 361, 45)]
            p.line(web, 0.9, *points)

    @art("web_yank")
    def _(p):
        for y in (5, 15):
            p.line(web, 1.2, (1, 10), (10, y), (19, 10))
        p.line(web, 1.2, (1, 10), (19, 10))
        p.poly(RED_LIGHT, (0.5, 10), (6, 5.6), (6, 14.4))
        p.disc((40, 44, 54), 16.4, 10, 2.8)

    @art("web_swing")
    def _(p):
        p.line(web, 1.2, (18, 0), (8, 11))
        p.arc((120, 160, 230), 18, 0, 17, 92, 160, 1)
        p.disc(RED_LIGHT, 7, 10, 2.3)
        p.line(RED_LIGHT, 2.6, (6.4, 12), (4.4, 15.4))
        p.line(BLUE, 2, (4.4, 15.4), (1.4, 16.4))
        p.line(BLUE, 2, (4.4, 15.4), (4, 19))

    @art("web_zip")
    def _(p):
        p.line(web, 1.2, (4, 14), (19, 2))
        p.line(web, 1, (4, 17), (19, 2))
        p.disc(RED_LIGHT, 5, 14.6, 2.6)
        for y in (17, 19):
            p.line(PALE, 0.9, (6, y), (12, y - 5))
        p.poly((130, 140, 156), (17, 0), (20, 0), (20, 8), (17, 5))

    @art("web_bomb")
    def _(p):
        for angle in range(0, 360, 30):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(web, 0.8, (10, 10), (10 + x * 9.6, 10 + y * 9.6))
        for radius in (6, 9):
            p.line(web, 0.8, *[(10 + radius * math.cos(math.radians(a)), 10 + radius * math.sin(math.radians(a))) for a in range(0, 361, 30)])
        p.disc((44, 48, 60), 10, 10, 3.6)
        p.disc(RED_LIGHT, 10, 10, 1.6)

    @art("spider_sense")
    def _(p):
        p.disc(WEB_RED, 10, 13, 5.6)
        p.poly(web, (5.6, 11), (9.2, 13.4), (6.4, 15))
        p.poly(web, (14.4, 11), (10.8, 13.4), (13.6, 15))
        for angle in (200, 235, 270, 305, 340):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(YELLOW, 1.1, (10 + x * 7, 12 + y * 7), (10 + x * 8.8 + y, 12 + y * 8.8), (10 + x * 11, 12 + y * 11))

    @art("web_combo")
    def _(p):
        points = ((2, 17), (6, 5), (11, 14), (15, 4), (18, 15))
        p.line(web, 1.1, *points)
        for x, y in points[1:]:
            for angle in (45, 135):
                dx, dy = 2.6 * math.cos(math.radians(angle)), 2.6 * math.sin(math.radians(angle))
                p.line(RED_LIGHT, 1.3, (x - dx, y - dy), (x + dx, y + dy))
        p.disc(BLUE, 2, 17, 1.9)

    # Doctor Strange
    @art("eldritch_bolt")
    def _(p):
        mandala_mark(p, 7, 12, 6)
        p.line(YELLOW, 2, (9, 10), (19, 2))
        p.line(PALE, 0.8, (9, 10), (19, 2))

    @art("eldritch_blast")
    def _(p):
        for x, radius in ((4, 3.4), (9, 5.4), (15, 8)):
            p.draw.ellipse([(x - radius * 0.42) * 4, (10 - radius) * 4, (x + radius * 0.42) * 4, (10 + radius) * 4], outline=ORANGE, width=5)
        p.line(YELLOW, 2.2, (0, 10), (20, 10))
        p.line(PALE, 0.9, (0, 10), (20, 10))

    art("seraphim_shield")(lambda p: mandala_mark(p, 10, 10, 9.4))

    @art("cyttorak")
    def _(p):
        p.disc((60, 66, 80), 10, 6, 3)
        p.poly((60, 66, 80), (7, 9), (13, 9), (14, 19), (6, 19))
        for y in (9.4, 12.6, 15.8):
            p.line((224, 32, 48), 2, (3, y + 1), (8, y - 0.6), (13, y + 1), (17, y - 0.4))
            p.line((255, 128, 128), 0.6, (3, y + 0.7), (8, y - 0.9), (13, y + 0.7), (17, y - 0.7))

    @art("ikonn")
    def _(p):
        for x, y, color in ((3, 8, (170, 92, 30)), (17, 8, (170, 92, 30)), (6.4, 6.4, ORANGE), (13.6, 6.4, ORANGE), (10, 5, YELLOW)):
            p.disc(color, x, y, 2)
            p.poly(color, (x - 2.2, y + 2.6), (x + 2.2, y + 2.6), (x + 1.8, y + 10), (x - 1.8, y + 10))

    @art("portal")
    def _(p):
        p.disc((36, 70, 128), 10, 10, 7)
        p.poly((70, 130, 90), (3.6, 13), (8, 8.4), (11, 11.4), (14, 9), (16.4, 13), (13, 16.6), (7, 16.6))
        p.ring(ORANGE, 10, 10, 8.6, 1.8)
        p.ring(YELLOW, 10, 10, 7.8, 0.7)
        for angle in range(10, 360, 40):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(YELLOW, 1, (10 + x * 8.4, 10 + y * 8.4), (10 + x * 9.6 - y * 1.8, 10 + y * 9.6 + x * 1.8))

    @art("time_stone")
    def _(p):
        p.ring((40, 170, 90), 10, 10, 9.4, 1)
        for angle in range(0, 360, 30):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line((90, 240, 140), 0.9, (10 + x * 7, 10 + y * 7), (10 + x * 8.6, 10 + y * 8.6))
        p.poly((40, 190, 96), (10, 4), (15, 10), (10, 16), (5, 10))
        p.poly((160, 255, 196), (10, 5.6), (12.6, 9.4), (10, 10.6), (7.4, 9.4))

    # Hulk
    art("hulk_punch")(lambda p: fist(p, 4, 4, 1.45, skin))

    @art("hulk_clap")
    def _(p):
        fist(p, 1.4, 6.4, 0.8, skin)
        p.poly(shade(skin, -24), (18.6, 6.4), (11.6, 6.4), (11, 9), (11, 12), (17.6, 13), (19.4, 10.4))
        for radius in (3, 6, 9):
            p.arc(PALE, 10.6, 9.6, radius, 235, 305, 1)
            p.arc(PALE, 10.6, 9.6, radius, 55, 125, 1)

    @art("hulk_smash")
    def _(p):
        p.poly(skin, (6, 0), (14, 0), (14, 5), (16, 7), (15, 12), (5, 12), (4, 7), (6, 5))
        for x in (7, 10, 13):
            p.line(shade(skin, -70), 0.9, (x, 7.6), (x, 12))
        p.line((190, 176, 140), 1.6, (0, 15), (4, 13.6), (10, 16.6), (16, 13.6), (20, 15))
        for x, y in ((3, 18.4), (8, 18.8), (14, 18.6), (18, 17.8)):
            p.disc((130, 118, 92), x, y, 1.1)

    @art("boulder")
    def _(p):
        p.poly((116, 112, 106), (6, 5), (12, 2), (18, 6), (19, 13), (13, 17), (6, 15), (4, 10))
        p.poly((156, 150, 142), (6, 5), (12, 2), (18, 6), (12, 8))
        p.line((78, 74, 70), 0.9, (12, 8), (11, 12), (14, 16))
        for x, y in ((0, 14), (0, 17), (2, 19)):
            p.line(PALE, 1, (x, y), (x + 4, y - 2))

    @art("super_leap")
    def _(p):
        p.arc(GREEN, 10, 19, 13, 200, 318, 1.4)
        p.poly(GREEN, (17.4, 5.6), (19.8, 12), (14.6, 10.4))
        p.disc(skin, 7.6, 6.6, 2)
        p.line(skin, 3, (7, 9), (5, 12.4))
        p.line(VIOLET, 2, (5, 12.4), (2.4, 14.4))
        p.line((190, 176, 140), 1.2, (0, 18.6), (6, 18.6))

    @art("roar")
    def _(p):
        p.poly(skin, (1, 3), (9, 3), (10, 7), (6.6, 9.4), (6.6, 11), (10, 13.6), (9, 17), (1, 17))
        p.poly((24, 30, 22), (1, 1), (9, 1), (9, 3.6), (1, 3.6))
        p.disc((190, 255, 150), 7, 6, 0.9)
        for radius in (4, 7.4, 10.8):
            p.arc(PALE, 8.6, 10.4, radius, -42, 42, 1.3)

    @art("worldbreaker")
    def _(p):
        p.disc((60, 120, 200), 10, 10, 8.6)
        p.poly((84, 170, 90), (4, 6), (9, 3), (12, 7), (8, 11), (4, 11))
        p.poly((84, 170, 90), (12, 11), (17, 10), (15, 16), (11, 16))
        p.line((150, 255, 90), 1.8, (12, 0.6), (9, 6), (12, 9), (8, 13), (10, 19.4))
        p.line((230, 255, 200), 0.7, (12, 0.6), (9, 6), (12, 9), (8, 13), (10, 19.4))


# ---------------------------------------------------------------- Texture della magia

SIZE = 1024
HALF = SIZE // 2


def effect(name, draw_shape, blur=14, size=256):
    """Bianco su trasparente, con un alone: il gioco lo colora e lo fa girare."""
    image = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
    draw_shape(ImageDraw.Draw(image))
    glow = image.filter(ImageFilter.GaussianBlur(blur))
    glow.putalpha(glow.getchannel("A").point(lambda value: value * 6 // 10))
    glow.alpha_composite(image)
    save_image(glow.resize((size, size), Image.LANCZOS), f"textures/effect/{name}.png")


def at(radius, degrees):
    angle = math.radians(degrees)
    return HALF + radius * math.cos(angle), HALF + radius * math.sin(angle)


def circle(draw, radius, width, alpha=255):
    draw.ellipse([HALF - radius, HALF - radius, HALF + radius, HALF + radius], outline=(255, 255, 255, alpha), width=width)


def star(draw, radius, points, step, width, offset=0.0):
    for index in range(points):
        draw.line([at(radius, offset + index * 360 / points), at(radius, offset + (index + step) * 360 / points)], fill="white", width=width)


def glyphs(draw, inner, outer, count, seed, width=8):
    """Una corona di segni sanscriti inventati, tutti diversi."""
    choice = random.Random(seed)
    height = outer - inner
    for index in range(count):
        degrees = index * 360 / count
        wide = 360 / count * 0.32
        draw.line([at(outer - 6, degrees - wide), at(outer - 6, degrees + wide)], fill="white", width=width)
        draw.line([at(outer - 6, degrees), at(inner + 8, degrees)], fill="white", width=width)
        for _ in range(choice.choice((1, 2, 2))):
            level = inner + height * choice.uniform(0.25, 0.7)
            side = choice.choice((-1, 1))
            draw.line([at(level, degrees), at(level + height * choice.uniform(-0.2, 0.2), degrees + side * wide)], fill="white", width=width)
        if choice.random() < 0.4:
            x, y = at(inner + height * 0.25, degrees + wide * 0.8)
            draw.ellipse([x - 7, y - 7, x + 7, y + 7], fill="white")


def effect_textures():
    def mandala(draw):
        for radius, width in ((498, 12), (474, 5), (392, 9), (300, 7), (190, 6), (92, 9)):
            circle(draw, radius, width)
        glyphs(draw, 398, 470, 28, 3)
        star(draw, 388, 8, 3, 9)
        star(draw, 388, 8, 3, 5, 22.5)
        star(draw, 296, 4, 1, 9)
        star(draw, 296, 4, 1, 9, 45)
        for index in range(16):
            draw.line([at(192, index * 22.5), at(298, index * 22.5 + 11.25)], fill="white", width=5)
            draw.line([at(298, index * 22.5 + 11.25), at(192, index * 22.5 + 22.5)], fill="white", width=5)
        for index in range(8):
            x, y = at(142, index * 45)
            draw.ellipse([x - 22, y - 22, x + 22, y + 22], outline="white", width=6)
        star(draw, 88, 6, 2, 6)

    def seal(draw):
        for radius, width in ((490, 16), (452, 5), (250, 9), (218, 5)):
            circle(draw, radius, width)
        for turn in range(0, 90, 30):
            star(draw, 448, 4, 1, 10, turn)
        glyphs(draw, 258, 316, 16, 11, 7)
        star(draw, 214, 7, 3, 7)
        circle(draw, 60, 9)
        for index in range(12):
            x, y = at(471, index * 30)
            draw.ellipse([x - 15, y - 15, x + 15, y + 15], fill="white")

    def clock(draw):
        for radius, width in ((496, 12), (462, 5), (330, 8), (308, 4), (120, 8)):
            circle(draw, radius, width)
        for index in range(60):
            inner = 418 if index % 5 == 0 else 440
            draw.line([at(inner, index * 6), at(460, index * 6)], fill="white", width=12 if index % 5 == 0 else 5)
        numerals = ("XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI")
        for index, numeral in enumerate(numerals):
            base = index * 30 - 90
            span = len(numeral) * 3.6
            for position, letter in enumerate(numeral):
                degrees = base + (position - (len(numeral) - 1) / 2) * 3.6 * (6 / max(3, span / 3.6 + 2))
                if letter == "I":
                    draw.line([at(346, degrees), at(404, degrees)], fill="white", width=8)
                elif letter == "V":
                    draw.line([at(404, degrees - 1.8), at(346, degrees), at(404, degrees + 1.8)], fill="white", width=8)
                else:
                    draw.line([at(404, degrees - 1.8), at(346, degrees + 1.8)], fill="white", width=8)
                    draw.line([at(404, degrees + 1.8), at(346, degrees - 1.8)], fill="white", width=8)
        for index in range(12):
            draw.line([at(124, index * 30), at(304, index * 30 + 15)], fill="white", width=5)
            draw.line([at(304, index * 30 + 15), at(124, index * 30 + 30)], fill="white", width=5)
        draw.line([at(30, 90), at(290, -90)], fill="white", width=16)
        draw.line([at(30, 210), at(210, 30)], fill="white", width=20)

    def portal(draw):
        """Un anello di scintille lanciate dalla rotazione."""
        choice = random.Random(17)
        for _ in range(760):
            degrees = choice.uniform(0, 360)
            radius = choice.gauss(420, 14)
            length = choice.uniform(6, 26)
            spread = choice.uniform(4, 60) if choice.random() < 0.3 else choice.uniform(-4, 14)
            points = [at(radius + spread * step / 4, degrees + length * step / 4) for step in range(5)]
            draw.line(points, fill=(255, 255, 255, choice.randint(110, 255)), width=choice.choice((3, 4, 6)))
        circle(draw, 424, 12)
        circle(draw, 408, 5, 200)

    effect("mandala", mandala)
    effect("mandala_seal", seal)
    effect("time_ring", clock)
    effect("portal_ring", portal, blur=18)


def generate():
    for build in (spider_man, doctor_strange, hulk):
        costume_icons(build())
    animations()
    item_icons()
    ability_icons()
    effect_textures()


if __name__ == "__main__":
    generate()
