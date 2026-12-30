"""Сравнение кольцевого взрыва в кадрах soloReference -PcoopReference для RU и EN."""
from math import hypot
from pathlib import Path
from statistics import median

from PIL import Image


BUILD = Path(__file__).resolve().parents[1] / "core/src/services/build"


def radius(path, width, height, top):
    scale = height / (top + 600 + (96 if width == 480 else 60))
    cx, cy = 140 * scale, (top + 190) * scale
    distances = []
    with Image.open(path) as image:
        if image.size != (width, height):
            raise ValueError(f"Размер кадра {path}")
        pixels = image.load()
        for y in range(round(cy - 54*scale), round(cy + 54*scale)):
            for x in range(round(cx - 54*scale), round(cx + 54*scale)):
                red, green = pixels[x, y][:2]
                if red > 100 and green > 80:
                    distances.append(hypot(x + .5 - cx, y + .5 - cy) / scale)
    return ring_radius(distances)


def ring_radius(distances):
    # Ищем плотный фронт вплоть до внешней кромки, отсекая разрозненные звёзды.
    bands = ([d for d in distances if abs(d-r) <= 2] for r in range(4, 54))
    front = max(bands, key=len)
    return median(front) if len(front) >= 20 else 0


def check(root, width, height, coop_top):
    folder = root / "solo-reference" / f"{width}x{height}"
    for age, expected in ((0, 8), (6, 20), (20, 0)):
        base = f"ring-{age}"
        values = [radius(folder / f"{base}.png", width, height, 72 if width == 480 else 56)]
        for role in ("host", "client", "p3", "p4"):
            values.append(radius(folder / "coop" / f"{base}-{role}.png", width, height, coop_top))
        if any(abs(value - expected) > 1 for value in values) or max(values) - min(values) > 1:
            raise AssertionError(f"{folder} {base}: {values}")
        print(root.name, folder.name, age, *(round(v, 2) for v in values))


if __name__ == "__main__":
    print("locale_folder size age solo host P2 P3 P4")
    for directory in (BUILD, BUILD / "en"):
        for size in ((1920, 1080, 72), (1024, 768, 144), (480, 900, 288)):
            check(directory, *size)
