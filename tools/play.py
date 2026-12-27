"""Rides down the hills by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder> [play | shell]
Two parts that do not need each other (CI runs them side by side): "play" is the slope itself; "shell" is what is around it (see tools/shell.py): the title with its hills and its pages, the pause, the ads, the release build. Without a part named, both.
What happens in a ride is read from what the debug build writes to the log (tag "sseolmae": "hill 1" (a ride on that hill is set up), "go" (three numbers counted: it is off, or goes on), "steer -1",
"pos 123 47 100" once a second (metres down, tenths of a metre across, tenths of a metre a second), "gift 3 140", "bump 2 151", "done 3120 7 2" (ticks, gifts, falls), "stood",
"held", "resumed", "again", "leave", and where the two side marks are: "key -1 x0 y0 x1 y1"). The clock is a picture while it runs: what it shows is said to a screen reader only where the ride stands still,
so it is read off the screen while the ride is stopped, and after the end. The save is read too, in the debug build.
This part opens a hill at once, without ads (--ei hill N --ez ads false).
A touch takes the emulator about half a second, far too slow to steer by: the script holds a side for a while and sees the sled go there,
and otherwise lets the sled run. It falls over things on the way, which costs time and nothing else, and is down in about a minute.
"""
import queue, re, subprocess, sys, threading, time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent)); import shell

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3]); PART = sys.argv[4] if len(sys.argv) > 4 else ""
PKG = "com.jeiel85.sseolmae.debug"
OUT.mkdir(parents=True, exist_ok=True)
LEFT, RIGHT, TICKS, TUMBLE = -1, 1, 60, 45
HAPPENED = ("hill", "go", "steer", "pos", "gift", "bump", "done", "stood", "held", "resumed", "again", "leave", "screen")
RULES = "썰매를 타고"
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
        elif w == "계속하기": g["panel"] = "held"
        elif w.startswith(RULES): g["panel"] = "rules"
        elif x := re.fullmatch(r"넘어진 횟수 (\d+)번", w): g["panel"] = "end"; g["falls"] = int(x[1])
    return g if g["time"] is not None else None
def saved():
    """What is written down (the debug build only): for each hill the fastest ride in ticks and the most gifts."""
    b = re.search(r'name="best">1;([\d;]+)<', save()); return tuple(int(v) for v in b[1].split(";")) if b else None
def written(ticks): t = ticks * 10 // TICKS; return f"{t // 10}.{t % 10}"
def start(hill=0, fresh=False):
    """Opens the game at the top of a hill, `fresh` with nothing written down at all. Gives the moment it was asked for, once the ride is set up."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}"); time.sleep(.4)
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    log.take(); log.keys.clear(); t = time.time(); sh(f"am start -W -n {PKG}/com.jeiel85.sseolmae.ui.MainActivity --ei hill {hill} --ez ads false")
    w = log.wait("hill", 40, t); check(w == ["hill", str(hill)], f"a ride on {HILLS[hill][0]} is set up: {w}"); return t
def off(t, what):
    """Three numbers are counted, and only then does it run."""
    check(log.wait("go", 20, t) == ["go"], f"{what}: counted, the sled is off"); n = next(k for k, (a, w) in enumerate(log.all) if a >= t and w[0] == "go")
    check(not [w for a, w in log.all[:n] if a >= t and w[0] in ("pos", "gift", "bump")], f"{what}: and nothing ran before that")
def hold(side, seconds):
    """Holds a finger on one half of the slope for a while (the call returns when it is lifted)."""
    x = WIDE // 4 if side == LEFT else WIDE * 3 // 4; sh(f"input swipe {x} {HIGH // 2} {x} {HIGH // 2} {int(seconds * 1000)}")
def across(since): return [int(w[2]) for w in log.said("pos", since)]
def panel(): return (slope() or {}).get("panel")
def stopped(t, what):
    """The ride stands still, and says so. Gives the slope as it stands."""
    check(log.wait("held", 6, t) == ["held"], f"{what}: held"); check(lambda: panel() == "held", f"{what}: and says so"); return slope()
def goes_on(what): t = time.time(); tap(find("계속하기")); check(log.wait("resumed", 5, t) == ["resumed"], f"{what}: 계속하기"); off(t, what)

if PART in ("", "play"):
    adb("install", "-r", DEBUG); log = Log(); WIDE, HIGH = (int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
    # Off by itself, after the counting. A finger held on the right half slides the sled to the right, and let go it runs straight; then the same to the left.
    t0 = start(0, fresh=True); shot("1-start"); check(saved() is None, "nothing is written down yet"); off(t0, "the first ride"); check(len(log.keys) == 2, f"the two side marks are laid out: {log.keys}")
    t = time.time(); hold(RIGHT, 1.6); check(lambda: [int(w[1]) for w in log.said("steer", t)][:2] == [RIGHT, 0], "the side held is taken, and let go of")
    time.sleep(1.2); xs = across(t); check(xs and max(xs) > 62, f"held to the right it went right of the middle (tenths of a metre across, the middle is 50): {xs}")
    t1 = time.time(); hold(LEFT, 2.6); time.sleep(1.2); ls = across(t1); check(ls and min(ls) < max(xs) - 15, f"held to the left it came back to the left: {ls}"); shot("2-riding")
    PAUSE = [None]
    def seen(): PAUSE[0] = find("잠깐 멈춤"); return PAUSE[0]
    check(seen, "the button that stops the ride is there to be read while it runs", 15)

    # Out of sight time stands still, and the ride is still stopped when the slope is back.
    home = time.time(); sh("input keyevent 3"); check(log.wait("held", 6, home) == ["held"], "leaving the app holds the ride"); away = time.time(); time.sleep(5); sh(f"am start -W -n {PKG}/com.jeiel85.sseolmae.ui.MainActivity"); time.sleep(2.5)
    log.take(); during = [w for a, w in log.all if w[0] in ("pos", "bump", "gift", "done") and a > away + .5]; check(not during, f"nothing runs while the slope is out of sight, nor when it is back ({during[:3]})")
    check(lambda: panel() == "held", "it is still stopped on coming back", 15); g = slope(); shot("3-held")
    check(g["hill"] == "동산" and g["all"] == 8 and g["gifts"] == len(log.said("gift", t0)) and g["time"] > 20, f"it stands where it was: {g['time']} tenths of a second, {g['gifts']} gifts")
    t = time.time(); tap((WIDE // 2, int(HIGH * .93))); time.sleep(2); check((slope() or {}).get("time") == g["time"] and not log.said("resumed", t), "the clock stands, and a touch beside the panel does nothing")
    tap(find("놀이 방법")); check(lambda: panel() == "rules", "the rules over a stopped ride"); sh("input keyevent 4"); check(lambda: panel() == "held", "and back to it")
    goes_on("come back to"); t = time.time(); check(log.wait("pos", 5, t) is not None, "and it runs")
    # Its button holds it too, and back does.
    t = time.time(); tap(PAUSE[0], 0); h = stopped(t, "by its button"); check(h["time"] >= g["time"], "the clock went on in between"); goes_on("by its button"); t = time.time(); sh("input keyevent 4"); stopped(t, "by back"); goes_on("by back")

    # Let run, it falls over things, gets up, and comes down: the ride is counted and written down.
    done = log.wait("done", 150, t0); check(done is not None, f"the sled comes down: {done}"); ticks, gifts, falls = (int(v) for v in done[1:])
    downs = [int(w[1]) for w in log.said("pos", t0)]; check(len(downs) >= 20 and downs == sorted(downs) and downs[-1] <= 300 and max(int(w[3]) for w in log.said("pos", t0)) <= 80, f"once a second it tells how far down it is, never faster than the hill allows: {downs[-8:]}")
    check(falls == len(log.said("bump", t0)) and gifts == len(log.said("gift", t0)) and ticks >= 300 / 8 * TICKS + falls * TUMBLE, f"{falls} falls, {gifts} gifts, {ticks} ticks: as they were told on the way, and no faster than the falls allow")
    check(log.wait("stood", 8, t0) is not None, "past the finish the sled runs out"); check(lambda: panel() == "end", "the end panel comes up"); g = slope(); shot("4-end")
    check(named(f"{written(ticks)}초", g["xml"]) and g["time"] == ticks * 10 // TICKS and g["falls"] == falls and named(f"선물 {gifts}개 (모두 8개)", g["xml"]) and named(f"가장 빠른 기록 {written(ticks)}초", g["xml"]) and not named("새 기록", g["xml"]), "the panel says how the ride went; a first ride beats nothing")
    check(lambda: saved() == (ticks, gifts, 0, 0, 0, 0), f"written down: {saved()}")
    t = time.time(); tap((WIDE // 2, int(HIGH * .93))); time.sleep(1); check(not log.said("hill", t) and not log.said("steer", t) and panel() == "end", "after the end a touch beside the panel does nothing")
    t = time.time(); tap(find("다시 타기", g["xml"])); check(log.wait("again", 5, t) == ["again"] and log.wait("hill", 5, t) == ["hill", "0"], "again, on the same hill"); off(t, "again")

    # Left on the way, the title offers to go on with it, and says what was ridden; another hill touched there is a new ride.
    t = time.time(); sh("input keyevent 4"); stopped(t, "the second ride"); t = time.time(); tap(find("처음 화면으로")); check(log.wait("leave", 5, t) == ["leave"], "to the title"); check(lambda: named("이어 하기") and all(named(f"{n} {m}미터") for n, m, s, k in HILLS), "with the ride to go on with, and the three hills"); time.sleep(1); shot("5-title")
    t = time.time(); tap(find("뒷산 500미터")); check(log.wait("hill", 5, t) == ["hill", "1"], "another hill is touched: a ride down that one"); off(t, "from the title")
    t = time.time(); sh("input keyevent 4"); g = stopped(t, "the ride on the next hill"); check(g["hill"] == "뒷산" and g["all"] == 12 and g["time"] < 200, "it has its own gifts, and its own clock")

    # Other shapes of screen: opened anew in each, the two side marks are whole on the screen and large enough, and the ride can be held and gone on with.
    def whole(what, dp, wide, high):
        t = start(); off(t, what); log.take(); small = [k for k in log.keys.values() if k[2] - k[0] < 56 * dp or k[3] - k[1] < 56 * dp]; out = [k for k in log.keys.values() if k[0] < 0 or k[1] < 0 or k[2] > wide or k[3] > high]
        shot(what.replace(" ", "-")); check(len(log.keys) == 2 and not small and not out, f"{what}: both side marks, none too small {small[:2]} or off the screen {out[:2]}")
        t = time.time(); sh("input keyevent 4"); stopped(t, what); shot(what.replace(" ", "-") + "-held"); goes_on(what)
    sh("wm size 720x1280; wm density 320"); time.sleep(2); whole("a small phone", 2.0, 720, 1280)
    sh("wm size reset; wm density reset"); time.sleep(2); shell.turn(1); time.sleep(2); whole("on its side", 2.625, HIGH, WIDE)
    shell.turn(0); time.sleep(2); sh("settings put system font_scale 1.3"); time.sleep(2); whole("large letters", 2.625, WIDE, HIGH)
    sh("settings put system font_scale 1.0"); time.sleep(1)
    # (Only this app's crashes: another app of the emulator may well have crashed meanwhile.)
    crashes = adb("logcat", "-b", "crash", "-d"); bad = [l for l in crashes.splitlines() if "com.jeiel85.sseolmae" in l]
    check(not bad, f"nothing crashed: {bad[:3]}")

if PART in ("", "shell"):
    def under_way():
        """Whether the ride that was set up last is off (its three numbers counted)."""
        shell.log.note(); said = shell.log.all; n = max((k for k, l in enumerate(said) if l.startswith("hill ")), default=len(said)); return "go" in said[n:]
    def clock():
        """The time as the screen says it, in tenths of a second; None while it cannot be read."""
        return next((int(m[1]) * 10 + int(m[2]) for w, b in shell.nodes(shell.screen()) if (m := re.fullmatch(r"시간 (\d+)\.(\d)초", w))), None)
    # (A ride is off by itself, and an unsteered sled comes down by itself: there is nothing to be done for either but to wait.)
    def begin(): shell.check(under_way, "counted, the sled is off", 20); time.sleep(1)
    def finish(): shell.check(lambda: shell.named("다시 타기"), "left to itself, the sled comes down", 180)
    def released(): time.sleep(6); shell.tap(shell.find("잠깐 멈춤")); shell.check(lambda: shell.paused() and (clock() or 0) >= 10, "in the release build a ride is under way, and can be stopped", 15)
    hills = [f"{n} {m}미터" for n, m, s, k in HILLS]
    shell.run(shell.Game(tag="sseolmae", name="눈썰매", out=OUT, debug=DEBUG, release=RELEASE, how=["누르고 있는 쪽으로 가요", "부딪히면 넘어져요", "빨간 문까지 걸린 시간이 기록이에요"], rules=RULES, begin=begin, finish=finish,
                         first=hills[0], new=hills[0], more=tuple(hills[1:]), stays=True, close="닫기", again="다시 타기", playing=lambda xml: shell.named("눈 언덕", xml, starts=True), released=released))
print("all good", flush=True)
