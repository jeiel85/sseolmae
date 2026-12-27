"""Turns the pictures in art/ into the game's resources.

python tools/art.py [--preview sheet.png]
Each picture of a thing was drawn on one plain colour: that colour is taken away (see-through), the picture is cut to the thing itself and made small. The picture of the title is taken as it is.
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art"; RES = ROOT / "app/src/main/res/drawable-nodpi"
RES.mkdir(parents=True, exist_ok=True)

def cut(name, longest, square=False):
    """The thing of a picture without the plain colour around it: see-through where the colour is the ground's, with the ground's tint taken out of the soft edge."""
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32)
    edge = np.concatenate([rgb[:12].reshape(-1, 3), rgb[-12:].reshape(-1, 3), rgb[:, :12].reshape(-1, 3), rgb[:, -12:].reshape(-1, 3)]); ground = np.median(edge, axis=0)
    far = np.sqrt(((rgb - ground) ** 2).sum(axis=2)); a = np.clip((far - 18) / 30, 0, 1); a = a * a * (3 - 2 * a)
    clear = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .05), 0, 255)
    ys, xs = np.where(a > .04); x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    if square:  # a round thing keeps its middle in the middle
        half = max(x1 - x0, y1 - y0) // 2 + 4; cx, cy = (x0 + x1) // 2, (y0 + y1) // 2; x0, x1, y0, y1 = cx - half, cx + half, cy - half, cy + half
    im = Image.fromarray(np.dstack([clear, a * 255]).astype(np.uint8), "RGBA").crop((int(x0), int(y0), int(x1), int(y1)))
    scale = longest / max(im.size); im = im.resize((round(im.width * scale), round(im.height * scale)), Image.LANCZOS)
    out = RES / f"{name.replace('-', '_')}.webp"; im.save(out, "WEBP", quality=90, method=6)
    print(f"{name}: ground #{int(ground[0]):02X}{int(ground[1]):02X}{int(ground[2]):02X}, {im.size}, {out.stat().st_size // 1024} KB"); return im

# The picture of the title is a whole one, with nothing to be cut out of it: only made smaller to carry.
whole = Image.open(ART / "title.png").convert("RGB"); out = RES / "title.webp"; whole.save(out, "WEBP", quality=88, method=6); print(f"title: {whole.size}, {out.stat().st_size // 1024} KB")

def icon(dp=80, size=432):
    """The app's icon: the whole picture, `dp` of the 108 a launcher's layer is wide (72 of them are seen, the rest only while the icon moves). Round it the picture goes on by its own edges turned over, the slope at the sides falling on as it falls in the picture."""
    im = Image.open(ART / "icon-1024.png").convert("RGB"); inner = round(size * dp / 108); a = np.asarray(im.resize((inner, inner), Image.LANCZOS)); side = (size - inner) // 2; rest = size - inner - side
    fold = lambda d, w=4: (d % (2 * w) if d % (2 * w) < w else 2 * w - 1 - d % (2 * w))
    def beside(d, right):
        col = a[:, inner - 1 - fold(d) if right else fold(d)]; by = round((d + fold(d) + 1) * SLOPE) * (1 if right else -1)
        return col[np.clip(np.arange(inner) - by, 0, inner - 1)]
    def below(a, d):
        return a[inner - 1 - fold(d)][np.clip(np.arange(size) - round((d + fold(d) + 1) / SLOPE), 0, size - 1)]
    a = np.concatenate([np.stack([beside(d, False) for d in range(side)][::-1], 1), a, np.stack([beside(d, True) for d in range(rest)], 1)], 1)
    a = np.concatenate([np.stack([a[fold(d)] for d in range(side)][::-1], 0), a, np.stack([below(a, d) for d in range(rest)], 0)], 0)
    out = RES / "ic_art.webp"; Image.fromarray(a).save(out, "WEBP", quality=90, method=6); print(f"icon: {a.shape[1]}x{a.shape[0]}, {out.stat().st_size // 1024} KB")
# How much the slope of the icon falls to the right.
SLOPE = .232
icon()

made = [cut("sled", 280), cut("tree", 320), cut("snowman", 300), cut("rock", 260), cut("gift", 200)]
if "--preview" in sys.argv:
    # Laid on snow and on a darker ground, to see the cut edges (the snow on the tree and the rock must stay).
    sheet = Image.new("RGB", (1460, 700), "#EAF3FB"); sheet.paste(Image.new("RGB", (1460, 350), "#5B7FA6"), (0, 350))
    for top in (15, 365):
        x = 15
        for im in made: sheet.paste(im, (x, top), im); x += im.width + 12
    sheet.save(sys.argv[sys.argv.index("--preview") + 1])
