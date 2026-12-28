"""Genera modelli, texture e icone delle armature di Iron Man da marks.json, piu' icone dei poteri e HUD.

ATTENZIONE: rilanciandolo si sovrascrivono i file, comprese le modifiche fatte in Blockbench.
Uso: python tools/grafica_mark.py [numeri delle Mark]   (richiede Pillow)
Senza numeri rigenera tutto; con i numeri solo quelle armature, es. "python tools/grafica_mark.py 7 50".
"""
import json
import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from PIL import Image, ImageDraw, ImageFilter

from grafica import (ASSETS, BOOTS_IRON, CHEST_IRON, GLOW, GLOW_EDGE, GUNMETAL, HELMET_IRON, LEGS_IRON, SILVER,
                     Canvas, Model, icon, limbs, reactor_core, save_image, shade, write_json)

MARKS = json.loads((ASSETS.parents[1] / "legacyheroes/marks.json").read_text(encoding="utf-8"))["marks"]
WHITE = (240, 255, 255)
HAZARD = (222, 180, 40)


def rgb(text):
    return tuple(int(text[i:i + 2], 16) for i in (1, 3, 5))


class Look:
    """Colori e dettagli di una Mark, letti dal campo "look"."""

    def __init__(self, mark):
        look = mark["look"]
        self.primary = rgb(look["primary"])
        self.secondary = rgb(look["secondary"])
        self.face = rgb(look["face"])
        self.sleeve = rgb(look["sleeve"])
        self.thigh = rgb(look["thigh"])
        self.reactor = look["reactor"]
        self.features = set(look["features"])
        self.dark = shade(self.primary, -46 if sum(self.primary) > 150 else 22)

    def has(self, *names):
        return any(name in self.features for name in names)


SIDES = ("front", "back", "right", "left")


def around(faces, x, y, width, height, color, glow=False):
    for name in SIDES:
        faces[name].rect(x, y, width, height, color, glow)


def stripes(face, first, second):
    """Strisce diagonali di pericolo."""
    for y in range(face.height):
        for x in range(face.width):
            face.set(x, y, first if (x + y) // 2 % 2 else second)


def decorate(look, faces):
    """Motivi che si ripetono su tutte le piastre principali."""
    for face in faces.values():
        if look.has("camo"):
            for _ in range(face.width * face.height // 5):
                x = face.texture.random.randrange(max(1, face.width))
                y = face.texture.random.randrange(max(1, face.height))
                face.rect(x, y, 2, 1, shade(look.secondary, face.texture.random.uniform(-18, 18)))
    if look.has("flames"):
        for name in SIDES:
            face = faces[name]
            for x in range(face.width):
                tall = 1 + (x * 7 + 3) % 3
                face.rect(x, face.height - tall, 1, tall, (226, 108, 30))
                face.set(x, face.height - 1, (246, 190, 60))
    if look.has("nano"):
        for name in ("front", "back"):
            face = faces[name]
            for y in range(1, face.height, 3):
                face.rect(0, y, face.width, 1, shade(look.primary, -26))


REACTORS = {
    "circle": ["#cc#", "cwwc", "cwwc", "#cc#"],
    "rounded": ["cwwc", "cwwc", "#cc#", "#cc#"],
    "triangle": ["wwww", "cwwc", "#ww#", "#cc#"],
    "rect": ["####", "cwwc", "cwwc", "####"],
    "thin_rect": ["####", "cwwc", "####", "####"],
    "triple": ["cw##", "##wc", "cw##", "####"],
    "hexagon": ["#cc#", "cwwc", "cwwc", "#cc#"],
    "pentagon": ["cccc", "cwwc", "cwwc", "#cc#"],
    "big": ["#cccc#", "ccwwcc", "cwwwwc", "cwwwwc", "ccwwcc", "#cccc#"],
}


def regular(center, radius, sides, turn=-90.0):
    return [(center + radius * math.cos(math.radians(turn + 360.0 * i / sides)), center + radius * math.sin(math.radians(turn + 360.0 * i / sides)))
            for i in range(sides)]


def draw_reactor(face, kind, size):
    """Il reattore a piena risoluzione: alloggiamento, bobine, anello acceso e nucleo."""
    middle = size / 2.0
    casing, coil = (46, 52, 62), (150, 112, 70)
    shapes = {
        "circle": lambda radius: regular(middle, radius, 20),
        "big": lambda radius: regular(middle, radius, 24),
        "hexagon": lambda radius: regular(middle, radius, 6),
        "pentagon": lambda radius: regular(middle, radius, 5, 90.0),
        "triangle": lambda radius: [(middle - radius * 1.02, middle - radius * 0.74), (middle + radius * 1.02, middle - radius * 0.74), (middle, middle + radius * 1.0)],
        "rounded": lambda radius: [(middle - radius, middle - radius * 0.8), (middle + radius, middle - radius * 0.8), (middle + radius * 0.8, middle + radius * 0.5), (middle, middle + radius), (middle - radius * 0.8, middle + radius * 0.5)],
        "rect": lambda radius: [(middle - radius, middle - radius * 0.5), (middle + radius, middle - radius * 0.5), (middle + radius, middle + radius * 0.5), (middle - radius, middle + radius * 0.5)],
        "thin_rect": lambda radius: [(middle - radius, middle - radius * 0.32), (middle + radius, middle - radius * 0.32), (middle + radius, middle + radius * 0.32), (middle - radius, middle + radius * 0.32)],
    }
    face.polygon(regular(middle, middle * 0.99, 20), casing)
    if kind == "triple":
        for x, y in ((0.32, 0.3), (0.68, 0.3), (0.5, 0.68)):
            face.polygon([(size * x + dx * size * 0.17, size * y + dy * size * 0.17) for dx, dy in regular(0.0, 1.0, 10)], GLOW_EDGE, True)
            face.polygon([(size * x + dx * size * 0.1, size * y + dy * size * 0.1) for dx, dy in regular(0.0, 1.0, 8)], WHITE, True)
        return
    shape = shapes[kind]
    face.polygon(shape(middle * 0.86), GLOW_EDGE, True)
    if kind in ("circle", "big"):
        for i in range(10):
            angle = math.radians(36 * i)
            face.stroke([(middle + math.cos(angle) * middle * 0.56, middle + math.sin(angle) * middle * 0.56),
                         (middle + math.cos(angle) * middle * 0.84, middle + math.sin(angle) * middle * 0.84)], coil)
        face.polygon(shape(middle * 0.52), casing)
        face.polygon(shape(middle * 0.44), GLOW, True)
        face.polygon(shape(middle * 0.3), WHITE, True)
    else:
        face.polygon(shape(middle * 0.64), GLOW, True)
        face.polygon(shape(middle * 0.4), WHITE, True)


def helmet(model, look):
    head = model.bone("armorHead", [0, 24, 0])
    shell = look.secondary if look.has("red_helmet") else look.primary
    dark = shade(shell, -46 if sum(shell) > 150 else 22)

    def plate(faces):
        decorate(look, faces)
        if look.has("skeleton"):
            around(faces, 0, 3, 10, 1, look.secondary)

    def crown(faces):
        plate(faces)
        if not look.has("nano", "mk1"):
            faces["top"].rect(4, 0, 2, 10, shade(look.face, -10))
        if look.has("angular"):
            faces["top"].rect(0, 0, 10, 2, look.secondary)

    def back_plate(faces):
        plate(faces)
        faces["back"].rect(2, 2, 6, 1, dark)
        faces["back"].rect(3, 5, 4, 1, dark)
        faces["back"].rect(4, 6, 2, 2, GUNMETAL)

    model.cube(head, [-5, 32, -5], [10, 1, 10], shell, details=crown)
    model.cube(head, [-5, 24, 4], [10, 8, 1], shell, details=back_plate)
    model.cube(head, [-5, 24, -4], [1, 8, 8], shell, details=plate)
    model.cube(head, [4, 24, -4], [1, 8, 8], shell, details=plate)
    model.cube(head, [-5, 30, -5], [10, 2, 1], shell, details=plate)
    model.cube(head, [-5, 25, -5], [1, 5, 1], shell)
    model.cube(head, [4, 25, -5], [1, 5, 1], shell)
    model.cube(head, [-5, 23.6, -5], [10, 1, 1], dark, inflate=0.02)
    if not look.has("nano", "mk1"):
        for x in (-5.6, 4.6):
            model.cube(head, [x, 26, -1.5], [1, 3, 3], look.secondary, inflate=0.05)
    if look.has("mk1"):
        # Tubi saldati e calotta rozza
        model.cube(head, [-3, 33, -3], [6, 1, 6], shade(look.primary, -16))
        model.cube(head, [-6, 25, -3], [1, 4, 2], look.secondary)
        model.cube(head, [5, 25, -3], [1, 4, 2], look.secondary)
    if look.has("headlights"):
        for x in (-5.8, 3.8):
            model.cube(head, [x, 31, -5.6], [2, 2, 1], GUNMETAL, details=lambda faces: faces["front"].rect(0, 0, 2, 2, WHITE, True))

    visor = model.bone("visor", [0, 31, -3], parent="armorHead")

    def mask(faces):
        front = faces["front"]
        if look.has("mk1"):
            front.rect(1, 3, 6, 1, (18, 18, 20))
            for x in range(2, 6):
                front.rect(x, 5, 1, 2, (28, 28, 30) if x % 2 else shade(look.face, -30))
            return
        if look.has("nano", "smooth"):
            front.rect(3, 0, 2, 1, look.primary)

    def features(faces):
        """I tratti della maschera, a piena risoluzione: arcate, occhi inclinati, zigomi, fessura della bocca e mento."""
        front = faces["front"]
        if look.has("mk1"):
            for x in (0.6, 7.4):
                for y in (0.6, 7.4):
                    front.polygon([(x - 0.2, y - 0.2), (x + 0.2, y - 0.2), (x + 0.2, y + 0.2), (x - 0.2, y + 0.2)], shade(look.face, -50))
            return
        deep, line, light = shade(look.face, -92), shade(look.face, -58), shade(look.face, 34)
        for mirror in (False, True):
            def at(*points):
                return [(8 - x if mirror else x, y) for x, y in points]
            # Tempia e arcata
            front.stroke(at((0.4, 0.2), (1.3, 1.6), (0.3, 2.6)), line)
            front.stroke(at((2.9, 0), (3.1, 1.7), (2.5, 2.5)), line)
            front.polygon(at((0.25, 2.5), (3.35, 3.05), (3.35, 4.15), (0.6, 4.0), (0.25, 3.4)), deep)
            front.polygon(at((0.6, 2.85), (3.05, 3.3), (3.05, 3.85), (0.9, 3.7)), GLOW, glow=True)
            front.stroke(at((0.25, 2.25), (3.35, 2.8)), light)
            # Zigomo, guancia e mascella
            front.stroke(at((0.3, 4.6), (1.5, 5.1), (2.1, 6.4), (2.0, 7.9)), line)
            front.polygon(at((0, 5.2), (0.7, 5.7), (1.1, 8), (0, 8)), shade(look.face, -40))
        front.polygon([(2.8, 6.15), (5.2, 6.15), (4.9, 6.5), (3.1, 6.5)], deep)
        front.stroke([(2.7, 7.0), (5.3, 7.0)], line)
        front.stroke([(3.1, 6.7), (4.9, 6.7)], light)

    model.cube(visor, [-4, 24, -5.5], [8, 8, 1], look.face, details=mask, fine=features, smooth=True)
    if not look.has("mk1"):
        # Arcata sopra gli occhi e mento che sporge: di profilo la maschera non è più una tavola
        model.cube(visor, [-3.5, 29.55, -5.75], [7, 1, 1], shade(look.face, 6), inflate=-0.08, smooth=True)
        model.cube(visor, [-2, 23.7, -5.95], [4, 1, 1], look.face, inflate=0.05, smooth=True)


def torso(model, look):
    body = model.bone("armorBody", [0, 24, 0])
    bulky = look.has("bulky")

    def trunk(faces):
        decorate(look, faces)
        front, back = faces["front"], faces["back"]
        front.rect(3, 6, 2, 6, look.dark)
        for row in (7, 9):
            front.rect(1, row, 6, 1, shade(look.primary, -34))
        around(faces, 0, 6, 1, 5, look.secondary)
        front.rect(7, 6, 1, 5, look.secondary)
        back.rect(3, 0, 2, 12, look.dark)
        back.rect(0, 8, 8, 1, shade(look.primary, -34))
        for name in ("right", "left"):
            faces[name].rect(1, 5, 2, 6, look.secondary)
        if look.has("skeleton"):
            for row in range(5, 12, 2):
                around(faces, 0, row, 8, 1, look.secondary)
        if look.has("body_reactors"):
            for x in (1, 6):
                front.rect(x, 8, 1, 1, GLOW_EDGE, True)
                front.rect(x, 10, 1, 1, GLOW_EDGE, True)
        if look.has("hazard_trim"):
            for x in range(8):
                front.set(x, 11, HAZARD if x % 2 else (30, 30, 32))

    model.cube(body, [-4, 12, -2], [8, 12, 4], look.primary, inflate=0.95 if bulky else 0.55, details=trunk)

    def pectorals(faces):
        decorate(look, faces)
        front = faces["front"]
        front.rect(3, 0, 2, 5, look.dark)
        front.rect(0, 4, 3, 1, shade(look.secondary, -10))
        front.rect(5, 4, 3, 1, shade(look.secondary, -10))
        if look.has("hazard"):
            stripes(front, HAZARD, (32, 32, 34))
        if look.has("mk1"):
            for x, y in ((0, 0), (7, 0), (0, 4), (7, 4)):
                front.set(x, y, SILVER)

    chest_z = -3.9 if bulky else -3.4
    if not look.has("nano"):
        model.cube(body, [-4, 18, chest_z], [8, 5, 1], look.primary, inflate=0.45 if bulky else 0.2, details=pectorals)

    pattern = REACTORS[look.reactor]
    size = len(pattern)
    accents = {"hexagon": shade(look.primary, -50), "pentagon": SILVER, "rounded": look.secondary}

    def reactor(faces):
        for y, row in enumerate(pattern):
            for x, key in enumerate(row):
                if key == "#":
                    faces["front"].set(x, y, accents.get(look.reactor, GUNMETAL))
                else:
                    faces["front"].set(x, y, WHITE if key == "w" else GLOW_EDGE, True)

    reactor_z = chest_z - (0.95 if bulky else 0.6)
    if look.has("nano"):
        reactor_z = -3.0
    model.cube(body, [-size / 2, 20.6 - size / 2, reactor_z], [size, size, 1], GUNMETAL, inflate=-0.12, details=reactor,
               fine=lambda faces: draw_reactor(faces["front"], look.reactor, size))

    if not look.has("nano", "mk1", "bulky"):
        # Addome a segmenti e piastre sui fianchi
        for row, (width, y) in enumerate(((5, 16.2), (4, 14.5), (4, 12.9))):
            model.cube(body, [-width / 2, y, -2.9], [width, 1, 1], shade(look.primary, -12 - 8 * row), inflate=0.12)
        for x in (-5.0, 4.0):
            model.cube(body, [x, 11.2, -1.5], [1, 3, 3], look.primary, inflate=0.05)
        # Clavicole
        for x in (-4, 1):
            model.cube(body, [x, 22.3, -3.0], [3, 1, 1], look.secondary, inflate=0.15)

    def back_unit(faces):
        faces["back"].rect(1, 1, 4, 1, look.dark)
        for x in (1, 4):
            faces["back"].rect(x, 5, 1, 1, GLOW_EDGE, glow=True)

    if not look.has("nano", "slim", "mk1"):
        model.cube(body, [-3, 15, 2.6 if bulky else 2.2], [6, 7, 1], look.primary, inflate=0.2, details=back_unit)
    if look.has("backpack"):
        for x in (-4.5, 1.5):
            model.cube(body, [x, 15.5, 3.4], [3, 7, 2], look.primary,
                       details=lambda faces: faces["bottom"].rect(1, 0, 1, 2, GLOW, True))
    if look.has("boosters"):
        for x in (-5, 3):
            model.cube(body, [x, 17, 3.2], [2, 7, 2], look.secondary,
                       details=lambda faces: faces["bottom"].rect(0, 0, 2, 2, GLOW, True))
    if look.has("backpack", "boosters"):
        for label, x in (("Right", -3), ("Left", 3)):
            model.bone(f"jet{label}Back", [x, 15.3 if look.has("backpack") else 16.8, 4.4], parent="armorBody")
    if look.has("flaps"):
        for x in (-3.5, 0.5):
            model.cube(body, [x, 16, 3.3], [3, 5, 1], shade(look.secondary, -14), inflate=-0.15)
    if look.has("mk1"):
        # Motore e serbatoi esposti sulla schiena
        model.cube(body, [-3, 13, 2.9], [6, 4, 2], look.secondary)
        for x in (-3.5, 1.5):
            model.cube(body, [x, 17, 2.9], [2, 6, 2], shade(look.secondary, 20))
    if look.has("hunch"):
        model.cube(body, [-5, 18, 1.5], [10, 9, 5], look.primary, details=back_unit)
        model.cube(body, [-4, 26, -3], [8, 2, 7], look.dark)
    if look.has("collar", "bulky"):
        model.cube(body, [-4, 23, -2.5], [8, 1, 5], look.secondary, inflate=0.4)
    else:
        model.cube(body, [-3, 23, -2], [6, 1, 4], look.dark, inflate=0.75)
    model.cube(body, [-4, 12, -2], [8, 1, 4], GUNMETAL, inflate=1.04 if bulky else 0.64)


def arms(model, look):
    bulky = look.has("bulky")
    state = {"side": "right"}

    def build(cube):
        side = state["side"]
        state["side"] = "left"

        def has_tool(name):
            return look.has(f"{name}_both", f"{name}_{side}")

        def sleeve(faces):
            decorate(look, faces)
            around(faces, 0, 3, 4, 4, look.sleeve)
            around(faces, 0, 6, 4, 1, shade(look.sleeve, -40))
            if look.has("skeleton"):
                around(faces, 1, 0, 2, 12, look.secondary)

        cube([-8, 17, -2], [4, 7, 4], look.primary, inflate=0.42, details=sleeve)
        cube([-8, 12, -2], [4, 6, 4], look.sleeve, inflate=0.38, lower=True)
        # Giunto del gomito
        cube([-7.5, 16, -1.5], [3, 3, 3], GUNMETAL, inflate=0.35, lower=True)

        def pauldron(faces):
            decorate(look, faces)
            around(faces, 0, faces["front"].height - 1, 8, 1, look.secondary)
            if look.has("hazard_trim", "hazard"):
                stripes(faces["top"], HAZARD, (32, 32, 34))

        if bulky:
            cube([-9.8, 20, -3], [6, 5, 6], look.primary, inflate=0.1, details=pauldron)
        elif look.has("nano"):
            cube([-8.4, 20.6, -2], [4, 4, 4], look.primary, inflate=0.55, details=pauldron)
        elif not look.has("slim"):
            cube([-9, 20.4, -2.5], [5, 4, 5], look.primary, inflate=0.1, details=pauldron)
        else:
            cube([-8.6, 21, -2], [4, 3, 4], look.primary, inflate=0.5, details=pauldron)
        if look.has("shoulder_pods"):
            cube([-8.5, 24.6, -2], [3, 2, 4], GUNMETAL,
                 details=lambda faces: [faces["front"].set(x, 0, (220, 60, 40)) for x in (0, 2)])

        def gauntlet(faces):
            decorate(look, faces)
            around(faces, 0, 0, 5, 1, look.secondary)
            around(faces, 1, 2, 2, 1, look.dark)
            faces["bottom"].rect(0, 0, 5, 5, GUNMETAL)
            if not look.has("mk1"):
                faces["bottom"].rect(1, 1, 2, 2, GLOW, glow=True)
            if look.has("body_reactors"):
                around(faces, 1, 3, 2, 1, GLOW_EDGE, True)

        cube([-8, 12, -2], [4, 5, 4], look.primary, inflate=1.0 if bulky else 0.72, details=gauntlet, lower=True)
        if not look.has("nano", "slim", "mk1", "forearm_pods", "blades"):
            # Cresta sull'avambraccio e piastra sul bicipite
            cube([-9.15, 12.8, -1], [1, 4, 2], look.secondary, inflate=-0.05, lower=True)
            cube([-8.85, 18, -1], [1, 2, 2], look.sleeve)
        if look.has("forearm_pods"):
            cube([-9.6, 13, -1.5], [1, 4, 3], look.secondary, inflate=0.1, lower=True)
        if look.has("mk1"):
            cube([-9.4, 12.5, -3.2], [2, 5, 2], look.secondary, lower=True,
                 details=lambda faces: faces["bottom"].rect(0, 0, 2, 2, (226, 108, 30)))
        if look.has("blades"):
            cube([-9.3, 10, -0.5], [1, 8, 1], SILVER, inflate=-0.1, lower=True)
        if has_tool("jackhammer"):
            cube([-8.5, 8, -2.5], [5, 6, 5], look.secondary, lower=True)
            cube([-7, 4.5, -1], [2, 4, 2], SILVER, lower=True)
        if has_tool("claw"):
            cube([-8.5, 9.5, -2.5], [5, 5, 5], look.secondary, lower=True)
            for z in (-3, 2):
                cube([-7.5, 5.5, z], [3, 5, 1], SILVER, lower=True)

    limbs(model, "armorRightArm", "armorLeftArm", [-5, 22, 0], build, joint=("Elbow", 17.5), jet=("Palm", 11.2))


def legs(model, look):
    bulky = look.has("bulky")

    def leg(cube):
        def thigh(faces):
            decorate(look, faces)
            around(faces, 0, 0, 4, 2, look.primary)
            faces["front"].rect(1, 2, 2, 4, shade(look.thigh, 10))
            if look.has("skeleton"):
                around(faces, 1, 0, 2, 6, look.secondary)

        def shin(faces):
            decorate(look, faces)
            around(faces, 0, 1, 4, 1, shade(look.primary, -34))
            if look.has("skeleton"):
                around(faces, 1, 0, 2, 7, look.secondary)

        size = 0.6 if bulky else 0.36
        cube([-4, 6, -2], [4, 6, 4], look.thigh, inflate=size, details=thigh)
        cube([-4, 0, -2], [4, 6, 4], look.primary, inflate=size - 0.04, details=shin, lower=True)
        # Giunto del ginocchio e rotula
        cube([-3.5, 4.6, -1.5], [3, 3, 3], GUNMETAL, inflate=0.4, lower=True)
        cube([-3.5, 5, -3.2 if bulky else -3.0], [3, 2, 1], look.primary if not look.has("mk1") else look.secondary,
             inflate=0.15, lower=True)
        if not look.has("slim", "nano"):
            cube([-4.9 if bulky else -4.7, 8, -1.5], [1, 3, 3], look.primary)

    limbs(model, "armorRightLeg", "armorLeftLeg", [-2, 12, 0], leg, joint=("Knee", 6))

    def boot(cube):
        def shell(faces):
            decorate(look, faces)
            around(faces, 0, 0, 4, 1, look.secondary)
            faces["bottom"].rect(0, 0, 4, 4, GUNMETAL)
            if not look.has("mk1"):
                faces["bottom"].rect(1, 1, 2, 2, GLOW, glow=True)

        cube([-4, 0, -2], [4, 5, 4], look.primary, inflate=0.85 if bulky else 0.62, details=shell, lower=True)
        cube([-4, 0, -3.7 if bulky else -3.5], [4, 2, 1], look.dark, inflate=0.35, lower=True)
        if not look.has("nano"):
            cube([-3.5, 2, 2.2], [3, 3, 1], look.secondary, inflate=0.1, lower=True)

    limbs(model, "armorRightBoot", "armorLeftBoot", [-2, 12, 0], boot, joint=("BootShin", 6), jet=("Boot", -0.6))


def hulkbuster(model, look):
    """Struttura modulare che avvolge un'altra armatura: spalle e pugni enormi, testa incassata."""
    helmet(model, look)
    body = model.bone("armorBody", [0, 24, 0])

    def chest(faces):
        front = faces["front"]
        front.rect(5, 0, 2, 9, look.dark)
        around(faces, 0, 8, 12, 1, look.secondary)
        front.rect(0, 0, 2, 9, look.secondary)
        front.rect(10, 0, 2, 9, look.secondary)

    def core(faces):
        for y, row in enumerate(REACTORS["big"]):
            for x, key in enumerate(row):
                if key != "#":
                    faces["front"].set(x, y, WHITE if key == "w" else GLOW_EDGE, True)

    def belly(faces):
        for row in (1, 3, 5):
            around(faces, 0, row, 8, 1, shade(look.primary, -34))

    model.cube(body, [-4, 11, -2.5], [8, 7, 5], look.dark, inflate=0.8, details=belly)
    model.cube(body, [-6, 16, -4.5], [12, 9, 9], look.primary, inflate=0.25, details=chest)
    model.cube(body, [-3, 17.5, -5.5], [6, 6, 1], GUNMETAL, details=core, fine=lambda faces: draw_reactor(faces["front"], "big", 6))
    model.cube(body, [-5, 16, 4.6], [10, 9, 3], look.primary,
               details=lambda faces: [faces["back"].rect(x, 5, 2, 2, GLOW_EDGE, True) for x in (1, 7)])
    model.cube(body, [-5, 25, -1], [10, 2, 6], look.secondary)

    def arm(cube):
        cube([-9, 17, -2.5], [5, 7, 5], look.sleeve, inflate=0.4)
        cube([-9, 11, -2.5], [5, 7, 5], look.sleeve, inflate=0.36, lower=True)

        def shoulder(faces):
            around(faces, 0, 5, 8, 1, look.secondary)
            faces["top"].rect(2, 2, 4, 4, look.dark)

        cube([-13, 19.5, -4], [8, 7, 8], look.primary, inflate=0.1, details=shoulder)

        def forearm(faces):
            around(faces, 0, 0, 7, 1, look.secondary)
            around(faces, 2, 3, 3, 2, look.secondary)

        cube([-10.5, 9, -3.5], [7, 8, 7], look.primary, inflate=0.2, details=forearm, lower=True)

        def fist(faces):
            faces["bottom"].rect(1, 1, 4, 4, GLOW, True)
            around(faces, 0, 1, 6, 1, look.dark)

        cube([-10, 5.5, -3], [6, 4, 6], look.secondary, inflate=0.1, details=fist, lower=True)

    limbs(model, "armorRightArm", "armorLeftArm", [-5, 22, 0], arm, joint=("Elbow", 17.5), jet=("Palm", 5.2))

    def leg(cube):
        def thigh(faces):
            around(faces, 0, 5, 5, 1, look.secondary)

        cube([-5, 6, -2.5], [5, 7, 5], look.primary, inflate=0.35, details=thigh)
        cube([-5, 1, -2.5], [5, 6, 5], look.primary, inflate=0.3, lower=True)
        cube([-4.5, 4.5, -4.0], [4, 3, 1], look.secondary, inflate=0.2, lower=True)

    limbs(model, "armorRightLeg", "armorLeftLeg", [-2, 12, 0], leg, joint=("Knee", 6))

    def boot(cube):
        def shell(faces):
            around(faces, 0, 0, 6, 1, look.secondary)
            faces["bottom"].rect(1, 1, 3, 3, GLOW, True)

        cube([-5, 0, -3], [5, 5, 6], look.primary, inflate=0.5, details=shell, lower=True)
        cube([-5, 0, -4.8], [5, 2, 2], look.dark, inflate=0.3, lower=True)

    limbs(model, "armorRightBoot", "armorLeftBoot", [-2, 12, 0], boot, joint=("BootShin", 6), jet=("Boot", -0.6))


def build_mark(mark):
    look = Look(mark)
    name = f"mark_{mark['number']}"
    model = Model(name, mark["number"], 256 if look.has("hulkbuster", "bulky", "hunch") else 128, density=4)
    if look.has("hulkbuster"):
        hulkbuster(model, look)
    else:
        helmet(model, look)
        torso(model, look)
        arms(model, look)
        legs(model, look)
    model.save()

    palette = {
        "r": shade(look.primary, -40), "R": shade(look.primary, 12), "g": look.face, "G": shade(look.secondary, -30),
        "d": shade(look.primary, -84), "w": GLOW_EDGE, "W": WHITE, "s": GUNMETAL,
    }
    icon(f"{name}_helmet", HELMET_IRON, palette)
    icon(f"{name}_chestplate", CHEST_IRON, {**palette, "g": look.sleeve})
    icon(f"{name}_leggings", LEGS_IRON, {**palette, "g": look.thigh})
    icon(f"{name}_boots", BOOTS_IRON, {**palette, "g": look.secondary})
    for piece in ("helmet", "chestplate", "leggings", "boots"):
        write_json(f"models/item/{name}_{piece}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"legacyheroes:item/{name}_{piece}"},
        })


# ---------------------------------------------------------------- Icone dei poteri (20x20)

CYAN, PALE, ORANGE, YELLOW = (92, 206, 240), (214, 246, 255), (240, 128, 40), (250, 206, 80)
BLUE, VIOLET, GREEN, STEEL = (90, 130, 255), (176, 124, 255), (110, 224, 120), (176, 188, 200)
RED_LIGHT, INK = (240, 74, 58), (30, 40, 52)


class Pictogram:
    """Disegna a 4x e riduce, per bordi puliti ma ancora in stile pixel."""

    def __init__(self):
        self.image = Image.new("RGBA", (80, 80))
        self.draw = ImageDraw.Draw(self.image)

    @staticmethod
    def scaled(points):
        return [(x * 4, y * 4) for x, y in points]

    def poly(self, color, *points):
        self.draw.polygon(self.scaled(points), fill=color)

    def line(self, color, width, *points):
        self.draw.line(self.scaled(points), fill=color, width=round(width * 4), joint="curve")

    def disc(self, color, x, y, radius):
        self.draw.ellipse([(x - radius) * 4, (y - radius) * 4, (x + radius) * 4, (y + radius) * 4], fill=color)

    def ring(self, color, x, y, radius, width):
        self.draw.ellipse([(x - radius) * 4, (y - radius) * 4, (x + radius) * 4, (y + radius) * 4],
                          outline=color, width=round(width * 4))

    def arc(self, color, x, y, radius, start, end, width):
        self.draw.arc([(x - radius) * 4, (y - radius) * 4, (x + radius) * 4, (y + radius) * 4],
                      start, end, fill=color, width=round(width * 4))

    def save(self, name):
        small = self.image.resize((20, 20), Image.BOX)
        pixels = small.load()
        for y in range(20):
            for x in range(20):
                red, green, blue, alpha = pixels[x, y]
                if alpha:
                    # BOX mescola col trasparente: riporta il colore pieno e un contorno netto
                    pixels[x, y] = (red, green, blue, 255 if alpha > 110 else 0)
        save_image(small, f"textures/gui/ability/{name}.png")


def bolt(p, x=0, y=0, color=YELLOW, scale=1.0):
    points = [(11, 1), (4, 11), (9, 11), (7, 19), (16, 8), (11, 8), (14, 1)]
    p.poly(color, *[(x + px * scale, y + py * scale) for px, py in points])


def shield(p, color, inner):
    p.poly(color, (10, 1), (18, 4), (17, 12), (10, 19), (3, 12), (2, 4))
    p.poly(inner, (10, 3.5), (15.5, 5.5), (14.8, 11.4), (10, 16.3), (5.2, 11.4), (4.5, 5.5))


def missile(p, x, y, length=8, color=STEEL):
    p.line(color, 2.4, (x, y), (x + length, y - length))
    p.disc(RED_LIGHT, x + length, y - length, 1.4)
    p.line(ORANGE, 2, (x - 2, y + 2), (x, y))


def ability_icons():
    def art(name):
        def register(function):
            p = Pictogram()
            function(p)
            p.save(name)
        return register

    @art("repulsor")
    def _(p):
        p.disc(STEEL, 7, 11, 6.5)
        p.disc(INK, 7, 11, 4.8)
        p.disc(CYAN, 7, 11, 3.8)
        p.disc(PALE, 7, 11, 2)
        for dy in (-5, 0, 5):
            p.line(CYAN, 1.2, (13.5, 11 + dy * 0.7), (19, 11 + dy * 1.4))

    @art("unibeam")
    def _(p):
        p.poly(CYAN, (6, 7), (19, 2), (19, 18), (6, 13))
        p.poly(PALE, (6, 9), (19, 7), (19, 13), (6, 11))
        p.disc(STEEL, 5, 10, 4.6)
        p.disc(PALE, 5, 10, 3)

    @art("mega_beam")
    def _(p):
        p.poly(BLUE, (3, 4), (20, 0), (20, 20), (3, 16))
        p.poly(CYAN, (4, 6), (20, 4), (20, 16), (4, 14))
        p.poly(PALE, (5, 8), (20, 8), (20, 12), (5, 12))
        p.disc(PALE, 5, 10, 4.6)

    @art("flamethrower")
    def _(p):
        p.poly(ORANGE, (10, 1), (15, 8), (16, 13), (13, 18), (7, 18), (4, 13), (6, 8), (8, 10))
        p.poly(YELLOW, (10, 8), (13, 13), (11.5, 17), (8.5, 17), (7, 13))

    @art("rocket")
    def _(p):
        p.poly(STEEL, (17, 3), (14, 10), (8, 15), (5, 12), (10, 6))
        p.poly(RED_LIGHT, (17, 3), (15.5, 7), (13, 4.5))
        p.poly(RED_LIGHT, (8, 9), (3, 10), (5, 12))
        p.poly(RED_LIGHT, (11, 12), (10, 17), (8, 15))
        p.line(ORANGE, 2.6, (6, 14), (2, 18))

    @art("jet_jump")
    def _(p):
        p.poly(PALE, (10, 1), (17, 9), (13, 9), (13, 12), (7, 12), (7, 9), (3, 9))
        for x in (7.5, 12.5):
            p.line(ORANGE, 2.2, (x, 14), (x, 19))

    @art("missiles")
    def _(p):
        for x, y in ((3, 11), (6, 15), (10, 18)):
            missile(p, x, y, 7)

    @art("smart_guns")
    def _(p):
        p.ring(YELLOW, 10, 10, 7, 1.4)
        for a, b in (((10, 0), (10, 6)), ((10, 14), (10, 20)), ((0, 10), (6, 10)), ((14, 10), (20, 10))):
            p.line(YELLOW, 1.4, a, b)
        p.disc(RED_LIGHT, 10, 10, 1.8)

    @art("laser")
    def _(p):
        for angle in range(0, 360, 45):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(RED_LIGHT, 1.5, (10 + x * 3, 10 + y * 3), (10 + x * 10, 10 + y * 10))
        p.disc(PALE, 10, 10, 2.6)

    @art("flares")
    def _(p):
        for angle in (200, 235, 270, 305, 340):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(ORANGE, 1.2, (10, 17), (10 + x * 11, 17 + y * 12))
            p.disc(YELLOW, 10 + x * 11, 17 + y * 12, 1.7)

    @art("cloak")
    def _(p):
        p.disc(STEEL, 10, 6, 4)
        p.poly(STEEL, (4, 19), (5, 11), (15, 11), (16, 19))
        for y in range(1, 20, 3):
            p.line((0, 0, 0, 0), 1.1, (0, y), (20, y))

    def blade(p, color):
        p.poly(color, (18, 1), (18, 5), (8, 15), (5, 12))
        p.line(STEEL, 2, (4, 10), (10, 16))
        p.line(ORANGE, 2.4, (6, 14), (2, 18))

    art("blades")(lambda p: blade(p, PALE))
    art("nano_blade")(lambda p: (blade(p, CYAN), p.disc(PALE, 4, 4, 1.2), p.disc(CYAN, 7, 6, 0.9), p.disc(CYAN, 3, 8, 0.9)))

    @art("jackhammer")
    def _(p):
        p.poly(YELLOW, (6, 1), (14, 1), (14, 9), (6, 9))
        p.poly(STEEL, (8, 9), (12, 9), (12, 14), (10, 18), (8, 14))
        p.line(PALE, 1.2, (3, 18), (7, 16))
        p.line(PALE, 1.2, (17, 18), (13, 16))

    @art("rapid_punch")
    def _(p):
        p.poly(ORANGE, (8, 5), (17, 5), (18, 9), (18, 14), (9, 15), (7, 12))
        for y in (7.5, 10, 12.5):
            p.line(INK, 0.8, (13, y), (18, y))
        for y in (5, 10, 15):
            p.line(PALE, 1.3, (1, y), (5, y))

    @art("claw")
    def _(p):
        p.line(STEEL, 2.6, (10, 1), (10, 8))
        p.line(RED_LIGHT, 2.4, (10, 7), (4, 10), (4, 15), (7, 18))
        p.line(RED_LIGHT, 2.4, (10, 7), (16, 10), (16, 15), (13, 18))

    art("energy_shield")(lambda p: (shield(p, CYAN, INK), bolt(p, 4.8, 4, PALE, 0.5)))
    art("nano_shield")(lambda p: (shield(p, RED_LIGHT, (120, 24, 30)), p.disc(CYAN, 10, 9.5, 3.2), p.disc(PALE, 10, 9.5, 1.7)))

    @art("emp")
    def _(p):
        p.ring(BLUE, 10, 10, 9, 1.2)
        p.ring(CYAN, 10, 10, 6, 1.2)
        bolt(p, 5.2, 5, PALE, 0.5)

    @art("sonic")
    def _(p):
        for x in (3, 8, 13):
            p.poly(CYAN if x < 13 else PALE, (x, 3), (x + 5, 10), (x, 17), (x + 1.5, 10))

    @art("sonar")
    def _(p):
        for radius in (4, 8, 12):
            p.arc(GREEN, 4, 16, radius, 270, 360, 1.4)
        p.disc(PALE, 4, 16, 2)
        p.disc(RED_LIGHT, 13, 6, 1.6)

    @art("ground_slam")
    def _(p):
        p.poly(ORANGE, (6, 1), (14, 1), (14, 7), (17, 7), (10, 13), (3, 7), (6, 7))
        p.line(STEEL, 1.8, (1, 15), (6, 14.5), (10, 17), (14, 14.5), (19, 15))
        p.line(STEEL, 1.2, (6, 14.5), (5, 19))
        p.line(STEEL, 1.2, (14, 14.5), (15, 19))

    def head(p, x, y, size, shell, face):
        p.poly(shell, (x - size, y - size), (x + size, y - size), (x + size, y + size * 0.4), (x, y + size * 1.3), (x - size, y + size * 0.4))
        p.poly(face, (x - size * 0.65, y - size * 0.5), (x + size * 0.65, y - size * 0.5), (x + size * 0.5, y + size * 0.5), (x, y + size), (x - size * 0.5, y + size * 0.5))
        p.line(PALE, size * 0.22, (x - size * 0.5, y), (x - size * 0.12, y))
        p.line(PALE, size * 0.22, (x + size * 0.12, y), (x + size * 0.5, y))

    @art("house_party")
    def _(p):
        head(p, 5, 7, 4, (40, 70, 130), STEEL)
        head(p, 15, 7, 4, (50, 54, 62), YELLOW)
        head(p, 10, 12, 5.4, (170, 28, 30), (222, 168, 58))

    @art("sentry")
    def _(p):
        head(p, 10, 8, 6.4, (170, 28, 30), (222, 168, 58))
        p.arc(CYAN, 10, 10, 9, 20, 160, 1.4)

    @art("rescue_field")
    def _(p):
        p.ring(GREEN, 10, 10, 9, 1.4)
        p.line(PALE, 4, (10, 4), (10, 16))
        p.line(PALE, 4, (4, 10), (16, 10))

    @art("nano_lightning")
    def _(p):
        for end in ((1, 2), (19, 3), (1, 17), (18, 18)):
            middle = ((10 + end[0]) / 2 + 1.5, (10 + end[1]) / 2 - 1.5)
            p.line(BLUE, 1.5, (10, 10), middle, end)
        p.disc(CYAN, 10, 10, 4)
        p.disc(PALE, 10, 10, 2.2)

    @art("visor")
    def _(p):
        p.poly((170, 28, 30), (3, 7), (17, 7), (17, 14), (10, 19), (3, 14))
        p.poly(INK, (5, 9), (15, 9), (14.5, 13), (10, 16.5), (5.5, 13))
        p.poly((222, 168, 58), (4, 1), (16, 1), (15, 5.5), (5, 5.5))
        p.line(PALE, 1.2, (6, 3.4), (9, 3.4))
        p.line(PALE, 1.2, (11, 3.4), (14, 3.4))

    @art("suit")
    def _(p):
        p.poly((170, 28, 30), (2, 3), (7, 1), (13, 1), (18, 3), (16, 9), (14, 8), (14, 18), (6, 18), (6, 8), (4, 9))
        p.poly((222, 168, 58), (7, 11), (13, 11), (13, 13), (7, 13))
        p.disc(CYAN, 10, 6, 3)
        p.disc(PALE, 10, 6, 1.6)

    # Thor
    art("lightning_strike")(lambda p: bolt(p))

    @art("hammer")
    def _(p):
        p.line((130, 84, 50), 2.4, (4, 17), (11, 9))
        p.poly(STEEL, (6, 5), (12, 1), (18, 10), (12.5, 14))
        p.poly(PALE, (7, 5), (12, 2), (13, 3.4), (8, 6.6))

    @art("bifrost")
    def _(p):
        for x, color in ((3, RED_LIGHT), (6, ORANGE), (9, YELLOW), (12, GREEN), (15, BLUE), (18, VIOLET)):
            p.line(color, 2.6, (10 + (x - 10) * 0.4, 0), (x, 15))
        p.arc(PALE, 10, 16, 8, 0, 180, 1.2)

    @art("storm")
    def _(p):
        for x, y, radius in ((6, 7, 4), (11, 5, 4.6), (15, 8, 3.6)):
            p.disc(STEEL, x, y, radius)
        p.poly(STEEL, (4, 7), (17, 7), (17, 11.5), (4, 11.5))
        bolt(p, 5.5, 9, YELLOW, 0.55)

    @art("overcharge")
    def _(p):
        # Il martello alzato al cielo fra i fulmini dorati
        p.disc((92, 58, 8), 10, 6.5, 6.4)
        p.disc((190, 124, 16), 10, 6.5, 4.8)
        bolt(p, 0.2, 0, YELLOW, 0.52)
        bolt(p, 13.2, 0, YELLOW, 0.52)
        p.line((130, 84, 50), 2.6, (10, 19.5), (10, 9))
        p.poly(STEEL, (4.5, 4), (15.5, 4), (15.5, 10), (4.5, 10))
        p.poly(PALE, (4.5, 4), (15.5, 4), (15.5, 5.6), (4.5, 5.6))
        p.poly(YELLOW, (9, 5.8), (11.4, 5.8), (10.4, 7.2), (11.6, 7.2), (8.8, 9.8), (9.5, 7.7), (8.4, 7.7))


# ---------------------------------------------------------------- HUD, macchinari e oggetti

def hud():
    """Texture bianche: il gioco le colora secondo l'IA di bordo."""
    size, half = 1024, 512

    def ring(name, paint):
        image = Image.new("RGBA", (size, size), (255, 255, 255, 0))
        paint(ImageDraw.Draw(image))
        save_image(image.resize((256, 256), Image.LANCZOS), f"textures/gui/hud/{name}.png")

    def box(radius):
        return [half - radius, half - radius, half + radius, half + radius]

    def outer(draw):
        for start in (8, 98, 188, 278):
            draw.arc(box(480), start, start + 62, fill=(255, 255, 255, 255), width=10)
        for degrees in range(0, 360, 6):
            x, y = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
            inner = 418 if degrees % 30 == 0 else 440
            draw.line([half + x * inner, half + y * inner, half + x * 456, half + y * 456], fill=(255, 255, 255, 200), width=6)

    def inner(draw):
        for start in (20, 140, 260):
            draw.arc(box(330), start, start + 80, fill=(255, 255, 255, 255), width=8)
        draw.arc(box(290), 0, 360, fill=(255, 255, 255, 90), width=4)
        for start in (60, 180, 300):
            x, y = math.cos(math.radians(start)), math.sin(math.radians(start))
            draw.ellipse([half + x * 310 - 14, half + y * 310 - 14, half + x * 310 + 14, half + y * 310 + 14], fill=(255, 255, 255, 255))

    ring("ring_outer", outer)
    ring("ring_inner", inner)

    def frame(draw):
        # Curva del casco: linee che stringono il campo visivo agli angoli
        for offset, alpha in ((0, 170), (26, 70)):
            for x_sign in (0, 1):
                for y_sign in (0, 1):
                    points = [(offset, 330), (offset, 90 + offset), (90 + offset, offset), (400, offset)]
                    draw.line([(size - 1 - x if x_sign else x, size - 1 - y if y_sign else y) for x, y in points],
                              fill=(255, 255, 255, alpha), width=5)

    ring("frame", frame)

    slit = Image.new("RGBA", (256, 256))
    for y in range(256):
        for x in range(256):
            dx, dy = abs(x - 127.5) / 118, abs(y - 122) / 46
            distance = (dx ** 6 + dy ** 6) ** (1 / 6)
            alpha = max(0, min(255, int((distance - 0.92) * 900)))
            noise = (x * 31 + y * 17) % 9
            slit.putpixel((x, y), (22 + noise, 21 + noise, 20 + noise, alpha))
    save_image(slit, "textures/gui/hud/eye_slit.png")
    save_image(Image.new("RGBA", (64, 64)), "textures/entity/empty.png")


SUITCASE = """
................
................
.....ssssss.....
.....s....s.....
.rrrrrrrrrrrrrr.
.rRRRRRRRRRRRRr.
.rRRRRggggRRRRr.
.rSSSSgwwgSSSSr.
.rRRRRgwwgRRRRr.
.rRRRRggggRRRRr.
.rRRRRRRRRRRRRr.
.rRRRRRRRRRRRRr.
.rrrrrrrrrrrrrr.
................
................
................"""

NANO_CORE = """
................
................
....ssssssss....
...sggggggggs...
..sgccccccccgs..
..sgcwwwwwwcgs..
..sgcwWWWWwcgs..
...sgcwWWwcgs...
...sgcwWWwcgs...
....sgcwwcgs....
....sgccccgs....
.....sggggs.....
......ssss......
................
................
................"""

TRIANGLE_CORE = """
................
................
.ssssssssssssss.
.scccccccccccc s
..scwwwwwwwwcs..
..scwWWWWWWwcs..
...scwWWWWwcs...
...scwWWWWwcs...
....scwWWwcs....
....scwWWwcs....
.....scwwcs.....
.....sccccs.....
......sccs......
.......ss.......
................
................"""

NANITES = """
................
.....RR.........
....RrrR...gg...
....RrrR..gGGg..
.....RR...gGGg..
..RR.......gg...
.RrrR..RRR......
.RrrR.RrwrR.....
..RR..RwWwR..RR.
......RrwrR.RrrR
...gg..RRR..RrrR
..gGGg.......RR.
..gGGg..RR......
...gg..RrrR.....
.......RrrR.....
........RR......"""

BRACELET = """
................
................
...ssssss.......
..sSSSSSSs......
.sSs....sSs.....
.sS......Sssss..
.sS......SSSSSs.
.scc....ccS..sSs
.sww....wwS...Ss
.scc....ccS...Ss
.sSs....sSs..sSs
..sSSSSSSScc.cc.
...ssssssswwsww.
.........sccscc.
..........ssss..
................"""

IMPLANT = """
................
............ss..
...........sSs..
..........sSs...
.........bbs....
........bcb.....
.......bcwb.....
......bcwb......
.....bcwb.......
....bcwb........
....bcb.........
...sbb..........
..ss............
.sS.............
.s..............
................"""

MISSILE = """
................
................
.............rr.
...........rrrr.
..........rrrr..
.........sRrr...
........sSSs....
.......sSSs.....
......sSSs......
...rrsSSs.......
...rrSSs........
....rrs.........
...o.rrr........
..ooo.rr........
..yo............
................"""


def item_icons():
    metal = {"s": GUNMETAL, "S": SILVER, "c": GLOW_EDGE, "w": GLOW, "W": WHITE, "r": (120, 20, 24), "R": (168, 28, 32),
             "g": (222, 168, 58), "G": (246, 206, 110), "b": (120, 150, 170), "o": (240, 128, 40), "y": (250, 206, 80)}
    icon("mark_5_capsule", SUITCASE, {**metal, "S": (200, 208, 216)})
    icon("mark_50_capsule", NANO_CORE, {**metal, "g": (168, 28, 32)})
    icon("mark_85_capsule", NANO_CORE, metal)
    icon("new_element_core", TRIANGLE_CORE.replace(" s", ".."[:1] + "s").replace("cccccccccccc.s", "ccccccccccccs."), metal)
    icon("nanites", NANITES, metal)
    icon("bracelets", BRACELET, metal)
    icon("subdermal_implants", IMPLANT, metal)
    icon("micro_missile", MISSILE, metal)
    for name in ("mark_5_capsule", "mark_50_capsule", "mark_85_capsule", "new_element_core", "nanites", "bracelets",
                 "subdermal_implants", "micro_missile"):
        write_json(f"models/item/{name}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"legacyheroes:item/{name}"},
        })


def stormbreaker():
    blade = Canvas(16, 16, 80, (132, 142, 156))
    blade.rect(0, 0, 3, 16, (206, 216, 226))
    blade.rect(3, 0, 1, 16, (92, 102, 116))
    for x, y in ((7, 4), (8, 5), (9, 6), (10, 7), (9, 8), (8, 9), (7, 10), (6, 7), (12, 3), (12, 11)):
        blade.set(x, y, (92, 206, 240))
    blade.save("textures/item/stormbreaker_blade.png")
    wood = Canvas(16, 32, 81)
    for y in range(32):
        for x in range(16):
            grain = (x * 5 + y // 3) % 7
            wood.set(x, y, shade((112, 78, 46), grain * 5 - 16 + (10 if (x + y) % 11 == 0 else 0)))
    wood.save("textures/item/stormbreaker_wood.png", 32)

    def element(start, end, texture, uv=(0, 0, 16, 16)):
        return {"from": start, "to": end, "faces": {
            name: {"uv": list(uv), "texture": f"#{texture}"} for name in ("north", "south", "east", "west", "up", "down")
        }}

    wood_uv = (0, 0, 4, 16)
    hand = {"rotation": [0, -90, 25], "translation": [1.1, 3.4, 0.6], "scale": [0.62, 0.62, 0.62]}
    held = {"rotation": [0, 90, 0], "translation": [0, 5, 1], "scale": [1.0, 1.0, 1.0]}
    write_json("models/item/stormbreaker.json", {
        "credit": "Legacy of Heroes",
        "textures": {"blade": "legacyheroes:item/stormbreaker_blade", "wood": "legacyheroes:item/stormbreaker_wood",
                     "particle": "legacyheroes:item/stormbreaker_blade"},
        "elements": [
            element([7.2, -6, 7.2], [8.8, 6, 8.8], "wood", wood_uv),
            element([6.8, 6, 7], [8.6, 15, 9], "wood", wood_uv),
            element([8.4, 13, 7.1], [9.6, 19, 8.9], "wood", wood_uv),
            element([6.4, 10, 6.6], [9.8, 12, 9.4], "wood", wood_uv),
            # Lama: tre piastre che si allargano verso il filo
            element([1, 9, 7.3], [7, 16, 8.7], "blade"),
            element([-1.5, 7.5, 7.5], [1, 17.5, 8.5], "blade"),
            element([-2.6, 6, 7.75], [-1.5, 19, 8.25], "blade", (0, 0, 3, 16)),
            # Testa a martello sul lato opposto
            element([9.6, 9.5, 6.2], [14, 15.5, 9.8], "blade", (4, 0, 16, 16)),
        ],
        "display": {
            "thirdperson_righthand": held, "thirdperson_lefthand": held,
            "firstperson_righthand": hand, "firstperson_lefthand": hand,
            "gui": {"rotation": [20, -30, -40], "translation": [0.5, -1.5, 0], "scale": [0.66, 0.66, 0.66]},
            "ground": {"translation": [0, 3, 0], "scale": [0.6, 0.6, 0.6]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, -2, 0], "scale": [0.8, 0.8, 0.8]},
        },
    })


GANTRY_LINKS = ((), ("south",), ("north",), ("north", "south"), ("east",), ("west",), ("east", "west"))


def gantry_floor(north, south):
    """Un modulo da 96x96 pixel lungo l'asse nord-sud. Sui lati uniti il bordo sparisce e la corsia prosegue."""
    steel, dark, yellow = (74, 82, 94), (38, 44, 53), (214, 164, 40)
    single = not north and not south
    floor = Canvas(96, 96, 92, steel)
    # Le ombre ai bordi del foglio farebbero vedere la giunta fra un modulo e l'altro
    for y in (*range(0, 3), *range(93, 96)):
        for x in range(96):
            floor.set(x, y, shade(steel, floor.random.randint(-4, 4)))
    for line in (32, 63):
        for start in (6, 66):
            floor.rect(start, line, 24, 1, shade(steel, -40))
            floor.rect(start, line + 1, 24, 1, shade(steel, 20))
        if single:
            for start in (6, 66):
                floor.rect(line, start, 1, 24, shade(steel, -40))
                floor.rect(line + 1, start, 1, 24, shade(steel, 20))
    for x in (9, 86):
        for y in (9, 38, 57, 86):
            floor.rect(x, y, 2, 2, shade(steel, -50))
            floor.set(x, y, shade(steel, 60))

    def lane(margin):
        """La forma della corsia: un cerchio che si allunga verso i lati uniti."""
        top, bottom = 48 if not north else -30, 48 if not south else 126
        for y in range(96):
            for x in range(96):
                nearest = min(max(y + 0.5, top), bottom)
                yield x, y, math.hypot(x + 0.5 - 48, y + 0.5 - nearest) - margin

    for x, y, distance in lane(25):
        if distance <= 1.5:
            floor.set(x, y, shade(steel, -52) if distance > 0 else dark if distance > -2 else shade((52, 60, 71), floor.random.randint(-3, 3)))
    if single:
        floor.disc((48, 48), 15, (30, 92, 118), 13)
        floor.disc((48, 48), 12, (62, 71, 83))
        for angle in range(0, 360, 30):
            x = 48 + 19 * math.cos(math.radians(angle))
            y = 48 + 19 * math.sin(math.radians(angle))
            floor.rect(int(x - 1), int(y - 1), 3, 3, (30, 35, 42))
            floor.set(int(x), int(y), GLOW_EDGE)
        for x in (42, 50):
            floor.rect(x, 43, 5, 11, (36, 42, 50))
            floor.rect(x + 1, 44, 3, 5, (46, 54, 64))
            floor.rect(x, 50, 5, 1, (74, 84, 96))
    else:
        # Lamiera mandorlata, giunti ogni 32 pixel e frecce che scorrono da un modulo all'altro
        first, last = 0 if north else 30, 96 if south else 66
        for y in range(first, last):
            for x in range(36, 60):
                if (x + y) % 6 == 0 and (x // 6 + y // 6) % 2 == 0 or (x - y) % 6 == 0 and (x // 6 + y // 6) % 2 == 1:
                    floor.set(x, y, (72, 82, 95))
            for x in (30, 65):
                floor.set(x, y, (28, 33, 40))
                if y % 8 in (3, 4):
                    floor.set(x, y, GLOW_EDGE)
        for y in range(first, last):
            if y % 32 == 0:
                floor.rect(33, y, 30, 1, (34, 40, 48))
                floor.rect(33, y + 1, 30, 1, (82, 93, 107))
        for base in (15, 47, 79):
            if first <= base - 5 and base + 5 <= last:
                for step in range(5):
                    for side in (-1, 1):
                        floor.rect(47 + side * step + (1 if side > 0 else 0), base - 4 + step, 1, 3, (30, 92, 118))
    # Le quattro botole da cui escono i bracci
    for cx in (16, 80):
        for cy in (16, 80):
            floor.rect(cx - 10, cy - 10, 20, 20, shade(steel, -50))
            floor.rect(cx - 9, cy - 9, 18, 18, (58, 66, 78))
            floor.rect(cx - 9, cy - 9, 18, 1, (96, 106, 120))
            floor.rect(cx - 1, cy - 9, 2, 18, (24, 28, 34))
            for dx in (-7, 4):
                floor.rect(cx + dx, cy - 2, 3, 4, yellow)
                floor.rect(cx + dx, cy, 3, 1, shade(yellow, -60))
            for dx, dy in ((-9, -9), (7, -9), (-9, 7), (7, 7)):
                floor.rect(cx + dx, cy + dy, 2, 2, (30, 35, 42))
    # Strisce di sicurezza solo sui lati liberi, con il motivo che continua da un modulo all'altro
    for index in range(96):
        for depth in range(6):
            edges = [(depth, index), (95 - depth, index)]
            if not north:
                edges.append((index, depth))
            if not south:
                edges.append((index, 95 - depth))
            for x, y in edges:
                stripe = yellow if (x + y) // 6 % 2 == 0 else (30, 33, 39)
                floor.set(x, y, shade(steel, -46) if depth == 5 else shade(stripe, floor.random.randint(-7, 7)))
    return floor


def gantry():
    """La pedana di vestizione, da uno a quattro moduli, più i bracci mobili."""
    steel, dark, yellow = (74, 82, 94), (38, 44, 53), (214, 164, 40)
    for links in GANTRY_LINKS:
        along_x = "east" in links or "west" in links
        # Per la direzione est-ovest si gira lo stesso disegno: il nord diventa l'ovest
        image = gantry_floor("north" in links or "west" in links, "south" in links or "east" in links).image
        if along_x:
            image = image.transpose(Image.TRANSPOSE)
        name = "_".join(links) or "single"
        for part in range(9):
            left, top_edge = part % 3 * 32, part // 3 * 32
            save_image(image.crop((left, top_edge, left + 32, top_edge + 32)), f"textures/block/gantry/{name}_{part}.png")
    save_image(gantry_floor(False, False).image.resize((64, 64), Image.LANCZOS), "textures/block/suit_gantry_item.png")

    side = Canvas(16, 16, 94, steel)
    side.rect(0, 0, 16, 1, shade(steel, 34))
    side.rect(0, 3, 16, 1, shade(steel, -50))
    for x in range(0, 16, 4):
        side.rect(x, 1, 2, 2, (30, 34, 41))
    side.save("textures/block/suit_gantry_side.png")

    # Bracci: sei materiali in zone da 24 unità, da cui SuitGantryRenderer ritaglia ogni scatola
    skin = Canvas(128, 128, 95)

    def material(u, v, width, height, color, grain=5, streaks=0, wear=None, bands=None):
        """Superficie spazzolata: righe lungo il pezzo, graffi e zone consumate dall'uso."""
        for x in range(u, u + width):
            line = skin.random.randint(-grain, grain)
            for y in range(v, v + height):
                tone = shade(color, line + skin.random.randint(-grain, grain))
                if bands and (y - v) % bands[0] < bands[1]:
                    tone = shade(tone, bands[2])
                if wear and skin.random.random() < 0.05:
                    tone = wear
                skin.set(x, y, tone)
        for _ in range(streaks):
            x, y = u + skin.random.randrange(width), v + skin.random.randrange(height - 6)
            skin.rect(x, y, 1, skin.random.randint(2, 6), shade(color, 44))

    material(0, 0, 48, 48, (226, 170, 38), 5, 14, (150, 118, 52), (12, 1, -60))
    material(48, 0, 48, 48, (128, 138, 152), 6, 18, None, (10, 1, -46))
    material(0, 48, 48, 48, (44, 50, 60), 5, 10, (78, 86, 98), (8, 1, -18))
    material(48, 48, 48, 48, (24, 26, 31), 3, 0, None, (3, 1, 26))
    material(96, 0, 32, 48, (206, 216, 226), 9, 12, None, (14, 1, -70))
    material(96, 48, 32, 48, (196, 122, 62), 7, 10, None, (4, 1, -50))
    skin.save("textures/entity/gantry_arm.png")


def bifrost_runes():
    """Il cerchio di rune, in bianco: il gioco lo colora mentre si raffredda."""
    size, half = 1024, 512
    image = Image.new("RGBA", (size, size), (255, 255, 255, 0))
    draw = ImageDraw.Draw(image)

    def circle(radius, width):
        draw.ellipse([half - radius, half - radius, half + radius, half + radius], outline=(255, 255, 255, 255), width=width)

    def point(radius, degrees):
        angle = math.radians(degrees)
        return half + radius * math.cos(angle), half + radius * math.sin(angle)

    for radius, width in ((496, 14), (470, 6), (372, 10), (240, 8), (120, 12)):
        circle(radius, width)
    # Rune: aste verticali con uno o due tratti obliqui, tutte diverse
    choices = random.Random(9)
    for index in range(24):
        degrees = index * 15
        draw.line([point(388, degrees), point(454, degrees)], fill="white", width=11)
        for _ in range(choices.choice((1, 2))):
            base = choices.choice((392, 412, 432))
            draw.line([point(base, degrees), point(base + 20, degrees + choices.choice((-4.5, 4.5)))], fill="white", width=9)
    # Intreccio: due stelle a otto punte sfalsate
    for offset, inner in ((0, 240), (22.5, 250)):
        for index in range(8):
            start = offset + index * 45
            draw.line([point(366, start), point(inner, start + 22.5)], fill="white", width=8)
            draw.line([point(inner, start + 22.5), point(366, start + 45)], fill="white", width=8)
    for index in range(8):
        draw.line([point(120, index * 45), point(240, index * 45)], fill="white", width=8)
        draw.line([point(120, index * 45), point(240, index * 45 + 45)], fill="white", width=6)
    glow = image.filter(ImageFilter.GaussianBlur(14))
    glow.putalpha(glow.getchannel("A").point(lambda value: value * 6 // 10))
    glow.alpha_composite(image)
    save_image(glow.resize((128, 128), Image.LANCZOS), "textures/effect/bifrost_runes.png")


def machines():
    panel = Canvas(16, 16, 90, (54, 62, 74))
    panel.rect(1, 1, 14, 1, shade((54, 62, 74), 22))
    panel.rect(2, 4, 12, 6, (16, 26, 34))
    for x in range(3, 13, 2):
        panel.rect(x, 9 - (x * 3) % 5, 1, 1 + (x * 3) % 5, GLOW_EDGE)
    panel.rect(2, 12, 3, 1, (222, 168, 58))
    panel.rect(6, 12, 8, 1, (90, 104, 118))
    panel.save("textures/block/suit_fabricator_side.png")

    top = Canvas(16, 16, 91, (62, 72, 84))
    top.rect(2, 2, 12, 12, (18, 30, 40))
    for y in range(3, 14, 3):
        top.rect(2, y, 12, 1, (36, 92, 114))
        top.rect(y, 2, 1, 12, (36, 92, 114))
    # Sagoma di un casco nell'ologramma
    top.rect(5, 4, 6, 7, GLOW_EDGE)
    top.rect(6, 11, 4, 1, GLOW_EDGE)
    top.rect(6, 7, 1, 1, WHITE)
    top.rect(9, 7, 1, 1, WHITE)
    top.save("textures/block/suit_fabricator_top.png")

    gantry()

    casing = "legacyheroes:block/arc_reactor_casing"
    sides = ("north", "south", "east", "west", "up", "down")

    def box(start, end, texture, up=None):
        width, height, depth = (min(16, abs(end[i] - start[i])) for i in range(3))
        spans = {"north": (width, height), "south": (width, height), "east": (depth, height), "west": (depth, height),
                 "up": (width, depth), "down": (width, depth)}
        faces = {name: {"uv": [0, 0, *spans[name]], "texture": f"#{up if up and name == 'up' else texture}"} for name in sides}
        return {"from": start, "to": end, "faces": faces}

    write_json("models/block/suit_fabricator.json", {
        "parent": "minecraft:block/block",
        "textures": {"casing": casing, "side": "legacyheroes:block/suit_fabricator_side",
                     "top": "legacyheroes:block/suit_fabricator_top", "particle": casing},
        "elements": [
            box([1, 0, 1], [15, 3, 15], "casing"),
            box([2, 3, 2], [14, 12, 14], "side"),
            box([0, 12, 0], [16, 16, 16], "casing", up="top"),
        ],
    })
    gantry_models(box, casing)
    suit_case(box)
    for name in ("suit_fabricator",):
        write_json(f"blockstates/{name}.json", {"variants": {"": {"model": f"legacyheroes:block/{name}"}}})
        write_json(f"models/item/{name}.json", {"parent": f"legacyheroes:block/{name}"})


def rotated(element, axis, angle, origin):
    return {**element, "rotation": {"origin": origin, "axis": axis, "angle": angle}}


def gantry_models(box, casing):
    side_texture = "legacyheroes:block/suit_gantry_side"
    multipart = []
    for links in GANTRY_LINKS:
        name = "_".join(links) or "single"
        for part in range(9):
            write_json(f"models/block/gantry/{name}_{part}.json", {
                "parent": "minecraft:block/block",
                "textures": {"side": side_texture, "top": f"legacyheroes:block/gantry/{name}_{part}", "particle": casing},
                "elements": [box([0, 0, 0], [16, 4, 16], "side", up="top")],
            })
            sides = {side: str(side in links).lower() for side in ("north", "south", "east", "west")}
            multipart.append({"when": {"part": str(part), **sides}, "apply": {"model": f"legacyheroes:block/gantry/{name}_{part}"}})
    write_json("blockstates/suit_gantry.json", {"multipart": multipart})

    # Nello zaino: la pedana con quattro bracci sottili che stanno montando un casco
    elements = [box([0, 0, 0], [16, 1.6, 16], "side", up="top")]
    for x in (3.4, 12.6):
        for z, turn in ((3.0, 22.5), (13.0, -22.5)):
            elements.append(box([x - 1.1, 1.6, z - 1.1], [x + 1.1, 2.5, z + 1.1], "dark"))
            elements.append(rotated(box([x - 0.45, 2.3, z - 0.45], [x + 0.45, 9.2, z + 0.45], "yellow"), "z", 22.5 if x < 8 else -22.5, [x, 2.3, z]))
            elbow_x = x + (-2.6 if x < 8 else 2.6)
            elements.append(box([elbow_x - 0.75, 8.0, z - 0.75], [elbow_x + 0.75, 9.5, z + 0.75], "dark"))
            inward = 1 if x < 8 else -1
            forearm = box([min(elbow_x, elbow_x + inward * 6.4), 8.4, z - 0.32], [max(elbow_x, elbow_x + inward * 6.4), 9.1, z + 0.32], "steel")
            elements.append(rotated(forearm, "y", turn * inward * -1, [elbow_x, 8.7, z]))
    # Il casco sospeso al centro
    elements += [
        box([5.6, 6.6, 5.8], [10.4, 11.4, 10.2], "red"),
        box([6.0, 6.2, 5.3], [10.0, 9.6, 6.0], "gold"),
        box([6.5, 8.5, 5.15], [7.6, 9.0, 5.4], "glow"),
        box([8.4, 8.5, 5.15], [9.5, 9.0, 5.4], "glow"),
        box([5.2, 7.4, 7.0], [5.7, 9.4, 9.0], "gold"),
        box([10.3, 7.4, 7.0], [10.8, 9.4, 9.0], "gold"),
    ]
    paints = {"yellow": (226, 170, 38), "steel": (150, 160, 174), "dark": (44, 50, 60), "red": (176, 26, 30), "gold": (226, 172, 62)}
    for seed, (name, color) in enumerate(paints.items()):
        Canvas(16, 16, 120 + seed, color).save(f"textures/block/paint_{name}.png")
    glow = Canvas(16, 16, 130)
    glow.rect(0, 0, 16, 16, (214, 250, 255))
    glow.save("textures/block/paint_glow.png")
    write_json("models/item/suit_gantry.json", {
        "parent": "minecraft:block/block",
        "textures": {"side": side_texture, "top": "legacyheroes:block/suit_gantry_item", "particle": casing,
                     **{name: f"legacyheroes:block/paint_{name}" for name in (*paints, "glow")}},
        "elements": elements,
        "display": {
            "gui": {"rotation": [28, 215, 0], "translation": [0, 0.4, 0], "scale": [0.68, 0.68, 0.68]},
            "ground": {"translation": [0, 3, 0], "scale": [0.35, 0.35, 0.35]},
            "fixed": {"scale": [0.6, 0.6, 0.6]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.42, 0.42, 0.42]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.42, 0.42, 0.42]},
        },
    })


def suit_case(box):
    """Teca della sala delle armature: base e tettuccio luminosi, montanti sottili, schienale tecnico e vetri laterali."""
    frame_color, back_color = (72, 80, 92), (30, 36, 45)
    Canvas(16, 16, 110, frame_color).save("textures/block/suit_case_frame.png")
    base = Canvas(32, 32, 111, (54, 61, 72))
    base.disc((16, 16), 13.5, (28, 33, 40))
    base.disc((16, 16), 12.2, (120, 214, 244), 11.2)
    base.disc((16, 16), 10.4, (66, 75, 88))
    for angle in range(0, 360, 45):
        base.rect(int(15 + 8 * math.cos(math.radians(angle))), int(15 + 8 * math.sin(math.radians(angle))), 2, 2, (36, 42, 51))
    base.save("textures/block/suit_case_base.png")

    for half in ("lower", "upper"):
        back = Canvas(32, 32, 112, back_color)
        for x in (3, 28):
            back.rect(x, 0, 1, 32, (120, 214, 244))
        for y in range(3, 32, 7):
            back.rect(6, y, 20, 5, shade(back_color, 9))
            back.rect(6, y + 4, 20, 1, shade(back_color, -12))
            back.rect(7 + (y * 5) % 9, y + 2, 4 + y % 5, 1, (70, 128, 152))
        if half == "upper":
            back.disc((16, 15), 6.5, (58, 68, 82))
            back.disc((16, 15), 5.2, (120, 214, 244), 4.2)
            back.disc((16, 15), 2.2, (214, 246, 255))
        back.save(f"textures/block/suit_case_back_{half}.png")

    glass = Image.new("RGBA", (32, 32), (176, 224, 240, 34))
    for y in range(32):
        for x in range(32):
            if (x + y) % 32 in (6, 7, 8, 12):
                glass.putpixel((x, y), (235, 250, 255, 82))
            if x in (0, 31):
                glass.putpixel((x, y), (205, 240, 250, 120))
    save_image(glass, "textures/block/suit_case_glass.png")

    textures = {name: f"legacyheroes:block/suit_case_{name}" for name in ("frame", "base", "glass")}

    def posts(bottom, top):
        return [box([x, bottom, z], [x + 1.2, top, z + 1.2], "frame") for x in (0, 14.8) for z in (0, 14.8)]

    def panes(bottom, top):
        parts = []
        for x in (0.4, 15.2):
            parts.append({"from": [x, bottom, 1.2], "to": [x + 0.4, top, 14.8], "faces": {
                name: {"uv": [0, 0, 16, 16], "texture": "#glass"} for name in ("east", "west")}})
        return parts

    def lower(shift=0.0):
        return [
            box([0, shift, 0], [16, 3 + shift, 16], "frame", up="base"),
            *posts(3 + shift, 16 + shift),
            box([1.2, 3 + shift, 14.6], [14.8, 16 + shift, 15.6], "back_lower"),
            *panes(3 + shift, 16 + shift),
        ]

    def upper(shift=0.0):
        return [
            box([0, 13.4 + shift, 0], [16, 16 + shift, 16], "frame"),
            box([1, 12.9 + shift, 1], [15, 13.4 + shift, 15], "base"),
            *posts(shift, 13.4 + shift),
            box([1.2, shift, 14.6], [14.8, 13.4 + shift, 15.6], "back_upper"),
            *panes(shift, 13.4 + shift),
        ]

    for half, elements in (("lower", lower()), ("upper", upper())):
        write_json(f"models/block/suit_case_{half}.json", {
            "parent": "minecraft:block/block", "render_type": "minecraft:translucent", "ambientocclusion": False,
            "textures": {**textures, f"back_{half}": f"legacyheroes:block/suit_case_back_{half}", "particle": textures["frame"]},
            "elements": elements,
        })
    write_json("blockstates/suit_case.json", {"variants": {
        f"facing={facing},half={half}": {"model": f"legacyheroes:block/suit_case_{half}", **({"y": turn} if turn else {})}
        for facing, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270)) for half in ("lower", "upper")}})
    # Nello zaino la teca intera, con una piccola Mark III dentro
    figure = [
        box([6, 3, 7], [7.8, 10, 9], "red"), box([8.2, 3, 7], [10, 10, 9], "red"),
        box([5.6, 10, 6.6], [10.4, 17, 9.4], "red"), box([6.8, 14, 6.3], [9.2, 15.8, 6.7], "gold"),
        box([7.4, 14.4, 6.1], [8.6, 15.4, 6.4], "glow"),
        box([3.6, 10, 6.9], [5.4, 17, 9.1], "gold"), box([10.6, 10, 6.9], [12.4, 17, 9.1], "gold"),
        box([5.9, 17.4, 6.2], [10.1, 21.4, 9.8], "red"), box([6.3, 17.6, 5.9], [9.7, 20.6, 6.3], "gold"),
        box([6.7, 19.4, 5.8], [7.7, 19.9, 6.0], "glow"), box([8.3, 19.4, 5.8], [9.3, 19.9, 6.0], "glow"),
    ]
    display = {
        "gui": {"rotation": [18, 215, 0], "translation": [0, -4.2, 0], "scale": [0.5, 0.5, 0.5]},
        "ground": {"translation": [0, 2, 0], "scale": [0.25, 0.25, 0.25]},
        "fixed": {"translation": [0, -4, 0], "scale": [0.45, 0.45, 0.45]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 0], "scale": [0.3, 0.3, 0.3]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -3, 0], "scale": [0.32, 0.32, 0.32]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -3, 0], "scale": [0.32, 0.32, 0.32]},
    }
    write_json("models/item/suit_case.json", {
        "parent": "minecraft:block/block", "render_type": "minecraft:translucent",
        "textures": {**textures, "back_lower": "legacyheroes:block/suit_case_back_lower", "back_upper": "legacyheroes:block/suit_case_back_upper",
                     "red": "legacyheroes:block/paint_red", "gold": "legacyheroes:block/paint_gold", "glow": "legacyheroes:block/paint_glow",
                     "particle": textures["frame"]},
        "elements": [*lower(), *figure, *upper(16.0)], "display": display,
    })


def generate(numbers=()):
    for mark in MARKS:
        if not numbers or mark["number"] in numbers:
            build_mark(mark)
    if not numbers:
        ability_icons()
        hud()
        item_icons()
        stormbreaker()
        machines()
        bifrost_runes()


if __name__ == "__main__":
    generate([int(argument) for argument in sys.argv[1:]])
