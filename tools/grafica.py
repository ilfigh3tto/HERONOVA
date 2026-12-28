"""Genera modelli geo, animazioni e texture iniziali della mod.

ATTENZIONE: rilanciandolo si sovrascrivono i file, comprese le modifiche fatte in Blockbench.
Uso: python tools/grafica.py   (richiede Pillow). Le armature di Iron Man sono in grafica_mark.py
"""
import json
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/legacyheroes"
TEXTURE_SIZE = 128
# Pixel reali per ogni pixel del modello: 2 = dettaglio doppio rispetto a Minecraft
DENSITY = 2

RED = (158, 24, 28)
DARK_RED = (104, 14, 20)
GOLD = (222, 168, 58)
GUNMETAL = (62, 68, 78)
BLACK = (30, 32, 38)
SILVER = (178, 188, 200)
NAVY = (38, 48, 70)
CAPE = (166, 20, 30)
LEATHER = (104, 68, 42)
GLOW = (190, 248, 255)
GLOW_EDGE = (92, 206, 240)


def shade(color, amount):
    return tuple(max(0, min(255, round(channel + amount))) for channel in color[:3])


class Face:
    """Una faccia di un cubo: (0, 0) in alto a sinistra guardandola di fronte."""

    def __init__(self, texture, x, y, width, height):
        self.texture = texture
        self.x = x
        self.y = y
        self.width = width
        self.height = height

    def set(self, x, y, color, glow=False):
        if 0 <= x < self.width and 0 <= y < self.height:
            density = getattr(self.texture, "density", 1)
            left, top = (self.x + x) * density, (self.y + y) * density
            box = (left, top, left + density, top + density)
            self.texture.image.paste((*color[:3], 255), box)
            self.texture.glow.paste((*color[:3], 255) if glow else (0, 0, 0, 0), box)

    def detail(self, rivets=True):
        """Rifinitura alla risoluzione piena: giunti scuri fra colori diversi, bordi lucidi, grana, rivetti."""
        density = self.texture.density
        image, glow = self.texture.image, self.texture.glow
        left, top = self.x * density, self.y * density
        width, height = self.width * density, self.height * density
        source = image.crop((left, top, left + width, top + height)).load()
        lights = glow.crop((left, top, left + width, top + height)).load()

        def differs(x, y, other_x, other_y):
            if not (0 <= other_x < width and 0 <= other_y < height):
                return False
            first, second = source[x, y], source[other_x, other_y]
            return sum(abs(a - b) for a, b in zip(first[:3], second[:3])) > 70

        for y in range(height):
            for x in range(width):
                if lights[x, y][3]:
                    continue
                amount = self.texture.random.uniform(-3.5, 3.5)
                if differs(x, y, x + 1, y) or differs(x, y, x, y + 1):
                    amount -= 30
                elif differs(x, y, x - 1, y) or differs(x, y, x, y - 1):
                    amount += 16
                if width > 4 and height > 4:
                    amount += 14 if y == 0 or x == 0 else -18 if y == height - 1 or x == width - 1 else 0
                image.putpixel((left + x, top + y), (*shade(source[x, y], amount), 255))
        if rivets and self.width >= 4 and self.height >= 4:
            for x in (2, width - 3):
                for y in (2, height - 3):
                    if not lights[x, y][3] and not lights[x, y - 1][3]:
                        image.putpixel((left + x, top + y), (*shade(source[x, y], -40), 255))
                        image.putpixel((left + x, top + y - 1), (*shade(source[x, y - 1], 30), 255))

    def plate(self, groove=True, symmetric=False, wear=True):
        """Piastra d'armatura alla risoluzione piena: spigoli smussati, luce che scende, scanalature, viti e graffi sugli spigoli."""
        density = self.texture.density
        image, glow = self.texture.image, self.texture.glow
        choice = self.texture.random
        left, top = self.x * density, self.y * density
        width, height = self.width * density, self.height * density
        box = (left, top, left + width, top + height)
        source = image.crop(box).load()
        lights = glow.crop(box).load()
        amounts = [[0.0] * width for _ in range(height)]

        def differs(x, y, other_x, other_y):
            if not (0 <= other_x < width and 0 <= other_y < height):
                return False
            return sum(abs(a - b) for a, b in zip(source[x, y][:3], source[other_x, other_y][:3])) > 60

        for y in range(height):
            for x in range(width):
                amount = 9 - 18 * y / max(1, height - 1)
                amount += (((x // 2) * 7 + (y // 2) * 13 + self.x) % 5 - 2) * 0.9
                edge = min(x, y)
                far = min(width - 1 - x, height - 1 - y)
                if width > 6 and height > 6:
                    amount += 26 if edge == 0 else 12 if edge == 1 else 0
                    amount -= 30 if far == 0 else 13 if far == 1 else 0
                if differs(x, y, x + 1, y) or differs(x, y, x, y + 1):
                    amount -= 42
                elif differs(x, y, x - 1, y) or differs(x, y, x, y - 1):
                    amount += 24
                amounts[y][x] = amount

        def cut(points):
            """Una scanalatura spezzata: scura, con il bordo inferiore che prende luce."""
            for (x0, y0), (x1, y1) in zip(points, points[1:]):
                steps = max(abs(x1 - x0), abs(y1 - y0), 1)
                for step in range(steps + 1):
                    x, y = round(x0 + (x1 - x0) * step / steps), round(y0 + (y1 - y0) * step / steps)
                    for column in ((x, width - 1 - x) if symmetric else (x,)):
                        if 2 <= column < width - 2 and 2 <= y < height - 2:
                            amounts[y][column] = min(amounts[y][column], 0) - 36
                            if y + 1 < height - 1:
                                amounts[y + 1][column] += 15

        if groove and self.width >= 4 and self.height >= 4:
            half = width // 2 if symmetric else width
            kind = choice.randrange(4)
            level = round(height * choice.uniform(0.3, 0.65))
            if kind == 0:
                cut([(2, level), (half // 2, level), (min(half - 2, half // 2 + 3), level + 3), (half - 2, level + 3)])
            elif kind == 1:
                cut([(half // 2, 2), (half // 2, level), (half - 2, min(height - 3, level + half // 2))])
            elif kind == 2:
                cut([(3, height - 5), (3 + (half - 6) // 3, level), (half - 3, level)])
            else:
                cut([(2, level), (half - 2, level)])
                cut([(half // 2, level), (half // 2, height - 3)])
            for x, y in ((4, 4), (4, height - 5)):
                for column in ((x, width - 1 - x)):
                    if 0 < y < height - 1 and 0 < column < width - 1 and not lights[column, y][3]:
                        amounts[y][column] -= 48
                        amounts[y - 1][column] += 26
        # Lo smalto consumato sugli spigoli
        for _ in range((width + height) // 14 if wear else 0):
            x = choice.randrange(width)
            y = choice.choice((0, 1, height - 1))
            for step in range(choice.randrange(1, 4)):
                if x + step < width:
                    amounts[y][x + step] += 22
        for y in range(height):
            for x in range(width):
                if not lights[x, y][3]:
                    image.putpixel((left + x, top + y), (*shade(source[x, y], amounts[y][x]), 255))

    def polygon(self, points, color, glow=False):
        """Poligono con coordinate in unità del modello, disegnato alla risoluzione piena."""
        density = self.texture.density
        spots = [((self.x + x) * density, (self.y + y) * density) for x, y in points]
        ImageDraw.Draw(self.texture.image).polygon(spots, fill=(*color[:3], 255))
        ImageDraw.Draw(self.texture.glow).polygon(spots, fill=(*color[:3], 255) if glow else (0, 0, 0, 0))

    def stroke(self, points, color, width=1, glow=False):
        density = self.texture.density
        spots = [((self.x + x) * density, (self.y + y) * density) for x, y in points]
        ImageDraw.Draw(self.texture.image).line(spots, fill=(*color[:3], 255), width=width, joint="curve")
        if glow:
            ImageDraw.Draw(self.texture.glow).line(spots, fill=(*color[:3], 255), width=width, joint="curve")

    def pixel(self, x, y, color, glow=False):
        """Un solo pixel alla risoluzione piena, per i dettagli più fini: ragnatele, cuciture, vene."""
        density = self.texture.density
        if 0 <= x < self.width * density and 0 <= y < self.height * density:
            spot = (self.x * density + x, self.y * density + y)
            self.texture.image.putpixel(spot, (*color[:3], 255))
            self.texture.glow.putpixel(spot, (*color[:3], 255) if glow else (0, 0, 0, 0))

    def color_at(self, x, y):
        density = self.texture.density
        return self.texture.image.getpixel((self.x * density + x, self.y * density + y))[:3]

    def rect(self, x, y, width, height, color, glow=False):
        for row in range(y, y + height):
            for column in range(x, x + width):
                self.set(column, row, color, glow)

    def metal(self, color, contrast=16):
        """Tinta metallica: luce in alto, ombra in basso, bordi smussati."""
        for row in range(self.height):
            for column in range(self.width):
                vertical = contrast * (0.5 - row / max(1, self.height - 1)) if self.height > 1 else 0
                amount = vertical + self.texture.random.uniform(-4, 4)
                if self.height > 2 and row == 0 or self.width > 3 and column == 0:
                    amount += 16
                if self.height > 2 and row == self.height - 1 or self.width > 3 and column == self.width - 1:
                    amount -= 20
                self.set(column, row, shade(color, amount))

    def scales(self, color):
        """Maglia a scaglie."""
        for row in range(self.height):
            for column in range(self.width):
                offset = (column + (row // 2) % 2) % 2
                amount = 14 if row % 2 == 0 and offset == 0 else -12 if row % 2 else 0
                self.set(column, row, shade(color, amount + self.texture.random.uniform(-3, 3)))

    def weave(self, color):
        """Tessuto elastico: tinta quasi piana, un poco più scura in basso e sui bordi."""
        for row in range(self.height):
            for column in range(self.width):
                side = abs(column - (self.width - 1) / 2) / max(1, self.width / 2)
                self.set(column, row, shade(color, 7 - 14 * row / max(1, self.height - 1) - 9 * side * side + self.texture.random.uniform(-2, 2)))

    def flesh(self, color):
        """Pelle tesa sui muscoli: volume tondo, luce in alto al centro."""
        for row in range(self.height):
            for column in range(self.width):
                side = abs(column - (self.width - 1) / 2) / max(1, self.width / 2)
                height = row / max(1, self.height - 1)
                self.set(column, row, shade(color, 20 - 30 * height - 24 * side ** 2 + self.texture.random.uniform(-4, 4)))

    def cloth(self, color):
        """Tessuto con pieghe verticali."""
        folds = [0, 9, 14, 4, -10, -16, -6, 8, 12, -4, -14, 2]
        for row in range(self.height):
            for column in range(self.width):
                amount = folds[column % len(folds)] - 14 * row / max(1, self.height - 1)
                self.set(column, row, shade(color, amount + self.texture.random.uniform(-3, 3)))


class Texture:
    def __init__(self, seed, size=TEXTURE_SIZE, density=DENSITY):
        self.size = size
        self.density = density
        self.image = Image.new("RGBA", (size * density, size * density))
        self.glow = Image.new("RGBA", (size * density, size * density))
        self.random = random.Random(seed)
        self.cursor = [0, 0]
        self.shelf = 0

    def allocate(self, width, height):
        if self.cursor[0] + width > self.size:
            self.cursor = [0, self.cursor[1] + self.shelf]
            self.shelf = 0
        x, y = self.cursor
        if y + height > self.size:
            raise ValueError("Texture piena")
        self.cursor[0] += width
        self.shelf = max(self.shelf, height)
        return x, y


class Model:
    def __init__(self, name, seed, size=TEXTURE_SIZE, density=DENSITY):
        self.name = name
        self.texture = Texture(seed, size, density)
        self.bones = []

    def bone(self, name, pivot, parent=None, rotation=None):
        bone = {"name": name, "pivot": pivot, "cubes": []}
        if parent:
            bone["parent"] = parent
        if rotation:
            bone["rotation"] = rotation
        self.bones.append(bone)
        return bone

    def cube(self, bone, origin, size, base, inflate=0.0, style="metal", details=None, fine=None, smooth=False):
        """details e fine ricevono le facce front, back, right, left, top, bottom; fine disegna dopo le rifiniture; smooth toglie scanalature e graffi."""
        width, height, depth = size
        u, v = self.texture.allocate(2 * (width + depth), height + depth)
        faces = {
            "top": Face(self.texture, u + depth, v, width, depth),
            "bottom": Face(self.texture, u + depth + width, v, width, depth),
            "right": Face(self.texture, u, v + depth, depth, height),
            "front": Face(self.texture, u + depth, v + depth, width, height),
            "left": Face(self.texture, u + depth + width, v + depth, depth, height),
            "back": Face(self.texture, u + 2 * depth + width, v + depth, width, height),
        }
        for face in faces.values():
            getattr(face, style)(base)
        if details:
            details(faces)
        centered = abs(origin[0] + width / 2) < 0.01
        for side, face in faces.items():
            if self.texture.density > DENSITY and style == "metal":
                face.plate(groove=not smooth, wear=not smooth, symmetric=centered and side in ("front", "back", "top"))
            else:
                face.detail(rivets=style == "metal")
        if fine:
            fine(faces)
        cube = {"origin": origin, "size": size, "uv": [u, v]}
        if inflate:
            cube["inflate"] = inflate
        bone["cubes"].append(cube)

    def save(self):
        geometry = {
            "format_version": "1.12.0",
            "minecraft:geometry": [{
                "description": {
                    "identifier": f"geometry.{self.name}",
                    "texture_width": self.texture.size,
                    "texture_height": self.texture.size,
                    "visible_bounds_width": 4,
                    "visible_bounds_height": 4,
                    "visible_bounds_offset": [0, 1.25, 0],
                },
                "bones": [{key: value for key, value in bone.items() if value != []} for bone in self.bones],
            }],
        }
        write_json(f"geo/item/armor/{self.name}.geo.json", geometry)
        save_image(self.texture.image, f"textures/item/armor/{self.name}.png")
        save_image(self.texture.glow, f"textures/item/armor/{self.name}_glowmask.png")


def write_json(path, data):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def save_image(image, path):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)
    if path.startswith("textures/effect/"):
        # La versione per i disegni luminosi: la forma sta nei colori e non nella trasparenza, che gli shader pack ignorano
        alpha = image.getchannel("A")
        shine = Image.merge("RGB", [ImageChops.multiply(channel, alpha) for channel in image.split()[:3]])
        shine.save(target.with_name(target.stem + "_glow.png"))


def limbs(model, bone_name, left_name, pivot, build, joint=None, jet=None):
    """
    Costruisce l'arto destro e il sinistro speculare.
    joint: (nome, altezza) del gomito o del ginocchio; i cubi creati con lower=True seguono la parte bassa.
    jet: (nome, altezza) dell'ugello, un osso vuoto da cui il gioco disegna la fiamma.
    """
    for name, side, label in ((bone_name, -1, "right"), (left_name, 1, "left")):
        bone = model.bone(name, [-pivot[0] * side, pivot[1], pivot[2]])
        center = -(pivot[0] - 1 if "Arm" in name else pivot[0]) * side
        lower_bone = bone
        if joint:
            lower_bone = model.bone(label + joint[0], [center, joint[1], 0], parent=name)
        if jet:
            model.bone(f"jet{label.capitalize()}{jet[0]}", [center, jet[1], 0], parent=lower_bone["name"])

        def cube(origin, size, *args, lower=False, _side=side, _bone=bone, _lower=lower_bone, **kwargs):
            x = origin[0] if _side < 0 else -origin[0] - size[0]
            model.cube(_lower if lower else _bone, [x, origin[1], origin[2]], size, *args, **kwargs)

        build(cube)


# ---------------------------------------------------------------- Thor

def thor():
    model = Model("thor", 8)

    head = model.bone("armorHead", [0, 24, 0])

    def crown(faces):
        faces["top"].rect(4, 0, 2, 10, shade(SILVER, -40))
        faces["top"].rect(0, 4, 10, 1, shade(SILVER, -26))

    model.cube(head, [-5, 32, -5], [10, 1, 10], SILVER, details=crown)
    model.cube(head, [-5, 25, 4], [10, 7, 1], SILVER)
    model.cube(head, [-5, 25, -4], [1, 7, 8], SILVER)
    model.cube(head, [4, 25, -4], [1, 7, 8], SILVER)

    def brow(faces):
        faces["front"].rect(0, 1, 10, 1, GOLD)
        faces["front"].rect(4, 0, 2, 2, GLOW_EDGE, glow=True)

    model.cube(head, [-5, 30, -5], [10, 2, 1], SILVER, details=brow)
    model.cube(head, [-5, 25, -5], [2, 5, 1], SILVER)
    model.cube(head, [3, 25, -5], [2, 5, 1], SILVER)
    model.cube(head, [-0.5, 28.5, -5.3], [1, 3, 1], GOLD, inflate=0.1)

    def feathers(faces):
        for name in ("right", "left"):
            face = faces[name]
            for column in range(0, face.width, 2):
                face.rect(column, 1, 1, face.height, shade(SILVER, -46))

    for name, side in (("wingRight", -1), ("wingLeft", 1)):
        wing = model.bone(name, [5 * side, 29, 0], parent="armorHead", rotation=[-14, 0, -12 * side])
        x = -6 if side < 0 else 5
        model.cube(wing, [x, 27, -2], [1, 5, 5], shade(SILVER, 24), details=feathers)
        model.cube(wing, [x, 32, 0], [1, 4, 4], shade(SILVER, 30), details=feathers)
        model.cube(wing, [x, 36, 2], [1, 3, 2], shade(SILVER, 34), details=feathers)

    body = model.bone("armorBody", [0, 24, 0])

    def torso(faces):
        front = faces["front"]
        front.rect(3, 0, 2, 12, shade(BLACK, 16))
        for name in ("front", "back"):
            faces[name].rect(0, 11, 8, 1, LEATHER)
        front.rect(0, 0, 1, 11, shade(NAVY, 28))
        front.rect(7, 0, 1, 11, shade(NAVY, 28))

    model.cube(body, [-4, 12, -2], [8, 12, 4], NAVY, inflate=0.5, details=torso)

    def disc(faces):
        faces["front"].rect(0, 0, 2, 2, shade(SILVER, 22))
        faces["front"].set(1, 1, shade(SILVER, -40))
        faces["front"].set(0, 1, SILVER)

    for x in (-3.2, 1.2):
        for y in (20.4, 17.4, 14.4):
            model.cube(body, [x, y, -2.9], [2, 2, 1], SILVER, inflate=0.12, details=disc)

    def belt(faces):
        faces["front"].rect(3, 0, 2, 2, GOLD)

    model.cube(body, [-4, 12, -2], [8, 2, 4], LEATHER, inflate=0.58, details=belt)
    for x in (-4.9, 1.9):
        model.cube(body, [x, 22.2, -3.1], [3, 2, 1], GOLD, inflate=0.1)

    cape = model.bone("cape", [0, 24, 2.6], parent="armorBody")
    model.cube(cape, [-5, 1.5, 2.7], [10, 22, 1], CAPE, style="cloth")
    model.cube(cape, [-5, 23, -2], [10, 1, 6], CAPE, inflate=0.35, style="cloth")

    def arm(cube):
        cube([-8, 17, -2], [4, 7, 4], shade(NAVY, 26), inflate=0.4, style="scales")
        cube([-8, 12, -2], [4, 6, 4], shade(NAVY, 26), inflate=0.36, style="scales", lower=True)

        def shoulder(faces):
            for name in ("front", "back", "right", "left"):
                faces[name].rect(0, 2, 5, 1, GOLD)

        cube([-9, 21.2, -2.5], [5, 3, 5], SILVER, inflate=0.1, details=shoulder)

        def bracer(faces):
            for name in ("front", "back", "right", "left"):
                faces[name].rect(0, 0, 4, 1, GOLD)
                faces[name].rect(0, 3, 4, 1, GOLD)
                faces[name].rect(1, 1, 2, 2, shade(SILVER, -46))

        cube([-8, 13, -2], [4, 4, 4], SILVER, inflate=0.66, details=bracer, lower=True)

    limbs(model, "armorRightArm", "armorLeftArm", [-5, 22, 0], arm, joint=("Elbow", 17.5), jet=("Palm", 11.6))

    def leg(cube):
        def trousers(faces):
            for name in ("front", "back"):
                faces[name].rect(1, 0, 1, 12, shade(NAVY, -14))
            for name in ("right", "left"):
                faces[name].rect(1, 1, 2, 4, shade(SILVER, -50))

        cube([-4, 6, -2], [4, 6, 4], shade(NAVY, -4), inflate=0.34, details=trousers)
        cube([-4, 0, -2], [4, 7, 4], shade(NAVY, -4), inflate=0.3, details=trousers, lower=True)
        cube([-3.5, 5, -2.8], [3, 3, 1], SILVER, inflate=0.1, lower=True)

    limbs(model, "armorRightLeg", "armorLeftLeg", [-2, 12, 0], leg, joint=("Knee", 6))

    def boot(cube):
        def straps(faces):
            for name in ("front", "back", "right", "left"):
                faces[name].rect(0, 0, 4, 1, SILVER)
                faces[name].rect(0, 3, 4, 1, GOLD)

        cube([-4, 0, -2], [4, 6, 4], shade(BLACK, 22), inflate=0.6, details=straps, lower=True)
        cube([-4, 0, -3.5], [4, 2, 1], SILVER, inflate=0.33, lower=True)

    limbs(model, "armorRightBoot", "armorLeftBoot", [-2, 12, 0], boot, joint=("BootShin", 6), jet=("Boot", -0.6))
    model.save()
    return model


def animations():
    def keyframes(*pairs):
        return {str(time): {"vector": vector} for time, vector in pairs}

    def animation(length, bones, loop=True):
        return {"loop": loop, "animation_length": length, "bones": bones}

    visor_closed = {"rotation": [0, 0, 0], "position": [0, 0, 0]}
    visor_open = {"rotation": [-88, 0, 0], "position": [0, 0.9, 5.5]}

    def visor(start, end):
        def mix(channel, amount):
            return [round(a + (b - a) * amount, 3) for a, b in zip(start[channel], end[channel])]

        # Prima si stacca in avanti, poi scorre, supera di poco la posizione finale e si assesta
        return {"visor": {
            "rotation": keyframes((0.0, mix("rotation", 0)), (0.08, mix("rotation", 0.04)), (0.34, mix("rotation", 1.06)),
                                  (0.46, mix("rotation", 1))),
            "position": keyframes((0.0, mix("position", 0)), (0.08, [0, 0, -0.5]), (0.34, mix("position", 1.03)),
                                  (0.46, mix("position", 1))),
        }}

    write_json("animations/item/armor/iron_man.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "visor.open": animation(0.46, visor(visor_closed, visor_open), "hold_on_last_frame"),
            "visor.close": animation(0.46, visor(visor_open, visor_closed), "hold_on_last_frame"),
            "suit.idle": animation(1.0, {}),
            "suit.move": animation(1.0, {}),
            "suit.fly": animation(1.0, {}),
        },
    })

    def sway(length, low, high):
        return {"cape": {"rotation": keyframes((0.0, [low, 0, 0]), (length / 2, [high, 0, 1]), (length, [low, 0, 0]))}}

    write_json("animations/item/armor/thor.animation.json", {
        "format_version": "1.8.0",
        "animations": {
            "visor.open": animation(0.1, {}, "hold_on_last_frame"),
            "visor.close": animation(0.1, {}, "hold_on_last_frame"),
            "suit.idle": animation(4.0, sway(4.0, 4, 7)),
            "suit.move": animation(0.9, sway(0.9, 24, 36)),
            "suit.fly": animation(0.5, sway(0.5, 6, 14)),
        },
    })


# ---------------------------------------------------------------- Icone 16x16

INGOT = """
................
................
................
................
.........1111...
......1112222d..
...1112222223d..
.1122222222333d.
.1222222333333d.
.d122333333333d.
.d13333333333d..
.dd1333333dd....
...dd33ddd......
.....dd.........
................
................"""

RAW = """
................
................
.....dddd.......
....d1122dd.....
...d1122233dd...
..d112233d233d..
..d12233d12233d.
.d1223dd1122233d
.d2233d12222333d
.d233d122233333d
.dd33d2233d333d.
..dd3d233d2333d.
...dddd3d2333d..
.....ddddd33d...
.........ddd....
................"""

CIRCUIT = """
................
...p..p..p..p...
...p..p..p..p...
..gggggggggggg..
.pggLgggLggggGp.
..gLbbbbLgggGg..
..ggbssbggggGg..
.pggbssbLLLgGgp.
..ggbbbbggLgGg..
..gLgLggggLGGg..
.pgggLLLLgLgggp.
..ggggggggCggg..
..gggggggggggg..
...p..p..p..p...
...p..p..p..p...
................"""

REPULSOR = """
................
.....ssssss.....
...ssRRRRRRss...
..sRRRggggRRRs..
..sRgggcccggRs..
.sRRggcccccgRRs.
.sRgccwwwwccgRs.
.sRgccwWWwccgRs.
.sRgccwWWwccgRs.
.sRgccwwwwccgRs.
.sRRgcccccggRRs.
..sRggcccgggRs..
..sRRRggggRRRs..
...ssRRRRRRss...
.....ssssss.....
................"""

REACTOR = """
................
.....ssssss.....
...ssccsccsss...
..sccscwwscccs..
..scsswwwwsccs..
.sscwwsssswwscs.
.scswwscccswwcs.
.scwwsccWWcswws.
.swwscccWWscwcs.
.scwwsccccswwcs.
.sscwwsssswwscs.
..sccswwwwsscs..
..scccswwscccs..
...sssccsccss...
.....ssssss.....
................"""

HELMET_IRON = """
................
................
.....rrrrrr.....
...rrRRggRRrr...
..rRRRggggRRRr..
..rRggggggggRr..
..rRggggggggRr..
..rRddddddddRr..
..rRwwwggwwwRr..
..rRggggggggRr..
..rRdggggggdRr..
..rrgggggggGrr..
...rrgddddgrr...
....rrggggrr....
.....rrrrrr.....
................"""

CHEST_IRON = """
................
..rrr......rrr..
.rRRRrr..rrRRRr.
.rRRRRrrrrRRRRr.
.rRRRRRRRRRRRRr.
.gggRRRwwRRRggg.
.GggrRwWWwRrggG.
.rRrrRwWWwRrrRr.
.rRr.ggwwgg.rRr.
.rr..RRddRR..rr.
.....gRddRg.....
.....gRRRRg.....
.....gRddRg.....
.....RRRRRR.....
.....ssssss.....
................"""

LEGS_IRON = """
................
....ssssssss....
....rRRRRRRr....
....rRRRRRRr....
....ggggrggg....
....ggG..Ggg....
....ggG..Ggg....
....ggG..Ggg....
....rRr..rRr....
....RRR..RRR....
....rRr..rRr....
....rRr..rRr....
....rRr..rRr....
....rrr..rrr....
................
................"""

BOOTS_IRON = """
................
................
................
................
...ggg....ggg...
...rRr....rRr...
...rRr....rRr...
...rRr....rRr...
..rrRr....rRrr..
.rRRRr....rRRRr.
.rRRRr....rRRRr.
.dddddd..dddddd.
..wwww....wwww..
................
................
................"""

HELMET_THOR = """
.s............s.
.sS..........Ss.
.sSs........sSs.
..sSssssssssSs..
..sSSSSddSSSSs..
..sSSSSddSSSSs..
..sSSSSwwSSSSs..
..sgggggggggggs.
..sSSSSggSSSSs..
..sSS..gg..SSs..
..sSS......SSs..
..sSS......SSs..
...sS......Ss...
...ss......ss...
................
................"""

CHEST_THOR = """
................
..ccc......ccc..
.cSSScc..ccSSSc.
.cSSScccccSSSSc.
.nggcnnnnnncggn.
.nNnnSSnnSSnnNn.
.nNncSSnnSScnNn.
.nNncnnnnnncnNn.
.sSscSSnnSScsSs.
.sSscSSnnSScsSs.
.ggccnnnnnnccgg.
...ccSSnnSScc...
...ccSSnnSScc...
...ccllgglLcc...
...ccc....ccc...
................"""

LEGS_THOR = """
................
....llllggll....
....nnnnnnnn....
....nNNnnNNn....
....nNNnnNNn....
....nNn..nNn....
....nNn..nNn....
....SSS..SSS....
....SSs..sSS....
....nNn..nNn....
....nNn..nNn....
....nNn..nNn....
....nNn..nNn....
....nnn..nnn....
................
................"""

BOOTS_THOR = """
................
................
................
...sSs....sSs...
...nNn....nNn...
...nNn....nNn...
...ggg....ggg...
...nNn....nNn...
..nnNn....nNnn..
.sSSNn....nNSSs.
.sSSSn....nSSSs.
.dddddd..dddddd.
................
................
................
................"""

THOR_PALETTE = {
    "s": shade(SILVER, -62), "S": shade(SILVER, 10), "g": GOLD, "d": (40, 44, 54), "w": GLOW_EDGE,
    "n": shade(NAVY, -8), "N": shade(NAVY, 26), "c": CAPE, "l": LEATHER, "L": LEATHER,
}


def icon(name, art, palette):
    image = Image.new("RGBA", (16, 16))
    rows = art.strip("\n").split("\n")
    if len(rows) != 16 or any(len(row) != 16 for row in rows):
        raise ValueError(f"{name}: {[len(row) for row in rows]}")
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != ".":
                image.putpixel((x, y), (*palette[key], 255))
    save_image(image, f"textures/item/{name}.png")


def ramp(color):
    return {"1": shade(color, 62), "2": shade(color, 28), "3": shade(color, -10), "d": shade(color, -78)}


def icons():
    metals = {
        "palladium": (176, 190, 196), "titanium": (128, 138, 158), "uru": (92, 112, 156),
    }
    for name, color in metals.items():
        icon(f"{name}_ingot", INGOT, ramp(color))
        icon(f"raw_{name}", RAW, ramp(shade(color, -18)))
    icon("gold_titanium_ingot", INGOT, ramp((214, 158, 78)))
    icon("stark_circuit", CIRCUIT, {
        "p": (206, 170, 82), "g": (26, 82, 66), "G": (226, 188, 90), "L": (88, 206, 178),
        "b": (24, 28, 34), "s": (74, 84, 96), "C": (232, 74, 60),
    })
    glowing = {"s": GUNMETAL, "R": RED, "g": GOLD, "c": GLOW_EDGE, "w": GLOW, "W": (250, 255, 255)}
    icon("repulsor", REPULSOR, glowing)
    icon("mini_arc_reactor", REACTOR, glowing)
    for piece, asgard in (
        ("helmet", HELMET_THOR), ("chestplate", CHEST_THOR), ("leggings", LEGS_THOR), ("boots", BOOTS_THOR),
    ):
        icon(f"thor_{piece}", asgard, THOR_PALETTE)


# ---------------------------------------------------------------- Blocchi, Mjolnir e finestra

class Canvas(Face):
    """Texture singola che riusa gli strumenti di disegno di Face."""

    def __init__(self, width, height, seed, color=None):
        self.random = random.Random(seed)
        self.image = Image.new("RGBA", (width, height))
        self.glow = Image.new("RGBA", (width, height))
        super().__init__(self, 0, 0, width, height)
        if color:
            self.metal(color)

    def disc(self, center, radius, color, inner=0.0):
        for y in range(self.height):
            for x in range(self.width):
                distance = ((x + 0.5 - center[0]) ** 2 + (y + 0.5 - center[1]) ** 2) ** 0.5
                if inner <= distance <= radius:
                    self.set(x, y, shade(color, self.random.uniform(-3, 3)))

    def save(self, path, size=None):
        """size: lato del file quadrato. Lati che non sono potenze di 2 riducono i mipmap di tutto il gioco."""
        image = self.image
        if size:
            image = Image.new("RGBA", (size, size))
            image.paste(self.image)
        save_image(image, path)


def reactor_core(canvas, center, radius, lit):
    ring = GLOW_EDGE if lit else (44, 74, 88)
    core = (238, 255, 255) if lit else (74, 104, 116)
    canvas.disc(center, radius, GUNMETAL)
    canvas.disc(center, radius * 0.86, ring, radius * 0.62)
    canvas.disc(center, radius * 0.56, shade(GUNMETAL, -24), radius * 0.4)
    canvas.disc(center, radius * 0.38, core)
    # Dieci bobine attorno all'anello
    from math import cos, pi, sin
    for index in range(10):
        angle = index * pi / 5
        x = center[0] + cos(angle) * radius * 0.74
        y = center[1] + sin(angle) * radius * 0.74
        size = max(1, round(radius / 9))
        canvas.rect(int(x - size / 2 + 0.5), int(y - size / 2 + 0.5), size, size, (184, 120, 62))


def blocks():
    ores = {"palladium": (190, 206, 212), "titanium": (120, 134, 164), "uru": (96, 138, 214)}
    clusters = [(3, 3), (10, 2), (6, 7), (12, 9), (2, 11), (8, 12)]
    for index, (name, color) in enumerate(ores.items()):
        overlay = Canvas(16, 16, 20 + index)
        for x, y in clusters:
            x += overlay.random.randint(-1, 1)
            y += overlay.random.randint(-1, 1)
            overlay.rect(x, y, 3, 2, color)
            overlay.rect(x + 1, y + 2, 2, 1, shade(color, -50))
            overlay.set(x, y, shade(color, 54))
            overlay.set(x + 2, y + 1, shade(color, -30))
        overlay.save(f"textures/block/{name}_ore_overlay.png")

    for name in ("palladium", "titanium"):
        block = Canvas(16, 16, 40, ores[name])
        block.rect(0, 7, 16, 1, shade(ores[name], -36))
        block.rect(0, 8, 16, 1, shade(ores[name], 26))
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            block.set(x, y, shade(ores[name], -60))
        block.save(f"textures/block/{name}_block.png")

    casing = Canvas(16, 16, 50, GUNMETAL)
    casing.rect(1, 2, 14, 1, shade(GUNMETAL, -26))
    casing.rect(1, 13, 14, 1, shade(GUNMETAL, -26))
    for x in (2, 13):
        casing.set(x, 1, SILVER)
        casing.set(x, 14, SILVER)
    casing.save("textures/block/arc_reactor_casing.png")

    for lit in (False, True):
        suffix = "_on" if lit else ""
        top = Canvas(32, 32, 51, GUNMETAL)
        reactor_core(top, (16, 16), 14, lit)
        top.save(f"textures/block/arc_reactor_top{suffix}.png")

        side = Canvas(16, 16, 52, shade(GUNMETAL, -16))
        for x in range(1, 16, 4):
            side.rect(x, 0, 2, 16, GLOW_EDGE if lit else (44, 74, 88))
            if lit:
                side.rect(x, 6, 2, 4, GLOW)
        side.save(f"textures/block/arc_reactor_core{suffix}.png")


def mjolnir():
    side = Canvas(20, 12, 60, (150, 158, 170))
    side.rect(0, 1, 20, 1, shade(SILVER, -56))
    side.rect(0, 10, 20, 1, shade(SILVER, -70))
    for x in (2, 17):
        side.rect(x, 1, 1, 10, shade(SILVER, -56))
    # Triquetra stilizzata
    for x, y in ((9, 3), (10, 3), (8, 4), (11, 4), (8, 5), (11, 5), (9, 6), (10, 6),
                 (7, 7), (12, 7), (7, 8), (8, 8), (9, 8), (10, 8), (11, 8), (12, 8)):
        side.set(x, y, shade(SILVER, -78))
    side.save("textures/item/mjolnir_side.png", 32)

    end = Canvas(12, 12, 61, (160, 168, 180))
    end.rect(2, 2, 8, 1, shade(SILVER, -50))
    end.rect(2, 9, 8, 1, shade(SILVER, -50))
    end.rect(2, 2, 1, 8, shade(SILVER, -50))
    end.rect(9, 2, 1, 8, shade(SILVER, -50))
    end.save("textures/item/mjolnir_end.png", 16)

    handle = Canvas(4, 20, 62, LEATHER)
    for y in range(20):
        for x in range(4):
            if (x + y) % 4 == 0:
                handle.set(x, y, shade(LEATHER, -40))
    handle.save("textures/item/mjolnir_handle.png", 32)

    write_json("models/item/mjolnir.json", mjolnir_model())


def mjolnir_model():
    # Parte disegnata di ogni texture, in sedicesimi
    regions = {"side": [0, 0, 10, 6], "end": [0, 0, 12, 12], "handle": [0, 0, 2, 10]}

    def element(start, end, texture, end_texture=None, vertical=None):
        faces = {}
        for name in ("north", "south", "east", "west", "up", "down"):
            chosen = texture
            if end_texture and name in ("east", "west"):
                chosen = end_texture
            if vertical and name in ("up", "down"):
                chosen = vertical
            faces[name] = {"uv": regions[chosen], "texture": f"#{chosen}"}
        return {"from": start, "to": end, "faces": faces}

    return {
        "credit": "Legacy of Heroes",
        "textures": {
            "side": "legacyheroes:item/mjolnir_side",
            "end": "legacyheroes:item/mjolnir_end",
            "handle": "legacyheroes:item/mjolnir_handle",
            "particle": "legacyheroes:item/mjolnir_side",
        },
        "elements": [
            element([7, 0, 7], [9, 10, 9], "handle", vertical="end"),
            element([6.6, -1, 6.6], [9.4, 0.4, 9.4], "end"),
            element([6.5, 9, 6.5], [9.5, 10.2, 9.5], "end"),
            element([3, 10, 5], [13, 16, 11], "side", "end"),
            element([2, 10.6, 5.6], [3, 15.4, 10.4], "end"),
            element([13, 10.6, 5.6], [14, 15.4, 10.4], "end"),
        ],
        "display": {
            "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0, 3.5, 1], "scale": [1.0, 1.0, 1.0]},
            "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0, 3.5, 1], "scale": [1.0, 1.0, 1.0]},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.1, 2.4, 0.6], "scale": [0.6, 0.6, 0.6]},
            "firstperson_lefthand": {"rotation": [0, -90, 25], "translation": [1.1, 2.4, 0.6], "scale": [0.6, 0.6, 0.6]},
            "gui": {"rotation": [24, -38, -36], "translation": [0.5, 0, 0], "scale": [0.86, 0.86, 0.86]},
            "ground": {"translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.9, 0.9, 0.9]},
        },
    }


def reactor_gui():
    panel = (30, 37, 47)
    canvas = Canvas(256, 256, 70)
    canvas.rect(0, 0, 176, 166, panel)
    canvas.rect(0, 0, 176, 2, shade(panel, 34))
    canvas.rect(0, 0, 2, 166, shade(panel, 34))
    canvas.rect(0, 164, 176, 2, shade(panel, -18))
    canvas.rect(174, 0, 2, 166, shade(panel, -18))
    canvas.rect(6, 15, 164, 1, (64, 150, 178))

    def slot(x, y):
        canvas.rect(x - 1, y - 1, 18, 18, shade(panel, -18))
        canvas.rect(x, y, 17, 17, shade(panel, 34))
        canvas.rect(x, y, 16, 16, (52, 62, 76))

    slot(26, 35)
    canvas.rect(26, 56, 16, 2, shade(panel, -18))
    for row in range(3):
        for column in range(9):
            slot(8 + column * 18, 84 + row * 18)
    for column in range(9):
        slot(8 + column * 18, 142)

    canvas.rect(145, 17, 16, 54, shade(panel, -18))
    canvas.rect(146, 18, 14, 52, (18, 24, 31))
    for y in range(52):
        color = tuple(round(a + (b - a) * y / 51) for a, b in zip((196, 250, 255), (38, 120, 168)))
        canvas.rect(176, 48 + y, 14, 1, color)
        if y % 6 == 5:
            canvas.rect(176, 48 + y, 14, 1, shade(color, -50))

    reactor_core(canvas, (64 + 24, 20 + 24), 23, False)
    reactor_core(canvas, (176 + 24, 24), 23, True)
    canvas.save("textures/gui/arc_reactor.png")


def generate():
    thor()
    animations()
    icons()
    blocks()
    mjolnir()
    reactor_gui()


if __name__ == "__main__":
    generate()
