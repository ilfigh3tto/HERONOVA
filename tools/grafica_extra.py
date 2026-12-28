"""Oggetti e texture aggiunti dalla 0.5: reattori da petto, clorofilla e altro.

Uso: python tools/grafica_extra.py   (richiede Pillow; sovrascrive i file che genera)
"""
import math

from PIL import Image

from grafica import save_image, shade
from grafica_eroi import item

CYAN, PALE = (92, 206, 240), (226, 250, 255)
STEEL, DARK = (150, 160, 172), (44, 50, 60)


def reactor(p, casing, ring, core, coils=10, rough=False):
    p.disc(DARK, 10, 10, 9.2)
    p.disc(casing, 10, 10, 8.6)
    p.disc(shade(casing, -46), 10, 10, 7.2)
    p.disc(ring, 10, 10, 6.6)
    p.disc(shade(casing, -60), 10, 10, 4.3)
    for index in range(coils):
        angle = math.radians(index * 360 / coils + (7 * (index % 3) if rough else 0))
        x, y = math.cos(angle), math.sin(angle)
        p.line((196, 126, 66), 1.5, (10 + x * 4.7, 10 + y * 4.7), (10 + x * 6.9, 10 + y * 6.9))
    p.disc(core, 10, 10, 3.1)
    p.disc((255, 255, 255), 10, 10, 1.7)


def triangle(p, scale=1.0):
    p.disc(DARK, 10, 10, 9.2)
    p.disc((190, 200, 212), 10, 10, 8.6)
    p.disc((54, 62, 74), 10, 10, 7.4)
    p.poly(CYAN, (3.6, 5.8), (16.4, 5.8), (10, 17))
    p.poly(PALE, (5.6, 7), (14.4, 7), (10, 14.6))
    p.poly((120, 214, 244), (7.6, 8.2), (12.4, 8.2), (10, 12.4))
    p.poly((255, 255, 255), (8.6, 8.7), (11.4, 8.7), (10, 11.2))


def chest(name, draw):
    """Lo stesso disegno, da posare sul petto: 32 pixel, sempre acceso."""
    from grafica_mark import Pictogram
    picture = Pictogram()
    draw(picture)
    small = picture.image.resize((32, 32), Image.LANCZOS)
    save_image(small, f"textures/entity/chest_{name}.png")


def items():
    cave = lambda p: reactor(p, (112, 98, 86), (120, 200, 224), (190, 236, 246), 8, rough=True)
    lab = lambda p: reactor(p, STEEL, CYAN, PALE)
    item("cave_reactor")(cave)
    item("mini_arc_reactor")(lab)
    item("new_element_core")(triangle)
    chest("cave", cave)
    chest("palladium", lab)
    chest("new_element", triangle)
    chest("none", lambda p: None)

    @item("chlorophyll")
    def _(p):
        p.poly((210, 226, 232), (8, 1.4), (12, 1.4), (12, 5), (15, 8), (15, 18), (5, 18), (5, 8), (8, 5))
        p.poly((66, 132, 44), (6, 9), (14, 9), (14, 17), (6, 17))
        p.poly((104, 176, 62), (6, 9), (14, 9), (14, 10.6), (6, 10.6))
        p.poly((150, 110, 66), (8, 0.6), (12, 0.6), (12, 2.4), (8, 2.4))
        p.poly((160, 220, 90), (10, 11), (13, 13), (10, 16), (7.4, 13.4))
        p.line((60, 110, 40), 0.8, (8, 15.4), (12, 11.8))


def ability_icons():
    from grafica_eroi import mandala_mark
    from grafica_mark import Pictogram, bolt
    gold, orange, skin = (255, 222, 120), (255, 154, 46), (104, 190, 74)
    ground = (190, 176, 140)

    def art(name):
        def register(function):
            p = Pictogram()
            function(p)
            p.save(name)
        return register

    @art("sky_slam")
    def _(p):
        for x, height in ((4, 6), (16, 6)):
            p.line(CYAN, 1.2, (x, 0.6), (x + 1.6, height * 0.5), (x - 0.8, height * 0.6), (x + 0.8, height + 1))
        bolt(p, 5.4, 0.2, gold, 0.62)
        p.poly((120, 130, 146), (6, 10.4), (14, 10.4), (14, 14.6), (6, 14.6))
        p.poly((196, 206, 220), (6, 10.4), (14, 10.4), (14, 11.6), (6, 11.6))
        for radius in (5, 8.6):
            p.arc(gold, 10, 15.6, radius, 8, 172, 1.2)

    @art("taser_web")
    def _(p):
        web = (236, 242, 248)
        p.line(web, 1.3, (1, 18), (11, 8))
        for angle in range(0, 360, 60):
            x, y = math.cos(math.radians(angle)), math.sin(math.radians(angle))
            p.line(web, 0.9, (12.6, 7), (12.6 + x * 5.6, 7 + y * 5.6))
        bolt(p, 7.4, 1, (110, 214, 255), 0.62)

    @art("puny_god")
    def _(p):
        p.poly(skin, (1, 0), (8, 0), (10, 5), (7, 8), (2, 7))
        p.line(shade(skin, -70), 0.9, (4, 4.6), (7.6, 6.6))
        p.disc((232, 190, 150), 12.4, 11, 2)
        p.poly((46, 110, 60), (10, 12.4), (14.6, 11.4), (17, 16), (12.6, 17.6))
        p.poly((222, 178, 70), (10.4, 8.6), (11, 5.6), (12.4, 8.4), (14.6, 5.8), (14.4, 9))
        p.line(ground, 1.5, (0, 18), (5, 16.8), (10, 19), (15, 17.4), (20, 18.4))

    @art("portal_throw")
    def _(p):
        p.disc((36, 70, 128), 13, 10, 5)
        p.ring(orange, 13, 10, 6, 1.6)
        for y in (5, 10, 15):
            p.line(gold, 1.2, (0.6, y), (5.4, y))

    @art("spell_wheel")
    def _(p):
        mandala_mark(p, 10, 10, 4)
        for index, color in enumerate(((194, 92, 255), (255, 122, 30), (90, 184, 255), (207, 232, 242), (255, 74, 30), (191, 232, 255), gold, (156, 140, 255))):
            angle = math.radians(index * 45 - 90)
            p.disc(color, 10 + 7.6 * math.cos(angle), 10 + 7.6 * math.sin(angle), 1.7)

    @art("spell_balthakk")
    def _(p):
        p.line((116, 40, 190), 4.4, (1, 17), (19, 3))
        p.line((206, 130, 255), 2.2, (1, 17), (19, 3))
        p.line((255, 240, 255), 0.9, (1, 17), (19, 3))
        p.line((230, 180, 255), 0.9, (3, 11), (6, 12), (8, 7), (12, 7), (13, 2))
        p.line((230, 180, 255), 0.9, (7, 18), (10, 14), (14, 14), (18, 9))

    @art("spell_flame_whips")
    def _(p):
        p.arc((255, 90, 20), 10, 10, 8.4, 190, 350, 2.4)
        p.arc((255, 214, 120), 10, 10, 8.2, 195, 345, 0.9)
        p.arc((255, 90, 20), 10, 10, 8.4, 10, 170, 2.4)
        p.arc((255, 214, 120), 10, 10, 8.2, 15, 165, 0.9)
        p.poly((255, 122, 30), (10, 4.6), (13.4, 10), (12, 14.6), (8, 14.6), (6.6, 10))
        p.poly((255, 226, 140), (10, 8.4), (11.8, 11.6), (10, 14.2), (8.2, 11.6))

    @art("spell_butterflies")
    def _(p):
        for side in (-1, 1):
            p.poly((60, 140, 236), (10, 9), (10 + side * 6, 2), (10 + side * 9.4, 4), (10 + side * 8, 9.6))
            p.poly((132, 206, 255), (10, 9), (10 + side * 5.6, 4), (10 + side * 7, 7.6))
            p.poly((86, 92, 226), (10, 10), (10 + side * 7.4, 11), (10 + side * 6, 17.4), (10 + side * 2.6, 15))
        p.line((20, 24, 44), 1.4, (10, 6), (10, 16))
        p.line((20, 24, 44), 0.8, (10, 6), (7.6, 2.6))
        p.line((20, 24, 44), 0.8, (10, 6), (12.4, 2.6))

    @art("spell_watoomb")
    def _(p):
        for index, width in enumerate((8.6, 7.2, 5.8, 4.4, 3, 1.6)):
            y = 3 + index * 2.9
            shift = 1.4 * math.sin(index * 1.3)
            p.line((150, 186, 204) if index % 2 else (222, 240, 248), 1.7, (10 + shift - width, y), (10 + shift, y + 1.3), (10 + shift + width, y))

    @art("spell_faltine")
    def _(p):
        p.draw.ellipse([8, 4, 72, 24], outline=orange, width=6)
        p.draw.ellipse([24, 8, 56, 20], outline=gold, width=3)
        for x, y, length in ((5, 8, 5), (10, 9, 8), (15, 8, 6)):
            p.line((255, 84, 24), 2.2, (x, y), (x, y + length))
            p.disc((255, 196, 90), x, y + length, 1.5)
        p.line((255, 122, 30), 1.4, (2, 19), (18, 19))

    @art("spell_mirror")
    def _(p):
        for points, color in ((((10, 1), (16, 6), (10, 9.4)), (222, 246, 255)), (((10, 1), (10, 9.4), (4, 6)), (150, 196, 230)),
                              (((16, 6), (18, 14), (10, 9.4)), (120, 170, 214)), (((4, 6), (10, 9.4), (2, 14)), (196, 230, 250)),
                              (((10, 9.4), (18, 14), (10, 19)), (180, 220, 246)), (((10, 9.4), (10, 19), (2, 14)), (104, 150, 200))):
            p.poly(color, *points)
            p.line((250, 254, 255), 0.6, *points, points[0])

    @art("spell_astral_step")
    def _(p):
        for x, color in ((4, (120, 70, 24)), (9, (190, 116, 36)), (15, gold)):
            p.disc(color, x, 5, 2.2)
            p.poly(color, (x - 2.4, 8), (x + 2.4, 8), (x + 2, 18), (x - 2, 18))
        p.line((255, 246, 214), 1, (2, 12.6), (18, 12.6))

    @art("spell_munnopor")
    def _(p):
        p.disc((86, 76, 150), 10, 6, 2.6)
        p.poly((86, 76, 150), (7.4, 9), (12.6, 9), (12.4, 18), (7.6, 18))
        for x, y, radius in ((4, 9, 3), (8, 12, 3.4), (13, 10.4, 3.4), (16.4, 14, 3), (5, 16, 3), (11, 17, 3)):
            p.disc((156, 140, 255), x, y, radius)
            p.disc((206, 198, 255), x - 0.6, y - 0.8, radius * 0.6)


def cracks():
    """Crepe a raggiera attorno a un cratere poco profondo, scure al centro e più chiare sui bordi."""
    import random
    from PIL import ImageDraw, ImageFilter
    choice = random.Random(7)
    size = 1024
    half = size / 2
    image = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)

    def branch(x, y, angle, length, width, depth):
        points = [(x, y)]
        steps = max(3, int(length / 26))
        for _ in range(steps):
            angle += choice.gauss(0, 0.24)
            x += math.cos(angle) * length / steps
            y += math.sin(angle) * length / steps
            points.append((x, y))
        for index in range(steps):
            taper = max(2, round(width * (1 - index / steps)))
            draw.line(points[index:index + 2], fill=(16, 13, 12, 250), width=taper)
            draw.line([(points[index][0] + taper * 0.5, points[index][1] + taper * 0.5), (points[index + 1][0] + taper * 0.5, points[index + 1][1] + taper * 0.5)],
                      fill=(196, 186, 170, 120), width=max(1, taper // 4))
        if depth:
            for _ in range(choice.randint(1, 3)):
                index = choice.randint(1, steps - 1)
                branch(*points[index], angle + choice.choice((-1, 1)) * choice.uniform(0.5, 1.1), length * choice.uniform(0.3, 0.55), width * 0.55, depth - 1)

    for index in range(13):
        angle = index * math.tau / 13 + choice.uniform(-0.18, 0.18)
        branch(half + math.cos(angle) * 36, half + math.sin(angle) * 36, angle, choice.uniform(250, 450), choice.uniform(15, 26), 2)
    # Anelli spezzati attorno al centro
    for radius in (92, 168, 262):
        for start in range(0, 360, 30):
            if choice.random() < 0.6:
                draw.arc([half - radius, half - radius, half + radius, half + radius], start + choice.randint(0, 12), start + choice.randint(18, 34), fill=(18, 15, 14, 230), width=choice.randint(5, 11))
    shadow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pit = ImageDraw.Draw(shadow)
    for radius, alpha in ((250, 40), (170, 60), (100, 90), (56, 130)):
        pit.ellipse([half - radius, half - radius, half + radius, half + radius], fill=(20, 16, 14, alpha))
    shadow = shadow.filter(ImageFilter.GaussianBlur(22))
    shadow.alpha_composite(image)
    save_image(shadow.resize((128, 128), Image.LANCZOS), "textures/effect/cracks.png")


def generate():
    items()
    ability_icons()
    cracks()


if __name__ == "__main__":
    generate()
