"""Rides down the hills by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
While a ride runs the time on the screen changes all the time, and a screen-reader dump (uiautomator) waits for a quiet second that never comes.
So a running ride is read from what the debug build writes to the log (tag "sseolmae": "hill 1", "go", "steer -1", "pos 123 47 100" once a second
(metres down, tenths of a metre across, tenths of a metre a second), "gift 3 140", "bump 2 151", "done 3120 7 2" (ticks, gifts, falls), "stood",
"held", "goes", and where the two side marks are: "key -1 x0 y0 x1 y1"), and the screen itself only where it stands still:
before the start, while time waits to be sent on, behind a panel, after the end. The save is read too, in the debug build.
A touch takes the emulator about half a second, far too slow to steer by: the script holds a side for a while and sees the sled go there,
and otherwise lets the sled run. It falls over things on the way, which costs time and nothing else, and is down in about a minute.
"""
import queue, re, subprocess, sys, threading, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.sseolmae.debug"
OUT.mkdir(parents=True, exist_ok=True)
LEFT, RIGHT, TICKS, TUMBLE = -1, 1, 60, 45
HAPPENED = ("hill", "go", "steer", "pos", "gift", "bump", "done", "stood", "held", "goes")
HINT, ON, RULES = "왼쪽이나 오른쪽을 누르고 있으면", "누르면 이어서 가요", "썰매를 타고"
# The hills as the game has them: name, metres, top speed in metres a second, gifts.
HILLS = [("동산", 300, 8, 8), ("뒷산", 500, 10, 12), ("큰산", 800, 12, 18)]

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true") if PKG.endswith(".debug") else ""

class Log:
    """What the debug build says as it happens, each word with the moment it arrived here."""
    def __init__(self):
        subprocess.run(["adb", "logcat", "-c"], check=False, timeout=60)
        self.p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "sseolmae:D"], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self.q = queue.Queue(); self.all = []; self.keys = {}
        threading.Thread(target=self.read, daemon=True).start()
    def read(self):
        for line in self.p.stdout: self.q.put((time.time(), line.decode("utf-8", "replace").split()))
    def take(self, wait=0.0):
        """Takes in what was said since the last call; waits up to `wait` seconds for the first of it."""
        got = []
        try:
            got.append(self.q.get(timeout=wait) if wait > 0 else self.q.get_nowait())
            while True: got.append(self.q.get_nowait())
        except queue.Empty: pass
        for t, w in got:
            if not w: continue
            if w[0] == "key" and len(w) == 6: self.keys[int(w[1])] = tuple(int(v) for v in w[2:])
            elif w[0] in HAPPENED: self.all.append((t, w))
    def said(self, word, since=0.0, until=None): self.take(); return [w for t, w in self.all if w[0] == word and t >= since and (until is None or t < until)]
    def wait(self, word, seconds, since):
        """The first time `word` is said after the moment `since`, waited for up to some seconds from now; None if it is not said."""
        end = time.time() + seconds
        while True:
            x = self.said(word, since)
            if x or time.time() >= end: return x[0] if x else None
            self.take(.3)

def screen(tries=4):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the slope: it is told to wait. A screen that could not be read is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if m and tries: x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1); return screen(tries - 1)
    if "<node" not in xml and tries: time.sleep(.3); return screen(tries - 1)
    return xml
def tap(p, rest=.15): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(rest)
def check(ok, what, seconds=8):
    """ok may be a function: it is then asked again for a few seconds."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.4); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok:
        shot("failed"); xml = screen(); (OUT / "failed.xml").write_text(xml, "utf-8")
        print("on the screen:", says(xml)[:30], "| saved:", saved(), "| the log's last words:", [" ".join(w) for t, w in log.all[-25:]], flush=True)
        raise SystemExit(what)
def nodes(xml):
    out = []
    for n in re.findall(r"<node [^>]*>", xml):
        words = re.search(r'content-desc="([^"]+)"', n) or re.search(r'text="([^"]+)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if words and b: out.append((words[1], tuple(int(v) for v in b.groups())))
    return out
def says(xml=None): return [w for w, b in nodes(xml or screen())]
def middle(b): return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
def find(words, xml=None, starts=False):
    b = next((b for w, b in nodes(xml or screen()) if (w.startswith(words) if starts else w == words)), None)
    return middle(b) if b else None
def named(words, xml=None, starts=False): return find(words, xml, starts) is not None
def slope(xml=None):
    """The slope as a still screen tells it: the time in tenths of a second, the gifts and how many there are, the hill, and which panel is up. None while it cannot be read."""
    xml = xml or screen(); g = {"xml": xml, "time": None, "gifts": None, "all": None, "hill": None, "panel": None}
    for w in says(xml):
        if x := re.fullmatch(r"시간 (\d+)\.(\d)초", w): g["time"] = int(x[1]) * 10 + int(x[2])
        elif x := re.fullmatch(r"선물 (\d+)개, 모두 (\d+)개", w): g["gifts"], g["all"] = int(x[1]), int(x[2])
        elif x := re.fullmatch(r"눈 언덕, (.+)", w): g["hill"] = x[1]
        elif re.fullmatch(r".+ \d+미터\. .+", w): g["panel"] = "hills"
        elif w.startswith(RULES): g["panel"] = "rules"
        elif x := re.fullmatch(r"넘어진 횟수 (\d+)번", w): g["panel"] = "end"; g["falls"] = int(x[1])
    return g if g["time"] is not None else None
def saved():
    """What is written down (the debug build only): for each hill the fastest ride in ticks and the most gifts."""
    b = re.search(r'name="best">1;([\d;]+)<', save()); return tuple(int(v) for v in b[1].split(";")) if b else None
def written(ticks): t = ticks * 10 // TICKS; return f"{t // 10}.{t % 10}"
def start(fresh=False):
    """Opens the game, `fresh` with nothing written down at all (the debug build only). It opens on the panel of hills. Gives the slope as it came up."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}")
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.sseolmae.ui.MainActivity"); began = time.time(); g = slope()
    while not g:
        if time.time() - began > 40: check(False, "the slope came up")
        time.sleep(1); g = slope()
    return g
def hold(side, seconds):
    """Holds a finger on one half of the slope for a while (the call returns when it is lifted)."""
    x = WIDE // 4 if side == LEFT else WIDE * 3 // 4; sh(f"input swipe {x} {HIGH // 2} {x} {HIGH // 2} {int(seconds * 1000)}")
def across(since): return [int(w[2]) for w in log.said("pos", since)]
def entry(name):
    """A hill on the panel of hills. (Its name alone is also written at the top of the screen; on the panel it is said together with its length and record.)"""
    return find(name + " ", starts=True)
def pick(name):
    t = time.time(); tap(entry(name)); w = log.wait("hill", 6, t); check(w is not None and HILLS[int(w[1])][0] == name, f"a ride on {name} is set up: {w}")
    g = slope(); check(g is not None and g["panel"] is None and g["hill"] == name and g["time"] == 0 and g["gifts"] == 0 and named(HINT, g["xml"], starts=True), f"{name} waits at its start, the clock at nothing")
    return g

adb("install", "-r", DEBUG); log = Log(); WIDE, HIGH = (int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
g = start(fresh=True); shot("1-hills")
check(g["panel"] == "hills" and all(named(f"{n} {m}미터. 기록 없음, 선물 {k}개", g["xml"]) for n, m, s, k in HILLS), "it opens on the three hills, none ridden yet")
check(saved() is None, "nothing is written down yet")
g = pick("동산"); shot("2-start"); log.take(); check(len(log.keys) == 2 and g["all"] == 8, f"the two side marks are laid out: {log.keys}")
HELP = find("놀이 방법", g["xml"]); PICK = find("언덕 고르기", g["xml"])
tap(HELP); check(lambda: (slope() or {}).get("panel") == "rules", "the rules open"); shot("3-rules"); sh("input keyevent 4"); check(lambda: (lambda s: s is not None and s["panel"] is None and named(HINT, s["xml"], starts=True))(slope()), "back closes them")
tap(find("소리 끄기")); check(lambda: named("소리 켜기"), "the sound can be turned off")
g = start(); check(g["panel"] == "hills" and named("소리 켜기", g["xml"]), "and stays off"); pick("동산"); tap(find("소리 켜기")); check(lambda: named("소리 끄기"), "and on again")
time.sleep(2); check(not log.said("go") and not log.said("pos"), "nothing runs before the first press")

# Off: a finger held on the right half slides the sled to the right, and let go it runs straight; then the same to the left.
t0 = time.time(); hold(RIGHT, 1.6); check(log.wait("go", 3, t0) is not None, "a press sets it off")
check(lambda: [int(w[1]) for w in log.said("steer", t0)][:2] == [RIGHT, 0], f"the side held is taken, and let go of")
time.sleep(1.2); xs = across(t0); check(xs and max(xs) > 62, f"held to the right it went right of the middle (tenths of a metre across, the middle is 50): {xs}")
t1 = time.time(); hold(LEFT, 2.6); time.sleep(1.2); xs = across(t1); check(xs and min(xs) < max(across(t0)) - 15, f"held to the left it came back to the left: {xs}")
shot("4-riding")

# Out of sight time stands still, and it waits to be sent on when the slope is back.
home = time.time(); sh("input keyevent 3"); away = time.time(); time.sleep(5); sh(f"am start -W -n {PKG}/com.jeiel85.sseolmae.ui.MainActivity"); time.sleep(2.5)
log.take(); during = [w for t, w in log.all if w[0] in ("pos", "bump", "gift", "done") and t > away + 1.5]; check(not during and log.said("held", home), f"nothing runs while the slope is out of sight, nor when it is back ({during[:3]})")
g = slope(); shot("5-waiting"); check(g is not None and g["panel"] is None and named(ON, g["xml"]) and g["gifts"] == len(log.said("gift", t0)), f"it waits where it was: {g and g['time']} tenths of a second, {g and g['gifts']} gifts")
before = g["time"]; time.sleep(2); check(lambda: (slope() or {}).get("time") == before, "the clock stands while it waits")
t = time.time(); tap((WIDE // 2 - 10, HIGH // 2)); check(log.wait("goes", 4, t) is not None, "a press sends it on")
# A panel holds it too: the rules, and the hills.
t = time.time(); tap(HELP); check(log.wait("held", 6, t) is not None, "opening the rules holds it"); check(lambda: (slope() or {}).get("panel") == "rules", "the rules open in the middle of a ride"); opened = time.time(); time.sleep(3)
log.take(); check(not [w for a, w in log.all if w[0] == "pos" and a > opened + 1.2], "nothing runs behind the rules"); sh("input keyevent 4"); check(lambda: (lambda s: s is not None and s["panel"] is None and named(ON, s["xml"]))(slope()), "and it waits when they are closed")
tap(PICK); check(lambda: (slope() or {}).get("panel") == "hills", "the hills open over a ride that waits"); tap(find("닫기")); check(lambda: (lambda s: s is not None and s["panel"] is None and named(ON, s["xml"]))(slope()), "and closed, the ride still waits")
t = time.time(); tap((WIDE // 2 + 10, HIGH // 2)); check(log.wait("goes", 4, t) is not None, "a press sends it on again")

# Let run, it falls over things, gets up, and comes down: the ride is counted and written down.
done = log.wait("done", 120, t0); check(done is not None, f"the sled comes down: {done}"); ticks, gifts, falls = (int(v) for v in done[1:])
downs = [int(w[1]) for w in log.said("pos", t0)]; check(len(downs) >= 20 and downs == sorted(downs) and downs[-1] <= 300 and max(int(w[3]) for w in log.said("pos", t0)) <= 80, f"once a second it tells how far down it is, never faster than the hill allows: {downs[-8:]}")
check(falls == len(log.said("bump", t0)) and gifts == len(log.said("gift", t0)) and ticks >= 300 / 8 * TICKS + falls * TUMBLE, f"{falls} falls, {gifts} gifts, {ticks} ticks: as they were told on the way, and no faster than the falls allow")
check(log.wait("stood", 8, t0) is not None, "past the finish the sled runs out"); check(lambda: (slope() or {}).get("panel") == "end", "the end panel comes up"); g = slope(); shot("6-end")
check(named(f"{written(ticks)}초", g["xml"]) and g["time"] == ticks * 10 // TICKS and g["falls"] == falls and named(f"선물 {gifts}개 (모두 8개)", g["xml"]) and named(f"가장 빠른 기록 {written(ticks)}초", g["xml"]) and not named("새 기록", g["xml"]), "the panel says how the ride went; a first ride beats nothing")
check(saved() == (ticks, gifts, 0, 0, 0, 0), f"written down: {saved()}")
# A press beside the panel does nothing any more.
t = time.time(); tap(middle(log.keys[LEFT])); time.sleep(1); check(not log.said("go", t) and not log.said("hill", t) and (slope() or {}).get("panel") == "end", "after the end a press on the slope does nothing")
t = time.time(); tap(find("다시 타기", g["xml"])); w = log.wait("hill", 5, t); check(w is not None and w[1] == "0", "again, on the same hill"); g = slope()
check(g is not None and g["panel"] is None and g["time"] == 0 and g["gifts"] == 0 and named(HINT, g["xml"], starts=True), "a new ride waits at the start")
tap(PICK); check(lambda: named(f"동산 300미터. 가장 빠른 기록 {written(ticks)}초, 선물 {gifts}개 (모두 8개)"), "the hills show what was ridden"); g = pick("뒷산"); check(g["all"] == 12, "the next hill has its own gifts")

# Other shapes of screen: opened anew in each, the two side marks are whole on the screen and large enough.
def whole(what, dp, wide, high):
    log.take(); log.keys.clear(); start(); tap(entry("동산")); g = slope(); log.take(); small = [k for k in log.keys.values() if k[2] - k[0] < 56 * dp or k[3] - k[1] < 56 * dp]; out = [k for k in log.keys.values() if k[0] < 0 or k[1] < 0 or k[2] > wide or k[3] > high]
    shot(what.replace(" ", "-")); check(len(log.keys) == 2 and not small and not out and g is not None and g["panel"] is None and named(HINT, g["xml"], starts=True), f"{what}: both side marks, none too small {small[:2]} or off the screen {out[:2]}")
sh("wm size 720x1280; wm density 320"); time.sleep(2); whole("a small phone", 2.0, 720, 1280)
sh("wm size reset; wm density reset; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); whole("on its side", 2.625, HIGH, WIDE)
sh("settings put system user_rotation 0"); time.sleep(3); sh("settings put system font_scale 1.3"); time.sleep(2); whole("large letters", 2.625, WIDE, HIGH)
sh("settings put system font_scale 1.0"); time.sleep(1)

# The release build says nothing to the log: a ride is set off, let run for a while, and held by the rules to read its clock.
adb("uninstall", PKG); adb("install", "-r", RELEASE); PKG = "com.jeiel85.sseolmae"
g = start(); check(g["panel"] == "hills" and named("동산 300미터. 기록 없음, 선물 8개", g["xml"]), "the release build opens on the hills"); tap(entry("동산")); g = slope()
check(g is not None and g["panel"] is None and g["time"] == 0 and named(HINT, g["xml"], starts=True), "the release build's hill waits at its start")
hold(RIGHT, 1.5); time.sleep(2); tap(find("놀이 방법", g["xml"])); check(lambda: (slope() or {}).get("panel") == "rules", "the release build's rules open in a ride"); g = slope(); shot("9-release")
check(g["time"] >= 20, f"the release build rides: {g['time']} tenths of a second on the clock")
# (Only this app's crashes: another app of the emulator may well have crashed meanwhile.)
crashes = adb("logcat", "-b", "crash", "-d"); bad = [l for l in crashes.splitlines() if "com.jeiel85.sseolmae" in l]
check(not bad, f"nothing crashed: {bad[:3]}")
print("all good", flush=True)
