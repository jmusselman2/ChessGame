"""Generates the art for ChessGame's other four theme presets (M23.6 stage (b), D108).

Neon Hologram, Stained Glass, Illuminated Manuscript and Clockwork Kingdom. Every image is
drawn here from fixed seeds, reusing the piece silhouettes and the noise of
generate_marble_basalt.py, so running this again writes the same files. This script and
the files it writes are committed together: that is the art's recorded provenance.
Nothing is downloaded and no outside image is used.

    python -I scripts/themes/generate_presets.py chess-app/app/src/main/res/drawable-nodpi

Needs Python 3.11+, NumPy and Pillow. For each preset <p> (neon, glass, manuscript,
clockwork) it writes:

    theme_<p>_light.webp, theme_<p>_dark.webp   512x512  the board's light and dark squares
    theme_<p>_backdrop.webp                     512x512  the app's background, tileable
    theme_<p>_<side>_<piece>.png                192x192  each piece, for the board
    theme_<p>_<side>_<piece>_small.png           64x64   each piece, for small sizes
"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_marble_basalt import SILHOUETTES, fbm, marble, masks  # noqa: E402

SIZE = 512


def tone(color, field, spread):
    """[color] varied by [field] (0..1 noise) by +-[spread], as an RGB image."""
    base = np.array(color, float)[None, None, :]
    img = base * (1 + (field[..., None] - 0.5) * 2 * spread)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


def noise(seed, octaves=6, base=4):
    return fbm(SIZE, np.random.default_rng(seed), octaves=octaves, base=base)


# --- Squares and backdrops ---------------------------------------------------------------


def neon_square(seed, color):
    n = noise(seed, base=8)
    img = np.asarray(tone(color, n, 0.18), float)
    y = np.arange(SIZE)[:, None]
    img *= (1 - 0.06 * (y % 6 < 2))[..., None]  # scanlines
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


def neon_backdrop():
    img = np.asarray(neon_square(41, (10, 16, 32)), float)
    grid = np.zeros((SIZE, SIZE))
    grid[::64, :] = 1
    grid[:, ::64] = 1
    glow = np.asarray(Image.fromarray((grid * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2)), float) / 255
    img += np.array((40, 200, 230))[None, None, :] * 0.35 * glow[..., None]
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


def glass(seed, color, bubbles):
    """Cathedral glass: mottled colour, a streak of light, and a few seed bubbles."""
    n = noise(seed, base=3)
    n2 = noise(seed + 1, octaves=4, base=12)
    img = np.asarray(tone(color, 0.7 * n + 0.3 * n2, 0.22), float)
    y, x = np.mgrid[0:SIZE, 0:SIZE] / SIZE
    img += 255 * 0.08 * np.exp(-(((x - y) * 3 + 0.3) ** 2) * 4)[..., None]
    out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
    draw = ImageDraw.Draw(out)
    rng = np.random.default_rng(seed + 2)
    for _ in range(bubbles):
        cx, cy, r = rng.integers(0, SIZE), rng.integers(0, SIZE), rng.integers(2, 5)
        draw.ellipse((cx - r, cy - r, cx + r, cy + r), outline=tuple(int(min(255, c * 1.25)) for c in color))
    return out


def glass_backdrop():
    return glass(61, (18, 26, 58), 0)


def parchment(seed, color, fibres):
    n = noise(seed, base=3)
    fine = noise(seed + 1, octaves=3, base=48)
    img = np.asarray(tone(color, 0.75 * n + 0.25 * fine, 0.07), float)
    out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
    draw = ImageDraw.Draw(out)
    rng = np.random.default_rng(seed + 3)
    shade = tuple(int(c * 0.86) for c in color)
    for _ in range(fibres):
        x, y = rng.integers(0, SIZE, 2)
        dx, dy = rng.integers(-18, 18, 2)
        draw.line([(int(x), int(y)), (int(x + dx), int(y + dy))], fill=shade, width=1)
    return out.filter(ImageFilter.GaussianBlur(0.4))


def painted(seed, color):
    """Hand-laid pigment: uneven, with brush strokes running across."""
    n = noise(seed, base=4)
    y, x = np.mgrid[0:SIZE, 0:SIZE] / SIZE
    strokes = 0.5 + 0.5 * np.sin(2 * np.pi * (14 * y + 1.5 * noise(seed + 1, octaves=3, base=2)))
    return tone(color, 0.6 * n + 0.4 * strokes, 0.12)


def brushed(seed, color):
    """Brushed brass: fine lines along one direction and a soft sheen."""
    rng = np.random.default_rng(seed)
    lines = rng.random((SIZE, 1)) * np.ones((1, SIZE))
    lines = np.asarray(Image.fromarray((lines * 255).astype(np.uint8)).filter(ImageFilter.BoxBlur(1)), float) / 255
    n = noise(seed + 1, base=3)
    y, x = np.mgrid[0:SIZE, 0:SIZE] / SIZE
    sheen = np.exp(-(((x + y) - 0.9) ** 2) * 3)
    img = np.asarray(tone(color, 0.55 * lines + 0.45 * n, 0.12), float) * (0.9 + 0.2 * sheen[..., None])
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


def walnut(seed, color):
    """Dark walnut: wavy grain running along the board."""
    n = noise(seed, base=3)
    y, x = np.mgrid[0:SIZE, 0:SIZE] / SIZE
    grain = 0.5 + 0.5 * np.sin(2 * np.pi * (9 * y + 2.2 * n))
    return tone(color, 0.6 * grain + 0.4 * noise(seed + 1, octaves=4, base=16), 0.2)


def clockwork_backdrop():
    img = walnut(81, (22, 26, 34))
    draw = ImageDraw.Draw(img)
    engraving = (40, 46, 58)
    for cx, cy, r, teeth in ((128, 140, 70, 14), (370, 330, 95, 18), (400, 90, 40, 9)):
        draw.ellipse((cx - r, cy - r, cx + r, cy + r), outline=engraving, width=2)
        draw.ellipse((cx - r * 0.35, cy - r * 0.35, cx + r * 0.35, cy + r * 0.35), outline=engraving, width=2)
        for i in range(teeth):
            a = 2 * np.pi * i / teeth
            draw.line([(cx + r * np.cos(a), cy + r * np.sin(a)), (cx + (r + 9) * np.cos(a), cy + (r + 9) * np.sin(a))], fill=engraving, width=4)
    return img


# --- Pieces -------------------------------------------------------------------------------


def layers(name, size):
    shape, grooves = masks(name, size)
    return np.asarray(shape, float) / 255, np.asarray(grooves, float) / 255, shape, grooves


def compose(color, alpha):
    out = np.dstack([np.clip(color, 0, 255), np.clip(alpha * 255, 0, 255)])
    return Image.fromarray(out.astype(np.uint8), "RGBA")


def neon_piece(name, size, hue):
    """A hologram: a glowing outline over a faint tinted body, its carving glowing too."""
    a, g, shape, grooves = layers(name, size)
    width = max(1, round(size * 0.035))
    inner = np.asarray(shape.filter(ImageFilter.MinFilter(2 * width + 1)), float) / 255
    edge = np.clip(a - inner, 0, 1)
    lines = np.clip(edge + g, 0, 1)
    glow = np.asarray(Image.fromarray((lines * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(size * 0.035)), float) / 255
    hue = np.array(hue, float)
    color = hue[None, None, :] * np.ones((size, size, 1))
    core = np.clip(lines * 1.0, 0, 1)
    color = color * (1 - 0.55 * core[..., None]) + 255 * 0.55 * core[..., None]  # white-hot lines
    alpha = np.clip(0.22 * a + core + 0.85 * glow, 0, 1)
    return compose(color, alpha)


def lit(a, shape, grooves, size, base, specular_power, specular, light=(-0.55, -0.6, 0.58)):
    height = np.asarray(shape.filter(ImageFilter.GaussianBlur(size * 0.045)), float) / 255
    height -= 0.25 * np.asarray(grooves.filter(ImageFilter.GaussianBlur(size * 0.006)), float) / 255
    gy, gx = np.gradient(height * size * 0.09)
    normal = np.dstack([-gx, -gy, np.ones_like(height)])
    normal /= np.linalg.norm(normal, axis=2, keepdims=True)
    light = np.array(light) / np.linalg.norm(light)
    half = (light + np.array([0, 0, 1.0])) / np.linalg.norm(light + np.array([0, 0, 1.0]))
    diffuse = np.clip((normal * light).sum(axis=2), 0, 1)
    spec = np.clip((normal * half).sum(axis=2), 0, 1) ** specular_power
    return base * (0.42 + 0.72 * diffuse)[..., None] + 255 * specular * spec[..., None]


def outline(shape, a, width):
    grown = np.asarray(shape.filter(ImageFilter.MaxFilter(2 * width + 1)), float) / 255
    return np.clip(grown - a, 0, 1)


def shadow(shape, size, strength=0.45):
    cast = Image.new("L", (size, size), 0)
    cast.paste(shape, (round(size * 0.03), round(size * 0.035)))
    return np.asarray(cast.filter(ImageFilter.GaussianBlur(size * 0.025)), float) / 255 * strength


def finish(rgb, a, edge, edge_color, cast):
    alpha = np.clip(a + edge, 0, 1)
    color = rgb * a[..., None] + np.array(edge_color, float) * (edge * (1 - a))[..., None]
    out_alpha = alpha + cast * (1 - alpha)
    return compose(color * alpha[..., None] / np.maximum(out_alpha, 1e-6)[..., None], out_alpha)


def glass_piece(name, size, color, seed):
    """Stained glass: mottled translucent colour set in a lead outline, the carving leaded too."""
    a, g, shape, grooves = layers(name, size)
    tex = np.asarray(glass(seed, color, 6).resize((size, size), Image.LANCZOS), float)
    rgb = lit(a, shape, grooves, size, tex, 18, 0.35)
    lead = (26, 24, 22)
    rgb = rgb * (1 - g[..., None]) + np.array(lead, float) * g[..., None]
    edge = outline(shape, a, max(1, round(size * 0.03)))
    return finish(rgb, a, edge, lead, shadow(shape, size, 0.35))


def manuscript_piece(name, size, color, seed):
    """Painted in a manuscript: flat pigment, an ink outline, gold leaf on the lit edge and carving."""
    a, g, shape, grooves = layers(name, size)
    paint = np.asarray(painted(seed, color).resize((size, size), Image.LANCZOS), float)
    gold = np.array((214, 172, 64), float)
    shifted = np.asarray(ImageChops.offset(shape, round(size * 0.03), round(size * 0.025)), float) / 255
    rim = np.clip(a - shifted, 0, 1)
    rgb = paint * (1 - rim[..., None]) + gold * rim[..., None]
    rgb = rgb * (1 - g[..., None]) + gold * g[..., None]
    edge = outline(shape, a, max(1, round(size * 0.025)))
    return finish(rgb, a, edge, (43, 29, 18), shadow(shape, size, 0.25))


def clockwork_piece(name, size, color, seed, brass):
    """Machined metal: brushed brass or blued iron, polished and lit, with crisp carving."""
    a, g, shape, grooves = layers(name, size)
    tex = np.asarray(brushed(seed, color).resize((size, size), Image.LANCZOS), float)
    rgb = lit(a, shape, grooves, size, tex, 30 if brass else 22, 0.6 if brass else 0.5)
    rgb *= (1 - 0.5 * g)[..., None]
    # Iron is trimmed in brass, so it reads on the dark walnut squares as well as the brass ones.
    edge = outline(shape, a, max(1, round(size * (0.02 if brass else 0.03))))
    return finish(rgb, a, edge, (40, 28, 12) if brass else (200, 164, 88), shadow(shape, size))


PRESETS = {
    "neon": {
        "light": lambda: neon_square(11, (16, 70, 84)),
        "dark": lambda: neon_square(12, (8, 30, 42)),
        "backdrop": neon_backdrop,
        "white": lambda n, s: neon_piece(n, s, (60, 240, 255)),
        "black": lambda n, s: neon_piece(n, s, (255, 70, 214)),
    },
    "glass": {
        "light": lambda: glass(21, (236, 222, 170), 10),
        "dark": lambda: glass(22, (34, 84, 176), 10),
        "backdrop": glass_backdrop,
        "white": lambda n, s: glass_piece(n, s, (214, 232, 248), 23),
        "black": lambda n, s: glass_piece(n, s, (186, 24, 40), 24),
    },
    "manuscript": {
        "light": lambda: parchment(31, (240, 226, 192), 160),
        "dark": lambda: painted(32, (104, 142, 198)),
        "backdrop": lambda: parchment(33, (244, 232, 204), 220),
        "white": lambda n, s: manuscript_piece(n, s, (26, 52, 136), 34),
        "black": lambda n, s: manuscript_piece(n, s, (182, 46, 36), 35),
    },
    "clockwork": {
        "light": lambda: brushed(41, (206, 168, 96)),
        "dark": lambda: walnut(42, (78, 52, 32)),
        "backdrop": clockwork_backdrop,
        "white": lambda n, s: clockwork_piece(n, s, (222, 184, 92), 43, True),
        "black": lambda n, s: clockwork_piece(n, s, (92, 100, 112), 44, False),
    },
}


def main(out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    for preset, art in PRESETS.items():
        for part in ("light", "dark", "backdrop"):
            art[part]().save(out / f"theme_{preset}_{part}.webp", quality=88, method=6)
        for side in ("white", "black"):
            for name in SILHOUETTES:
                art[side](name, 192).save(out / f"theme_{preset}_{side}_{name}.png", optimize=True)
                art[side](name, 64).save(out / f"theme_{preset}_{side}_{name}_small.png", optimize=True)


if __name__ == "__main__":
    main(sys.argv[1])
