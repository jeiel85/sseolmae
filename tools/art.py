"""Turns the drawn pictures in art/new/ into the game's pictures in assets/gfx/.

python tools/art.py [--sheet preview.jpg] [--stand-in]
Figures and things are modelled on flat magenta: that is taken away, with its tint in the soft edges. A sheet holds six things in 3 columns and 2 rows; each is cut to itself.
--stand-in: plain shapes take the place of drawings that do not exist yet, to try the game out (never for a release: bundleRelease stops at the mark it leaves, assets/gfx/stand-in.txt).
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from scipy.ndimage import binary_dilation, gaussian_filter, label
ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art/new"; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); made = []; missing = []

def clear(name):
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32); ground = np.median(rgb[:6].reshape(-1, 3), axis=0)
    # How magenta a place is: red and blue both well over green.
    pink = np.clip((np.minimum(rgb[..., 0], rgb[..., 2]) - rgb[..., 1]) / max(1.0, min(ground[0], ground[2]) - ground[1]), 0, 1); a = 1 - np.clip((pink - .3) / .5, 0, 1)
    out = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .08), 0, 255)
    edge = binary_dilation(a < .98, iterations=2); spill = np.maximum(0, np.minimum(out[..., 0], out[..., 2]) - out[..., 1]) * edge; out[..., 0] -= spill * .8; out[..., 2] -= spill
    a[a < .05] = 0; return np.dstack([out, a * 255]).astype(np.uint8)
def save(im, name): im.save(OUT / f"{name}.png", optimize=True); made.append((name, im.size, (OUT / f"{name}.png").stat().st_size // 1024))
def cells(sheet):
    px = clear(sheet); h, w = px.shape[:2]; solid = px[..., 3] > 40; marks, n = label(solid); sizes = np.bincount(marks.ravel()); ys, xs = np.indices(solid.shape); cut = []
    middle = {k: (xs[marks == k].mean(), ys[marks == k].mean()) for k in range(1, n + 1) if sizes[k] > 60}
    for k in range(6):
        mine = [m for m, (x, y) in middle.items() if int(x * 3 / w) == k % 3 and int(y * 2 / h) == k // 3]; keep = np.isin(marks, mine); q = px.copy(); q[~keep] = 0; yy, xx = np.where(keep)
        cut.append(Image.fromarray(q, "RGBA").crop((int(xx.min()) - 1, int(yy.min()) - 1, int(xx.max()) + 2, int(yy.max()) + 2)))
    return cut
def smaller(c, size): f = size / max(c.size); return c.resize((max(1, round(c.width * f)), max(1, round(c.height * f))), Image.LANCZOS)
def six(sheet, names, size):
    """The six things of a sheet, each to its longest side."""
    for c, name in zip(cells(sheet), names): save(smaller(c, size), name)
def several(sheet, names, size):
    """One thing, or two side by side."""
    q = clear(sheet); w = q.shape[1] // len(names)
    for k, name in enumerate(names): c = q[:, k * w:(k + 1) * w]; yy, xx = np.where(c[..., 3] > 40); save(smaller(Image.fromarray(c[yy.min():yy.max() + 1, xx.min():xx.max() + 1], "RGBA"), size), name)

CLAY = {"r": (224, 69, 44), "y": (239, 174, 43), "g": (44, 106, 76), "b": (122, 75, 46), "w": (245, 241, 232), "s": (143, 163, 180), "t": (44, 110, 140), "n": (60, 74, 96), "i": (150, 208, 222)}
WHO = [(214, 160, 84), (120, 86, 90), (120, 76, 46), (232, 178, 140), (50, 58, 74), (160, 116, 76), (70, 138, 128), (240, 150, 122)]
def stand(name, w, h, kind, col, word=""):
    """A stand-in: the shape in plain colours."""
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); d = ImageDraw.Draw(im); dark = tuple(int(v * .7) for v in col); o = dict(outline=dark, width=6)
    if kind in ("ride", "back", "wait"):
        if kind != "wait": d.rounded_rectangle((w * .14, h * .76, w * .86, h * .95), 12, fill=CLAY["b"])
        else: d.ellipse((w * .1, h * .8, w * .9, h * 1.1), fill=CLAY["w"]); [d.line((w * x0, h * .55, w * x1, h * .12), fill=col, width=int(w * .13)) for x0, x1 in ((.3, .08), (.7, .92))]
        d.ellipse((w * .2, h * .36, w * .8, h * .9), fill=col, **o); d.ellipse((w * .27, h * .06, w * .73, h * .5), fill=col, **o)
        if kind != "ride": [d.ellipse((w * x - 9, h * .24, w * x + 9, h * .24 + 18), fill=(20, 20, 26)) for x in (.42, .58)]; d.ellipse((w * .45, h * .34, w * .55, h * .43), fill=(60, 20, 20))
    elif kind == "tree": [d.polygon(((w * .5, h * a), (w * (.5 - b), h * c), (w * (.5 + b), h * c)), fill=col, outline=dark) for a, b, c in ((.42, .46, .92), (.2, .36, .66), (.02, .25, .42))]; d.polygon(((w * .5, h * .02), (w * .4, h * .18), (w * .6, h * .18)), fill=CLAY["w"])
    elif kind == "log": d.rounded_rectangle((3, h * .2, w - 4, h * .95), 40, fill=col, **o); d.rounded_rectangle((20, h * .05, w - 20, h * .4), 30, fill=CLAY["w"])
    elif kind == "hut": d.rectangle((w * .1, h * .4, w * .9, h * .98), fill=col); d.polygon(((0, h * .46), (w * .5, 4), (w, h * .46)), fill=CLAY["w"]); d.rectangle((w * .3, h * .56, w * .7, h * .98), fill=(40, 28, 24))
    elif kind == "man": d.ellipse((w * .1, h * .42, w * .9, h * .99), fill=CLAY["w"], outline=CLAY["s"], width=5); d.ellipse((w * .24, h * .1, w * .76, h * .5), fill=CLAY["w"], outline=CLAY["s"], width=5); d.rectangle((w * .3, h * .02, w * .7, h * .16), fill=col)
    elif kind == "ramp": d.polygon(((w * .12, h * .1), (w * .88, h * .1), (w, h * .96), (0, h * .96)), fill=CLAY["w"], outline=CLAY["s"]); [d.rectangle((w * .14, h * y, w * .86, h * (y + .1)), fill=CLAY["r"]) for y in (.2, .5)]
    elif kind == "yeti": d.ellipse((w * .2, h * .2, w * .8, h * 1.3), fill=col, outline=CLAY["s"], width=8); [d.line((w * .5, h * .6, w * x, h * .2), fill=col, width=int(w * .14)) for x in (.05, .95)]; d.ellipse((w * .3, h * .04, w * .7, h * .48), fill=col, outline=CLAY["s"], width=8)
    else: d.ellipse((3, 3, w - 4, h - 4), fill=col, **o)
    if word: d.text((w / 2, h * .62), word, (250, 246, 236), ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), max(14, h // 8)), anchor="mm")
    save(im, name)
def have(n): e = (ART / f"{n}.png").exists(); (None if e else missing.append(n)); return e

# A sheet: its name, what is on it, how long the longest side of each is to be.
SHEETS = [("ride1", [f"ride{k}" for k in range(6)], 330), ("back1", [f"back{k}" for k in range(6)], 330), ("wait1", [f"wait{k}" for k in range(6)], 330), ("more", ["ride6", "back6", "wait6", "ride7", "back7", "wait7"], 330), ("hero", [f"hero{k}" for k in range(6)], 330), ("sleds", [f"sled{k}" for k in range(6)], 280),
          ("snow", ["man0", "man1", "man2", "ramp", "ball", "coin"], 330), ("huts", ["hut0", "hut1", "hut2", "hut3", "face", "flag"], 480), ("puffs", [f"puff{k}" for k in range(6)], 330), ("yeti", ["yeti0", "yeti1"], 640), ("hug", ["hug"], 760), ("hand", ["hand"], 300)] \
       + [(f"place{p}", [f"tree{p}{k}" for k in range(3)] + [f"rock{p}{k}" for k in range(2)] + [f"log{p}"], 440) for p in range(4)] \
       + [("tricks1", [f"trick{k}" for k in range(6)], 240), ("tricks2", [f"trick{k}" for k in range(6, 12)], 240), ("tricks3", ["trick12", "gear0", "gear1", "gear2", "gear3", "gear4"], 240)]
for sheet, names, size in SHEETS:
    if have(sheet):
        if len(names) == 6: six(sheet, names, size)
        else: several(sheet, names, size)
if have("key-a"): save(Image.open(ART / "key-a.png").convert("RGB"), "title")
haze = []
for k in range(4):
    if have(f"far{k}"): im = Image.open(ART / f"far{k}.png").convert("RGB"); q = np.asarray(im)[int(im.height * .74):int(im.height * .84)].reshape(-1, 3).mean(0); haze.append("%02X%02X%02X" % tuple(int(v) for v in q)); save(im.resize((1152, 768), Image.LANCZOS), f"far{k}")
    else: haze.append(("DCE9EE", "F6DDBE", "D2EEF0", "2A3E5E")[k])
(OUT / "haze.txt").write_text("\n".join(haze) + "\n", newline="\n")
mark = OUT / "stand-in.txt"; mark.unlink(missing_ok=True)
if missing: print("not drawn yet:", ", ".join(missing))
if missing and "--stand-in" in sys.argv:
    def sky(name, w, h, top, low, hill, snow_):
        q = np.zeros((h, w, 3)); y, x = np.mgrid[0:h, 0:w].astype(float); g = np.clip(y / (h * .62), 0, 1)[..., None]; q[:] = np.array(top) * (1 - g) + np.array(low) * g
        for k in range(3): line = h * (.42 + .07 * k) + np.sin(x / w * (9 + 5 * k) + k * 2) * h * .05 + np.abs((x / w * (5 + 2 * k) + k * .3) % 1 - .5) * h * .12; m = (y > line)[..., None]; q = np.where(m, np.array(hill) * (.7 + .16 * k) + np.array(low) * (.3 - .16 * k + .0), q)
        m = np.clip((y / h - .6) / .1, 0, 1)[..., None]; q = q * (1 - m) + np.array(snow_) * m; Image.fromarray(q.clip(0, 255).astype(np.uint8), "RGB").save(OUT / f"{name}.png")
    rgb = lambda s: tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))
    for k, (top, low, hill) in enumerate((((44, 110, 140), (170, 206, 214), (96, 134, 150)), ((226, 150, 96), (250, 214, 164), (176, 128, 110)), ((120, 196, 206), (206, 238, 238), (120, 176, 196)), ((16, 28, 52), (40, 62, 98), (22, 36, 62)))):
        if f"far{k}" in missing: sky(f"far{k}", 576, 384, top, low, hill, rgb(haze[k]))
    if "key-a" in missing: sky("title", 1024, 1536, (44, 110, 140), (170, 206, 214), (96, 134, 150), (240, 240, 234))
    def shape(n):
        k = int(n[4]) if n[:4] in ("ride", "back", "wait", "hero", "tree", "rock", "sled", "yeti") else 0
        if n[:4] in ("ride", "back", "wait"): return (250, 320, n[:4], WHO[k], "")
        if n[:4] == "hero": return (240, 310, "back" if k > 4 else "ride", CLAY["r"], "")
        if n[:4] == "tree": return (300, 440, "tree", (CLAY["g"], CLAY["b"], CLAY["i"], (30, 70, 80))[k], "")
        if n[:4] == "rock": return (320, 260, "rock", (CLAY["s"], CLAY["b"], CLAY["i"], CLAY["n"])[k], "")
        if n[:3] == "log": return (440, 110, "log", (CLAY["b"], CLAY["s"], CLAY["i"], CLAY["n"])[int(n[3])], "")
        if n[:3] == "hut": return (480, 420, "hut", (CLAY["b"], CLAY["y"], CLAY["i"], CLAY["g"])[int(n[3])], "")
        if n[:3] == "man": return (240, 320, "man", (CLAY["s"], CLAY["r"], CLAY["y"])[int(n[3])], "")
        if n[:4] == "yeti" or n in ("hug", "face"): return (640, 560, "yeti", CLAY["w"], "")
        if n[:4] == "sled": return (280, 130, "log" if k else "rock", (CLAY["b"], CLAY["r"], CLAY["n"], CLAY["b"], CLAY["w"], CLAY["g"])[k], "")
        if n[:4] == "puff": return (320, 280, "puff", CLAY["w"], "")
        return dict(ramp=(330, 190, "ramp", CLAY["w"], ""), ball=(300, 300, "ball", CLAY["w"], ""), coin=(200, 200, "coin", CLAY["y"], ""), flag=(120, 330, "flag", CLAY["r"], "")).get(n) or (240, 240, "icon", list(CLAY.values())[sum(map(ord, n)) % 4], n)
    for sheet, names, size in SHEETS:
        if sheet in missing:
            for n in names: stand(n, *shape(n))
    mark.write_text("Some pictures are stand-ins: " + ", ".join(missing) + "\n", newline="\n")
if missing and "--stand-in" not in sys.argv: mark.write_text("Not drawn yet: " + ", ".join(missing) + "\n", newline="\n"); print("NOT DRAWN YET: " + ", ".join(missing))
print("\n".join(f"{n} {s} {k} KB" for n, s, k in made if "--stand-in" not in sys.argv))
if "--sheet" in sys.argv:
    W = 1600; board = Image.new("RGB", (W, 2400), (120, 120, 110)); x = y = row = 0
    for n in dict.fromkeys(m[0] for m in made):
        im = Image.open(OUT / f"{n}.png").convert("RGBA"); im.thumbnail((190, 190))
        if x + im.width > W: x = 0; y += row; row = 0
        board.paste(im, (x, y), im); x += im.width + 8; row = max(row, im.height + 8)
    board.crop((0, 0, W, y + row)).save(sys.argv[sys.argv.index("--sheet") + 1], quality=88)
