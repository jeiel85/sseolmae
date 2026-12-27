"""Makes every sound and the music of the game (assets/sound/*.ogg). Nothing is recorded or taken from elsewhere: snow that crunches, sleds that knock together, voices, an avalanche, and a small winter band (tuba, accordion, clarinet, glockenspiel, sleigh bells) are worked out here.

python tools/sound.py [name ...]     (needs numpy, scipy and ffmpeg)
"""
import subprocess, sys
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
R = 44100; OUT = Path(__file__).resolve().parent.parent / "assets/sound"; rng = np.random.default_rng(3)

def t(s): return np.arange(int(R * s)) / R
def noise(s): return rng.standard_normal(int(R * s))
def band(x, lo, hi, order=2):
    lo = max(lo, 20); hi = min(hi, R / 2 - 200); return sosfilt(butter(order, [lo, hi], "band", fs=R, output="sos"), x)
def low(x, f, order=2): return sosfilt(butter(order, f, "low", fs=R, output="sos"), x)
def high(x, f, order=2): return sosfilt(butter(order, f, "high", fs=R, output="sos"), x)
def decay(s, k, attack=.001): x = t(s); return np.exp(-k * x) * np.minimum(1, x / attack)
def mix(*parts):
    """(when, sound, how loud) laid over one another."""
    n = max(int(R * a) + len(x) for a, x, _ in parts); out = np.zeros(n)
    for a, x, g in parts: i = int(R * a); out[i:i + len(x)] += x * g
    return out
def room(x, s=.5, wet=.25, tone=3500):
    ir = low(noise(s) * np.exp(-6.5 / s * t(s)), tone); ir /= np.sqrt((ir ** 2).sum()); return mix((0, x, 1), (.012, fftconvolve(x, ir), wet))
def grains(s, count, lo, hi, k, shape=lambda u: 1):
    """Many tiny clicks: thick at first, then thinning out."""
    out = np.zeros(int(R * s))
    for _ in range(count):
        u = rng.random() ** 1.8; at = int(u * s * R * .9); f = rng.uniform(lo, hi); d = rng.uniform(.01, .05); g = np.sin(2 * np.pi * f * t(d) + rng.random() * 6) * decay(d, k / d, .0004) * rng.uniform(.3, 1) * shape(u); end = min(len(out), at + len(g)); out[at:end] += g[:end - at]
    return out
def boom(f0, f1, s, k): x = t(s); f = f1 + (f0 - f1) * np.exp(-x * 14); return np.sin(2 * np.pi * np.cumsum(f) / R) * decay(s, k, .003)
def pluck(f, s, bright=.5, damp=.996):
    """A string, plucked (Karplus and Strong)."""
    n = int(R / f); buf = low(rng.uniform(-1, 1, n), 800 + bright * 7000); out = np.empty(int(R * s)); prev = 0.0
    whole = len(out) // n + 1; line = buf.copy(); parts = []
    for _ in range(whole): parts.append(line); line = damp * .5 * (line + np.roll(line, 1))
    return np.concatenate(parts)[:len(out)] * np.minimum(1, t(s)[:len(out)] / .001)
def bar(f, s, k=7): x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-k * x) + .35 * np.sin(2 * np.pi * f * 3.93 * x) * np.exp(-k * 3 * x) + .1 * np.sin(2 * np.pi * f * 9.2 * x) * np.exp(-k * 7 * x)) * np.minimum(1, x / .0015)
def hz(n): return 440 * 2 ** ((n - 69) / 12)

def save(name, x, peak=.85, loop=False, quality=4):
    x = np.asarray(x, float); x = x / max(1e-9, np.abs(x).max()) * peak
    if not loop: n = min(len(x), 900); x[-n:] *= np.linspace(1, 0, n)
    raw = (np.clip(np.tanh(x * 1.05), -1, 1) * 32000).astype("<i2").tobytes(); path = OUT / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(R), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", str(path)], input=raw, check=True)
    print(f"{name:10} {len(x) / R:5.2f} s {path.stat().st_size // 1024:4} KB")

def bell(f, s=1.0, hard=.6): x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-3.6 * x) + hard * .45 * np.sin(2 * np.pi * f * 2.76 * x) * np.exp(-8 * x) + hard * .3 * np.sin(2 * np.pi * f * 5.4 * x) * np.exp(-19 * x)) * np.minimum(1, x / .001) * np.minimum(1, (s - x) / .02).clip(0, 1)
def smack(hard=1.0, deep=1.0):
    """Something flat dropped on wood: the crack, the air under it, the wood."""
    s = .24; return mix((0, high(noise(.02), 2600) * decay(.02, 190, .0002), 1.1 * hard), (0, band(noise(.07), 700, 3600) * decay(.07, 60, .0004), .9), (.001, boom(210 * deep, 84 * deep, s, 24), .9), (.004, bar(330 * deep, .12, 34), .35))
def wood(f=900, s=.12, k=38, hollow=.5): x = t(s); return mix((0, np.sin(2 * np.pi * f * x) * np.exp(-k * x) + hollow * np.sin(2 * np.pi * f * 1.47 * x) * np.exp(-k * 1.6 * x) + .3 * np.sin(2 * np.pi * f * 2.9 * x) * np.exp(-k * 3 * x), 1), (0, band(noise(.012), 1500, 7000) * decay(.012, 260, .0002), .6))
def clack(f=1.0): return mix((0, wood(1150 * f, .14, 34), .8), (.003, wood(760 * f, .16, 30), .6), (.0, low(noise(.09), 900) * decay(.09, 50, .001), .5))
def coin(f=1.0, s=.34): x = t(s); return (np.sin(2 * np.pi * 2480 * f * x) * np.exp(-13 * x) + .6 * np.sin(2 * np.pi * 3710 * f * x) * np.exp(-17 * x) + .4 * np.sin(2 * np.pi * 5920 * f * x) * np.exp(-26 * x)) * np.minimum(1, x / .0006)
def whoosh(s, lo, hi): x = np.linspace(0, 1, int(R * s)); return (band(noise(s), lo, hi)) * np.sin(np.pi * x) ** 1.6
def iron(f=1.0, s=.3, k=16): """Cast iron touched with a hook: short, dull, many tones."""; x = t(s); return sum(a * np.sin(2 * np.pi * h * f * x + a * 5) * np.exp(-k * d * x) for h, a, d in ((612, 1, 1), (1011, .8, 1.3), (1690, .7, 1.7), (2470, .5, 2.2), (3820, .35, 3), (5230, .2, 4))) * np.minimum(1, x / .0006)
def voice(freq, s, form, breath=.08):
    """A throat: a buzzing tone through formants that move. `freq`, `form`: values over the length."""
    n = int(R * s); at = np.linspace(0, 1, n); f = np.interp(at, np.linspace(0, 1, len(freq)), freq); p = 2 * np.pi * np.cumsum(f) / R; y = sum(np.sin(h * p) / h ** .75 for h in range(1, 16)); y += noise(s)[:n] * breath * 4; out = np.zeros(n)
    for w, up in ((1, 1), (.6, 2.1)):
        for i, u in enumerate(form): out += band(y, u * up * .82, u * up * 1.2) * np.clip(1 - abs(at * (len(form) - 1) - i), 0, 1) * w
    return out * np.minimum(1, at / .08) * np.minimum(1, (1 - at) / .25)
def tone(n, s, kind="box", soft=1.0):
    """accordion ("box"): two reeds a little apart, bellows; clarinet ("clar"): odd partials, breath."""
    x = t(s); f = hz(n); env = np.minimum(1, x / (.035 if kind == "box" else .03)) * np.minimum(1, (s - x) / .05).clip(0, 1)
    if kind == "box": y = sum(np.sin(2 * np.pi * f * d * h * x + h) / h ** 1.05 for d in (.9972, 1.0031) for h in range(1, 12)); y = low(y, 3400) * (1 + .05 * np.sin(2 * np.pi * 5.6 * x)); return y * env * .5 * soft
    v = .22 * np.minimum(1, np.maximum(0, x - .18) / .25) * np.sin(2 * np.pi * 5.1 * x); p = 2 * np.pi * np.cumsum(f * 2 ** (v / 12)) / R; return (sum(a * np.sin(h * p) for h, a in ((1, 1), (2, .06), (3, .42), (5, .2), (7, .09), (9, .04))) + band(noise(s), 1500, 5000) * .03) * env * soft
def bass(n, s=.5): return low(pluck(hz(n), s, .22, .994), 900) * np.exp(-3.2 * t(s)) + boom(hz(n) * 1.5, hz(n), s, 7) * .55
def chop(ns, s=.13): return mix(*[(i * .006, pluck(hz(n), s, .55, .985) * decay(s, 16, .001), .5) for i, n in enumerate(ns)])
def brush(s=.16, k=17, g=1.0): return band(noise(s), 2200, 9500) * decay(s, k, .012) * g
def handbell(f=1560, s=1.1): return mix((0, bell(f, s, .5), .7), (.09, bell(f, s - .1, .5), .45), (.18, bell(f, s - .2, .5), .3))

def ring(freqs, s, k): x = t(s); return sum(a * np.sin(2 * np.pi * f * x + a * 3) * np.exp(-d * k * x) for f, a, d in freqs) * np.minimum(1, x / .0005)
def stone(f=1.0):
    """Two polished stones on a wooden board: a hard bright click, the board answers."""
    return mix((0, ring(((2350 * f, 1, 1), (3610 * f, .7, 1.2), (5480 * f, .5, 1.7), (7900 * f, .25, 2.4)), .10, 62), .8), (0, high(noise(.006), 3000), .5), (.001, wood(620 * f, .12, 44, .6), .55))
def glide(f0, f1, s, shape=1.0): x = np.linspace(0, 1, int(R * s)); f = f0 * (f1 / f0) ** (x ** shape); return np.sin(2 * np.pi * np.cumsum(f) / R)
def swell(s, up=.1, down=.3): x = np.linspace(0, 1, int(R * s)); return np.minimum(1, x / up) * np.minimum(1, (1 - x) / down)
def clap(g=1.0): return mix(*[(d, band(noise(.05), 900, 5200) * decay(.05, 80, .0004), a * g) for d, a in ((0, .5), (.011, .6), (.021, 1.0))])
def whistle(n, s): x = t(s); v = .16 * np.minimum(1, np.maximum(0, x - .12) / .2) * np.sin(2 * np.pi * 5.6 * x); f = hz(n) * 2 ** ((v - .5 * np.exp(-x * 40)) / 12); p = 2 * np.pi * np.cumsum(f) / R; return (np.sin(p) + .06 * np.sin(2 * p) + band(noise(s), 1500, 6000) * .05) * np.minimum(1, x / .03) * np.minimum(1, (s - x) / .06).clip(0, 1)

def crunch(s=.22, g=1.0, lo=700, hi=5200): return mix((0, grains(s, 90, lo, hi, 9), .8 * g), (0, band(noise(s), 500, 3200) * decay(s, 17, .003), .8 * g), (0, low(noise(s), 420) * decay(s, 22, .002), .7 * g))
def jingle(s=.16, k=26): x = t(s); return sum(a * np.sin(2 * np.pi * f * x + f) for f, a in ((4120, 1), (5230, .8), (6480, .7), (7710, .5), (9150, .4))) * np.exp(-k * x) * np.minimum(1, x / .001) * (.8 + .2 * np.sin(2 * np.pi * 31 * x))
def tuba(n, s=.34): x = t(s); f = hz(n); return low(sum(np.sin(2 * np.pi * f * h * x + h * .4) / h ** 1.15 for h in range(1, 9)), 760) * np.minimum(1, x / .018) * np.exp(-3.4 * x) * np.minimum(1, (s - x) / .04).clip(0, 1)
def rumble(s, g=1.0): x = np.linspace(0, 1, int(R * s)); return (low(noise(s), 150) * 1.6 + band(noise(s), 160, 900) * .5) * np.sin(np.pi * x) ** .7 * g

S = {}
S["coin"] = lambda: (mix((0, coin(1.0, .26), .7), (.045, coin(1.26, .26), .6)), .5)
S["got"] = lambda: (mix((0, wood(420, .09, 48), .6), (.0, bar(784, .3, 11), .5), (.05, bar(1175, .4, 9), .55), (.03, jingle(.2, 18), .16)), .62)
S["hey"] = lambda: (room(voice([330, 520, 480], .26, [640, 1250, 980], .05), .25, .14), .55)
S["merge"] = lambda: (room(mix(*[(k * .055, bar(hz(n), .6, 6), .42) for k, n in enumerate((67, 71, 74, 79, 83, 86))], (0, boom(200, 70, .3, 12), .9), (.26, tuba(43, .5), .7), (.26, bell(hz(98), .8, .4), .3), *[(.05 + k * .05, jingle(.22, 14), .14) for k in range(5)]), .35, .18), .88)
S["whiff"] = lambda: (mix((0, whoosh(.24, 900, 5200), 1), (.05, glide(700, 1500, .13) * swell(.13, .2, .5), .16)), .55)
S["poof"] = lambda: (mix((0, crunch(.3, 1, 500, 3000), .8), (0, boom(190, 80, .16, 22), .8), (.02, whoosh(.22, 300, 1800), .5), (.05, wood(900, .06, 60), .25)), .8)
S["crunch"] = lambda: (mix((0, smack(1.1, .9), .9), (0, crunch(.34), .8), *[(.03 + rng.random() * .16, wood(rng.uniform(420, 1300), .08, 46), .35) for _ in range(7)]), .88)
S["boing"] = lambda: (mix((0, sum(np.sin(h * 2 * np.pi * np.cumsum(150 * (1 + .55 * np.sin(2 * np.pi * 17 * t(.5)) * np.exp(-6 * t(.5)))) / R) / h for h in (1, 2, 3)) * decay(.5, 7, .002), .9), (0, low(noise(.06), 800) * decay(.06, 60, .001), .7)), .75)
S["crash"] = lambda: (room(mix((0, smack(1.2, .7), 1.1), (0, boom(150, 42, .5, 9), 1.1), (.01, crunch(.5, 1, 400, 4200), .9), *[(.06 + rng.random() ** 1.4 * .4, wood(rng.uniform(240, 900), .12, 34), .4) for _ in range(9)], (.12, jingle(.3, 12), .16)), .5, .22), .95)
S["hop"] = lambda: (mix((0, glide(260, 720, .16, .7) * swell(.16, .06, .5), .6), (0, whoosh(.3, 500, 2600), .7), (.02, jingle(.2, 16), .14)), .6)
S["land"] = lambda: (mix((0, boom(150, 58, .22, 17), 1), (0, crunch(.26, 1, 400, 3000), .8), (.01, jingle(.24, 14), .16)), .8)
S["gulp"] = lambda: (mix((0, rumble(.5), .5), (.02, crunch(.25, .7), .5), (.10, voice([170, 110, 240], .3, [420, 300, 760], .12), .9), (.34, glide(420, 150, .1) * swell(.1, .1, .5), .5)), .85)
S["full"] = lambda: (room(mix(*[(k * .06, bar(hz(n), .4, 9), .42) for k, n in enumerate((62, 67, 71, 74))], *[(k * .06, jingle(.2, 18), .22) for k in range(6)], (.24, bell(hz(86), .7, .4), .4)), .3, .15), .72)
S["boost"] = lambda: (room(mix((0, boom(90, 220, .5, 4), .8), (0, whoosh(.9, 400, 5200), .9), (.02, voice([300, 520, 610, 560], .55, [600, 900, 1150, 1000], .06), .6), *[(k * .075, jingle(.24, 14), .26) for k in range(9)], (0, tuba(43, .3), .6), (.15, tuba(50, .5), .6)), .4, .2), .92)
S["whoosh"] = lambda: (whoosh(.4, 260, 2400), .7)
S["won"] = lambda: (room(mix(*[(a, tone(n, d, "box"), .28) for a, n, d in ((0, 67, .13), (.15, 71, .13), (.30, 74, .13), (.45, 79, .26), (.75, 76, .13), (.90, 79, .75), (.90, 74, .75), (.90, 83, .75))], *[(a, bar(hz(n + 12), .5, 7), .3) for a, n in ((0, 67), (.15, 71), (.30, 74), (.45, 79), (.75, 76), (.90, 79), (.90, 83))], (0, tuba(43), .8), (.45, tuba(48), .8), (.9, tuba(43, .7), 1), *[(k * .15, jingle(.2, 16), .2) for k in range(9)], (.9, clap(), .5)), .5, .2), .92)
S["lost"] = lambda: (room(mix((0, rumble(1.7), 1.1), (.05, crunch(.8, 1, 300, 3000), .6), *[(.35 + a, tone(n, d, "clar"), .42) for a, n, d in ((0, 67, .22), (.26, 66, .22), (.52, 65, .22), (.78, 64, .8))], (1.13, tuba(36, .8), .8), (1.55, wood(700, .1, 40), .25)), .7, .25), .85)
S["over"] = lambda: (room(mix(*[(a, bar(hz(n), .9, 5), .4) for a, n in ((0, 62), (.18, 67), (.36, 71), (.54, 74), (.54, 79))], (0, tuba(43, .4), .7), (.54, tuba(38, .9), .8), *[(k * .18, jingle(.2, 16), .18) for k in range(4)]), .6, .22), .75)
S["part"] = lambda: (mix((0, wood(480, .1, 40), .5), (.02, bar(988, .4, 8), .4), (.1, bar(1480, .6, 7), .45), (.1, jingle(.24, 14), .16)), .65)
S["wrong"] = lambda: (mix((0, wood(240, .14, 26, .9), .9), (.1, wood(200, .16, 24, .9), .8)), .55)
S["button"] = lambda: (mix((0, low(noise(.05), 1100) * decay(.05, 70, .001), .8), (0, wood(560, .07, 58), .6)), .5)
S["pop"] = lambda: (mix((0, glide(280, 980, .09, .7) * swell(.09, .08, .4), .9), (.05, wood(900, .05, 70), .3)), .55)

def band_(slow):
    """The winter band, in G. On the slope: a galloping polka, tuba and accordion, the tune handed from the clarinet to the glockenspiel, sleigh bells all the way. At the title: the same tune by the stove, a music box over a slow accordion."""
    global rng; rng = np.random.default_rng(4 if slow else 9); beat = 60 / (88 if slow else 152); per = 4; bars = 16; total = int(R * beat * per * bars); out = np.zeros(total + R * 4)
    def at(bar_, b, x, g): i = max(0, int(((bar_ * per + b) * beat + rng.normal(0, .003)) * R)); out[i:i + len(x)] += x[:len(out) - i] * g * rng.uniform(.93, 1.06)
    G = (43, 38, (59, 62, 67)); D = (38, 45, (60, 62, 66)); C = (36, 43, (60, 64, 67)); Em = (40, 47, (59, 64, 67)); Am = (45, 40, (60, 64, 69)); chords = [G, G, D, G, C, G, D, G, Em, Am, D, G, C, G, D, G]
    T = [[(0, 74, .5), (.5, 71, .5), (1, 74, .5), (1.5, 79, .5), (2, 83, 1), (3, 79, 1)], [(0, 81, .5), (.5, 79, .5), (1, 78, .5), (1.5, 79, .5), (2, 74, 1.8)], [(0, 72, .5), (.5, 74, .5), (1, 78, .5), (1.5, 81, .5), (2, 84, 1), (3, 81, 1)], [(0, 83, .5), (.5, 81, .5), (1, 79, .5), (1.5, 78, .5), (2, 79, 1.4)],
         [(0, 76, .5), (.5, 79, .5), (1, 84, .5), (1.5, 88, .5), (2, 86, 1), (3, 84, 1)], [(0, 83, .5), (.5, 84, .5), (1, 83, .5), (1.5, 81, .5), (2, 79, 1), (3, 74, 1)], [(0, 78, .5), (.5, 79, .5), (1, 81, .5), (1.5, 83, .5), (2, 84, .5), (2.5, 81, .5), (3, 78, 1)], [(0, 79, 1), (1, 83, .5), (1.5, 81, .5), (2, 79, 1.4)],
         [(0, 83, 1), (1, 79, .5), (1.5, 76, .5), (2, 79, 1), (3, 83, 1)], [(0, 84, 1), (1, 81, .5), (1.5, 76, .5), (2, 81, 1), (3, 84, 1)], [(0, 86, .5), (.5, 84, .5), (1, 83, .5), (1.5, 81, .5), (2, 78, 1), (3, 81, 1)], [(0, 83, .5), (.5, 86, .5), (1, 83, .5), (1.5, 79, .5), (2, 74, 1.4)],
         [(0, 76, .5), (.5, 78, .5), (1, 79, .5), (1.5, 81, .5), (2, 84, 1), (3, 88, 1)], [(0, 86, .5), (.5, 83, .5), (1, 79, .5), (1.5, 83, .5), (2, 86, 1.8)], [(0, 84, .5), (.5, 83, .5), (1, 81, .5), (1.5, 79, .5), (2, 78, .5), (2.5, 76, .5), (3, 74, .5), (3.5, 78, .5)], [(0, 79, 1), (1, 74, .5), (1.5, 71, .5), (2, 67, 1.4)]]
    for b in range(bars):
        one, five, ch = chords[b]
        if slow:
            at(b, 0, tuba(one, 1.0), .34); [at(b, 0, tone(n, beat * 3.7, "box"), .035) for n in ch]; [at(b, .5 * k, pluck(hz(n), 1.3, .3, .997) * decay(1.3, 2.6, .002), .09) for k, n in enumerate((ch[0], ch[1], ch[2], ch[1], ch[0], ch[1], ch[2], ch[1]))]
            for q, n, d in T[b]: at(b, q, bell(hz(n + 12), 1.3, .2), .12); (b >= 8) and at(b, q, tone(n, beat * d * .95, "clar"), .055)
            (b % 2 == 1) and at(b, 3, jingle(.4, 9), .035)
        else:
            [at(b, q, tuba(n, .26), .52) for q, n in ((0, one), (1, five), (2, one), (3, five))]; [at(b, q + .5, mix(*[(0, tone(n, .12, "box"), .33) for n in ch]), .20) for q in range(4)]
            [at(b, k * .5, jingle(.11, 34), .085 if k % 2 == 0 else .05) for k in range(8)]; [at(b, q, brush(.06, 48), .16) for q in (.5, 1.5, 2.5, 3.5)]; at(b, 0, boom(110, 52, .15, 20), .36); at(b, 2, boom(110, 52, .15, 20), .30)
            lead = b // 8
            for q, n, d in T[b]: at(b, q, tone(n, beat * d * .86, "clar"), .17 if lead == 0 else .07); at(b, q, bar(hz(n + 12), .34, 9), .09 if lead == 0 else .19); (lead == 1) and at(b, q, tone(n - (3 if n % 12 in (7, 2, 9, 4) else 4), beat * d * .8, "box"), .05)
            if b % 4 == 3: [at(b, 3 + k * .25, wood(700 + 150 * k, .05, 60), .14) for k in range(4)]
            if b % 8 == 7: at(b, 3, clap(), .22); at(b, 3.5, clap(), .22)
    ir = low(noise(.5) * np.exp(-9 * t(.5)), 4200); ir /= np.sqrt((ir ** 2).sum()); out = out + fftconvolve(out, ir)[:len(out)] * (.28 if slow else .12); loop = out[:total].copy(); tail = out[total:]; m = min(len(tail), len(loop)); loop[:m] += tail[:m]; return loop
S["room"] = lambda: (band_(True), .6, True, 3)
S["play"] = lambda: (band_(False), .62, True, 3)

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[1:] or S: x, peak, *more = S[name](); save(name, x, peak, *more)
