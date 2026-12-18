"""Generates the Marble & Basalt theme's art for ChessGame (M23.6, D108).

Every image is drawn here, from fixed seeds, so running this again writes the same files.
This script and the files it writes are committed together: that is the art's recorded
provenance. Nothing is downloaded and no outside image is used.

    python -I scripts/themes/generate_marble_basalt.py chess-app/app/src/main/res/drawable-nodpi

Needs Python 3.11+, NumPy and Pillow. Writes:

    theme_marble_carrara.webp   512x512  the board's light squares: polished white marble
    theme_marble_green.webp     512x512  the board's dark squares: polished deep-green marble
    theme_marble_cream.webp     512x512  the app's background: pale cream marble, tileable
    theme_marble_<side>_<piece>.png         192x192  each piece, for the board
    theme_marble_<side>_<piece>_small.png    64x64   each piece, for captured rows and thumbnails

<side> is white (Carrara-veined ivory) or black (basalt); <piece> is king, queen, rook,
bishop, knight or pawn.
"""

import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

# --- Marble -----------------------------------------------------------------------------


def value_noise(size, cells, rng):
    """Smooth value noise that tiles, size x size, from a cells x cells lattice."""
    lattice = rng.random((cells, cells))
    x = np.linspace(0, cells, size, endpoint=False)
    xi = np.floor(x).astype(int)
    xf = x - xi
    xf = xf * xf * (3 - 2 * xf)
    x0, x1 = xi % cells, (xi + 1) % cells
    a = lattice[np.ix_(x0, x0)]
    b = lattice[np.ix_(x0, x1)]
    c = lattice[np.ix_(x1, x0)]
    d = lattice[np.ix_(x1, x1)]
    fy = xf[:, None]
    fx = xf[None, :]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fbm(size, rng, octaves=6, base=4):
    total = np.zeros((size, size))
    amp, norm = 1.0, 0.0
    for octave in range(octaves):
        total += amp * value_noise(size, base * 2**octave, rng)
        norm += amp
        amp *= 0.5
    return total / norm


def marble(size, seed, base, vein, strength, frequency, turbulence, sharpness, glare):
    """Veined marble. Integer [frequency] keeps the veins tileable; [glare] adds a polish streak."""
    rng = np.random.default_rng(seed)
    n = fbm(size, rng)
    n2 = fbm(size, rng, octaves=5, base=3)
    y, x = np.mgrid[0:size, 0:size] / size
    veins = 1 - np.abs(np.sin(2 * np.pi * (frequency * (x + y) + turbulence * n))) ** sharpness
    fine = 1 - np.abs(np.sin(2 * np.pi * (3 * frequency * (x - 0.5 * y) + 2.2 * turbulence * n2))) ** (sharpness * 3)
    cloud = (n2 - 0.5) * 0.18
    amount = np.clip(strength * veins + 0.35 * strength * fine, 0, 1)
    base = np.array(base, float)[None, None, :]
    vein = np.array(vein, float)[None, None, :]
    img = base * (1 + cloud[..., None]) * (1 - amount[..., None]) + vein * amount[..., None]
    img = img + 255 * glare * np.exp(-(((x - y) * 2.4 + 0.15) ** 2) * 6)[..., None]
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


def carrara():
    return marble(512, 7, (238, 236, 230), (150, 152, 158), 0.5, 1, 1.6, 0.18, 0.06)


def green():
    return marble(512, 11, (20, 66, 47), (160, 186, 170), 0.42, 2, 1.9, 0.14, 0.05)


def cream():
    return marble(512, 3, (242, 236, 222), (205, 194, 172), 0.22, 1, 1.4, 0.22, 0.0)


def ivory():
    return marble(512, 21, (243, 238, 226), (168, 162, 154), 0.42, 1, 1.5, 0.2, 0.0)


def basalt():
    speck = fbm(512, np.random.default_rng(5), octaves=7, base=16)
    veins = np.asarray(marble(512, 31, (30, 32, 34), (92, 98, 96), 0.35, 2, 2.0, 0.16, 0.0), float)
    return Image.fromarray(np.clip(veins * (0.85 + 0.3 * speck[..., None]), 0, 255).astype(np.uint8))


# --- Pieces ------------------------------------------------------------------------------

# Silhouettes in a 100-unit box, y down, standing on y = 92. Absolute M, L, C and Z only.
SILHOUETTES = {
    "pawn": "M30,92 L70,92 C72,92 73,88 70,86 L64,84 C66,80 64,76 60,74 C58,66 57,60 58,56 L63,56 C66,56 66,51 63,51 L60,51 C66,48 69,42 69,36 C69,27 60,20 50,20 C40,20 31,27 31,36 C31,42 34,48 40,51 L37,51 C34,51 34,56 37,56 L42,56 C43,60 42,66 40,74 C36,76 34,80 36,84 L30,86 C28,88 28,92 30,92 Z",
    "rook": "M26,92 L74,92 C76,92 77,87 74,85 L70,84 L68,80 L64,79 L62,46 L68,44 L68,24 L60,24 L60,31 L54,31 L54,24 L46,24 L46,31 L40,31 L40,24 L32,24 L32,44 L38,46 L36,79 L32,80 L30,84 L26,85 C23,87 24,92 26,92 Z",
    "bishop": "M28,92 L72,92 C74,92 75,87 72,85 L65,83 C66,79 63,76 59,75 C58,68 58,63 59,59 L63,59 C66,59 66,54 63,54 L60,54 C67,49 70,42 68,34 C66,26 58,19 52,15 C55,14 56,10 53,8 C51,7 49,7 47,8 C44,10 45,14 48,15 C42,19 34,26 32,34 C30,42 33,49 40,54 L37,54 C34,54 34,59 37,59 L41,59 C42,63 42,68 41,75 C37,76 34,79 35,83 L28,85 C25,87 26,92 28,92 Z",
    "queen": "M26,92 L74,92 C76,92 77,87 74,85 L68,83 C69,79 66,76 62,75 C61,67 61,60 63,52 L66,52 C69,52 69,47 66,47 L64,47 L75,24 L63,38 L60,17 L54,36 L50,13 L46,36 L40,17 L37,38 L25,24 L36,47 L34,47 C31,47 31,52 34,52 L37,52 C39,60 39,67 38,75 C34,76 31,79 32,83 L26,85 C23,87 24,92 26,92 Z",
    "king": "M26,92 L74,92 C76,92 77,87 74,85 L68,83 C69,79 66,76 62,75 C61,67 61,60 63,52 L66,52 C69,52 69,47 66,47 L64,47 C70,42 73,36 71,30 C69,24 61,22 55,26 L53,22 L53,18 L58,18 L58,13 L53,13 L53,6 L47,6 L47,13 L42,13 L42,18 L47,18 L47,22 L45,26 C39,22 31,24 29,30 C27,36 30,42 36,47 L34,47 C31,47 31,52 34,52 L37,52 C39,60 39,67 38,75 C34,76 31,79 32,83 L26,85 C23,87 24,92 26,92 Z",
    "knight": "M28,92 L74,92 C76,92 77,87 74,85 L70,84 C72,72 75,58 73,44 C71,30 63,18 49,14 L47,7 L41,14 C36,16 32,20 30,24 L19,40 C17,44 18,48 22,49 C25,50 28,49 31,47 C34,48 38,48 42,46 C46,45 50,44 53,41 C51,52 43,60 37,68 C33,74 31,79 32,84 L28,85 C25,87 26,92 28,92 Z",
}
BALLS = {"queen": [(75, 22), (60, 15), (50, 11), (40, 15), (25, 22)]}
GROOVES = {
    "pawn": [(38, 53.5, 62, 53.5), (34, 85, 66, 85)],
    "rook": [(33, 44, 67, 44), (31, 81, 69, 81), (27, 86, 73, 86)],
    "bishop": [(56, 25, 46, 39), (38, 56.5, 62, 56.5), (31, 85, 69, 85)],
    "queen": [(35, 49.5, 65, 49.5), (29, 85, 71, 85)],
    "king": [(35, 49.5, 65, 49.5), (29, 85, 71, 85), (32, 40, 68, 40)],
    "knight": [(31, 85, 71, 85)],
}
EYES = {"knight": (39, 27, 2.6)}
FILL = 0.88  # the share of the image the 100-unit box fills


def flatten(path, scale, offset):
    polygons, points, current = [], [], (0.0, 0.0)
    tokens = re.findall(r"[MLCZ]|-?\d+(?:\.\d+)?", path)
    i = 0
    while i < len(tokens):
        token = tokens[i]
        if token in ("M", "L"):
            current = (float(tokens[i + 1]), float(tokens[i + 2]))
            if token == "M" and points:
                polygons.append(points)
                points = []
            points.append(current)
            i += 3
        elif token == "C":
            p1, p2, p3 = [(float(tokens[i + k]), float(tokens[i + k + 1])) for k in (1, 3, 5)]
            for s in np.linspace(0, 1, 16)[1:]:
                u = 1 - s
                points.append(
                    (
                        u**3 * current[0] + 3 * u * u * s * p1[0] + 3 * u * s * s * p2[0] + s**3 * p3[0],
                        u**3 * current[1] + 3 * u * u * s * p1[1] + 3 * u * s * s * p2[1] + s**3 * p3[1],
                    )
                )
            current = p3
            i += 7
        else:
            i += 1
    polygons.append(points)
    return [[(x * scale + offset, y * scale + offset) for x, y in polygon] for polygon in polygons]


def masks(name, size):
    ss = size * 4
    box = ss * FILL
    off = (ss - box) / 2
    unit = box / 100
    shape = Image.new("L", (ss, ss), 0)
    draw = ImageDraw.Draw(shape)
    for polygon in flatten(SILHOUETTES[name], unit, off):
        draw.polygon(polygon, fill=255)
    for cx, cy in BALLS.get(name, []):
        r = 3.6 * unit
        draw.ellipse((cx * unit + off - r, cy * unit + off - r, cx * unit + off + r, cy * unit + off + r), fill=255)
    grooves = Image.new("L", (ss, ss), 0)
    carve = ImageDraw.Draw(grooves)
    for x0, y0, x1, y1 in GROOVES.get(name, []):
        carve.line([(x0 * unit + off, y0 * unit + off), (x1 * unit + off, y1 * unit + off)], fill=255, width=max(1, int(ss * 0.012)))
    if name in EYES:
        cx, cy, r = EYES[name]
        carve.ellipse((cx * unit + off - r * unit, cy * unit + off - r * unit, cx * unit + off + r * unit, cy * unit + off + r * unit), fill=255)
    return shape.resize((size, size), Image.LANCZOS), grooves.resize((size, size), Image.LANCZOS)


def piece(name, size, texture, white):
    """One piece, lit from the upper left as a polished, rounded sculpture with a soft shadow."""
    shape, grooves = masks(name, size)
    a = np.asarray(shape, float) / 255
    groove = np.asarray(grooves, float) / 255 * a
    height = np.asarray(shape.filter(ImageFilter.GaussianBlur(size * 0.045)), float) / 255
    height -= 0.25 * np.asarray(grooves.filter(ImageFilter.GaussianBlur(size * 0.006)), float) / 255
    gy, gx = np.gradient(height * size * 0.09)
    normal = np.dstack([-gx, -gy, np.ones_like(height)])
    normal /= np.linalg.norm(normal, axis=2, keepdims=True)
    light = np.array([-0.55, -0.6, 0.58])
    light /= np.linalg.norm(light)
    half = light + np.array([0, 0, 1.0])
    half /= np.linalg.norm(half)
    diffuse = np.clip((normal * light).sum(axis=2), 0, 1)
    specular = np.clip((normal * half).sum(axis=2), 0, 1) ** (38 if white else 24)
    tex = np.asarray(texture.resize((size, size), Image.LANCZOS), float)
    rgb = tex * (0.42 + 0.72 * diffuse)[..., None]
    rgb += (235 if white else 210) * (0.55 if white else 0.75) * specular[..., None]
    rgb *= (1 - 0.55 * groove)[..., None]
    grown = np.asarray(shape.filter(ImageFilter.MaxFilter(3 if size < 100 else 5)), float) / 255
    outline = np.clip(grown - a, 0, 1)
    edge = np.array((88, 84, 78) if white else (8, 8, 10), float)
    cast = Image.new("L", (size, size), 0)
    cast.paste(shape, (round(size * 0.03), round(size * 0.035)))
    shadow = np.asarray(cast.filter(ImageFilter.GaussianBlur(size * 0.025)), float) / 255 * 0.45
    alpha = np.clip(a + outline, 0, 1)
    color = rgb * a[..., None] + edge * (outline * (1 - a))[..., None]
    out_alpha = alpha + shadow * (1 - alpha)
    out_rgb = color * alpha[..., None] / np.maximum(out_alpha, 1e-6)[..., None]
    out = np.dstack([np.clip(out_rgb, 0, 255), np.clip(out_alpha * 255, 0, 255)])
    return Image.fromarray(out.astype(np.uint8), "RGBA")


def main(out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    for name, image in (("carrara", carrara()), ("green", green()), ("cream", cream())):
        image.save(out / f"theme_marble_{name}.webp", quality=88, method=6)
    for side, texture, white in (("white", ivory(), True), ("black", basalt(), False)):
        for name in SILHOUETTES:
            piece(name, 192, texture, white).save(out / f"theme_marble_{side}_{name}.png", optimize=True)
            piece(name, 64, texture, white).save(out / f"theme_marble_{side}_{name}_small.png", optimize=True)


if __name__ == "__main__":
    main(sys.argv[1])
