"""Models everything that is not a photograph out of clay: the plates behind words and buttons (nearly white, coloured in the game), the ribbon, the name of the game, and the surface of the snow.
Every shape is a height, dented by thumbs and tools, and lit from the upper left.

python tools/clay.py [plates|logo|snow]
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import distance_transform_edt, gaussian_filter, map_coordinates
ROOT = Path(__file__).resolve().parent.parent; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); rng = np.random.default_rng(12)

def noise(h, w, s): a = gaussian_filter(rng.standard_normal((h, w)), s, mode="wrap"); return a / a.std()
def thumbs(h, w, count, size=(34, 60), deep=1.0, ridge=.10):
    """Dents left by thumbs, with the lines of the skin in them. Goes round at the edges, so that it can be laid side by side."""
    y, x = np.mgrid[0:h, 0:w].astype(float); out = np.zeros((h, w))
    for _ in range(count):
        cx, cy, a, r = rng.random() * w, rng.random() * h, rng.random() * np.pi, rng.uniform(*size); dx = (x - cx + w / 2) % w - w / 2; dy = (y - cy + h / 2) % h - h / 2; u = (dx * np.cos(a) + dy * np.sin(a)) / r; v = (-dx * np.sin(a) + dy * np.cos(a)) / (r * .74); d = u * u + v * v; dent = np.exp(-d * 1.9)
        out -= dent * deep * rng.uniform(.5, 1); out += np.sin(np.hypot(u * r, (v + .55) * r * .9) * 1.25) * np.clip(1 - d * 1.05, 0, 1) * ridge * deep
    return out
def light(height, soft=.55, sun=(-.50, -.62, .60)):
    """How bright each place is (about 1 where it is flat), and how much it shines."""
    gy, gx = np.gradient(height); nz = 1 / np.sqrt(1 + gx ** 2 + gy ** 2); s = np.array(sun) / np.linalg.norm(sun); lit = (-gx * s[0] - gy * s[1] + s[2]) * nz; half = s + np.array([0, 0, 1]); half /= np.linalg.norm(half); shine = np.clip((-gx * half[0] - gy * half[1] + half[2]) * nz, 0, 1); return 1 + (np.clip(lit, 0, 1.2) / s[2] - 1) * soft, shine
def dome(d, r): return np.sqrt(np.clip(1 - (1 - np.minimum(d, r) / r) ** 2, 0, 1)) * r
def shape(w, h, r, wobble=2.0, smooth=30, pad=10):
    """A flat piece cut and pressed by hand: how far inside each point is, and how solid."""
    im = Image.new("L", (w * 2, h * 2), 0); ImageDraw.Draw(im).rounded_rectangle((pad * 2, pad * 2, (w - pad) * 2 - 1, (h - pad) * 2 - 1), r * 2, fill=255); a = np.asarray(im.resize((w, h), Image.LANCZOS)) / 255; y, x = np.mgrid[0:h, 0:w].astype(float); a = map_coordinates(a, [y + noise(h, w, smooth) * wobble, x + noise(h, w, smooth) * wobble], order=1); return a, distance_transform_edt(a > .5)
def save(rgb, a, name): rgb = np.repeat(rgb[..., None], 3, 2) if rgb.ndim == 2 else rgb; Image.fromarray(np.dstack([rgb.clip(0, 255), np.clip(a, 0, 1) * 255]).astype(np.uint8), "RGBA").save(OUT / f"{name}.png", optimize=True); print(name, (OUT / f"{name}.png").stat().st_size // 1024, "KB")
def plate(name, w, h, r, rim, count, size=(30, 54), deep=2.6, wobble=2.0):
    a, d = shape(w, h, r, wobble); height = dome(d, rim) * .9 + noise(h, w, 26) * .8 + noise(h, w, 2.2) * .10 + thumbs(h, w, count, size, deep) * np.clip(d / rim, 0, 1); b, s = light(gaussian_filter(height, .8), .62); save(238 * b + 20 * s ** 30 + noise(h, w, 1) * 1.2, np.clip(a * 1.5 - .25, 0, 1), name)

def plates():
    plate("bar", 720, 168, 58, 26, 12); plate("slab", 720, 900, 64, 24, 34, (34, 62)); plate("note", 900, 260, 60, 26, 20, (32, 58)); plate("chip", 360, 168, 74, 26, 6)
    # A ribbon rolled flat: longer than wide, notched at both ends.
    w, h = 900, 170; a, d = shape(w, h, 8, 1.6, 40); y, x = np.mgrid[0:h, 0:w].astype(float); notch = np.minimum(x, w - x) > 16 + 40 * (1 - np.abs(y / h * 2 - 1)); a = a * gaussian_filter(notch.astype(float), .8); d = distance_transform_edt(a > .5); height = dome(d, 12) * .8 + np.sin(x / 74) * 3.2 + thumbs(h, w, 9, (26, 44), 1.6); b, s = light(gaussian_filter(height, .8), .7); save(238 * b + 16 * s ** 30, np.clip(a * 1.5 - .25, 0, 1), "tape")
    # A round lump, for round buttons and gauges.
    n = 300; y, x = np.mgrid[0:n, 0:n].astype(float) - n / 2; edge = 138 + 2.2 * np.sin(np.arctan2(y, x) * 3 + 1) + 1.6 * np.sin(np.arctan2(y, x) * 5); d = np.clip(edge - np.hypot(x, y), 0, None); height = dome(d, 40) * .8 + thumbs(n, n, 7, (34, 54), 2.4); b, s = light(gaussian_filter(height, .8), .62); save(238 * b + 20 * s ** 30, np.clip(edge - np.hypot(x, y), 0, 1), "lump")
    # Ice: a frozen puddle, seen from above; drawn flat on the snow.
    n = 420; y, x = np.mgrid[0:n, 0:n].astype(float) / (n / 2) - 1; r = np.hypot(x, y); t = np.arctan2(y, x); edge = .90 + .05 * np.sin(t * 3 + 1) + .035 * np.sin(t * 7 + 2) - r; a = np.clip(edge * 26, 0, 1); streak = np.clip(np.sin((x * .8 + y * 1.4) * 9 + noise(n, n, 50) * .7) - .72, 0, 1) * 3; crack = np.exp(-np.abs(noise(n, n, 34)) * 60) * .5; base = np.array([128, 190, 206.]) + (np.exp(-np.clip(edge, 0, 1) * 16)[..., None] * 90) + streak[..., None] * 60 + crack[..., None] * 70 + noise(n, n, 60)[..., None] * 5; save(base, a * .94, "icy")

def logo():
    """The name in thick clay letters pushed into a drift of snow."""
    n = 780; im = Image.new("RGBA", (1700, 900), (0, 0, 0, 0)); parts = []; whole = Image.new("L", im.size, 0)
    for ch, cx, cy, turn, size, col in (("눈", 360, 420, 6, 600, (242, 236, 222)), ("썰", 850, 390, -4, 620, (224, 66, 42)), ("매", 1330, 430, 5, 600, (240, 172, 40))):
        font = ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), size); q = Image.new("L", (n, n), 0); b = font.getbbox(ch); ImageDraw.Draw(q).text(((n - b[0] - b[2]) / 2, (n - b[1] - b[3]) / 2), ch, 255, font); y, x = np.mgrid[0:n, 0:n].astype(float); soft = np.asarray(q).astype(float) / 255
        soft = map_coordinates(soft, [y + noise(n, n, 26) * 2.2, x + noise(n, n, 26) * 2.2], order=1); soft = gaussian_filter(soft, 3.6); core = soft > .52; d = distance_transform_edt(core); height = gaussian_filter(dome(d, 26), 1.6) * 1.02 + (thumbs(n, n, 34, (26, 46), 3.0) + noise(n, n, 18) * .9) * np.clip(d / 20, 0, 1); br, s = light(gaussian_filter(height, .9), .80)
        base = np.array(col, float); rgb = base * np.clip(br, .30, 1.5)[..., None] ** 1.05; rgb = np.where(rgb > 255, 255, rgb); rgb += (255 - rgb) * (np.clip(br - 1.06, 0, 1) * .55 + s ** 26 * .22)[..., None]; low = np.clip((1 - br) * 1.4, 0, 1)[..., None]; rgb = rgb * (1 - low * .22) + np.array([60, 96, 140.]) * low * .22; al = np.clip((soft - .52) * 9 + .5, 0, 1)
        # Snow lies on top of the letters.
        top = np.zeros((n, n)); top[1:] = np.clip(core[1:].astype(float) - np.roll(core, 1, 0)[1:], 0, 1); cap = gaussian_filter(np.maximum.accumulate(np.zeros((n, n)), 0) + top * 1.0, (7, 12)) * 26; cap = np.clip((cap - .42) * 5, 0, 1) * (gaussian_filter(core.astype(float), 7) > .12); cd = distance_transform_edt(cap > .5); ch_ = gaussian_filter(dome(cd, 12), 1.4) + noise(n, n, 5) * .3; cb, _ = light(ch_, .6); snow = np.array([250, 247, 240.]) * np.clip(cb, .6, 1.08)[..., None]; ca = np.clip(gaussian_filter((cap > .5).astype(float), 1.1) * 1.4 - .2, 0, 1); rgb = rgb * (1 - ca[..., None]) + snow * ca[..., None]; al = np.maximum(al, ca)
        p = Image.fromarray(np.dstack([rgb.clip(0, 255), al * 255]).astype(np.uint8), "RGBA").rotate(turn, Image.BICUBIC); parts.append((p, cx - n // 2, cy - n // 2)); whole.paste(255, (cx - n // 2, cy - n // 2), p.split()[3])
    mask = np.asarray(whole).astype(float) / 255; h, w = mask.shape; shadow = np.clip(gaussian_filter(np.roll(mask, (22, 12), (0, 1)), 11) * .55, 0, 1); thick = np.maximum.reduce([np.roll(mask, (k, k // 3), (0, 1)) for k in range(0, 22, 3)]); side = np.clip(thick, 0, 1)
    rgb = np.zeros((h, w, 3)) + np.array([24, 44, 68.]); al = np.maximum(shadow, side * .96); rgb = np.where(side[..., None] > .5, np.array([92, 40, 30.]) + noise(h, w, 8)[..., None] * 4, rgb); im = Image.fromarray(np.dstack([rgb.clip(0, 255), al * 255]).astype(np.uint8), "RGBA")
    for p, x, y in parts: q = Image.new("RGBA", im.size, (0, 0, 0, 0)); q.paste(p, (x, y)); im.alpha_composite(q)
    im = im.crop(im.getbbox()); im.thumbnail((1250, 700), Image.LANCZOS); im.save(OUT / "logo.png", optimize=True); print("logo", im.size, (OUT / "logo.png").stat().st_size // 1024, "KB")

def snow():
    """The skin of the snow, to be laid side by side: which way each place leans (red, green) and how high it is (blue)."""
    n = 512; height = noise(n, n, 34) * 3.0 + noise(n, n, 10) * .9 + noise(n, n, 1.6) * .22 + thumbs(n, n, 46, (26, 58), 4.2, .11); gx = (np.roll(height, -1, 1) - np.roll(height, 1, 1)) / 2; gy = (np.roll(height, -1, 0) - np.roll(height, 1, 0)) / 2; q = lambda a, s: np.clip(128 + a * s, 0, 255); Image.fromarray(np.dstack([q(gx, 200), q(gy, 200), q(height - height.mean(), 12)]).astype(np.uint8), "RGB").save(OUT / "skin.png", optimize=True); print("skin", (OUT / "skin.png").stat().st_size // 1024, "KB")

if __name__ == "__main__":
    only = sys.argv[1:]
    for f in (plates, logo, snow):
        if not only or f.__name__ in only: f()
