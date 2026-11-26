"""Helpers for tour.py: adb, the screen's views (uiautomator), taps, screenshots with the app's
layout audit, and test progress files for sandboxes. Emulator only (see tour.py)."""
import json, os, re, subprocess, sys, time, xml.etree.ElementTree as ET

SERIAL = os.environ.get("ANDROID_SERIAL", "emulator-5554")
if not SERIAL.startswith("emulator-"):
    sys.exit("screen tour: emulator only (it plays rounds and fakes calls); ANDROID_SERIAL=" + SERIAL)
REPO = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
OUT = os.environ.get("AUDIT_OUT") or os.path.join(REPO, "build", "screen-tour")
PKG = "app.timestables"
LANG = "en"
STEP = [0]
REPORT = []


def adb(*args, check=True):
    r = subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {args}: {r.stderr.decode()}")
    return r.stdout.decode("utf-8", "replace")


def sh(cmd):
    return adb("shell", cmd)


def cmd(name, extra=""):
    out = sh(f"am broadcast -n {PKG}/.CommandReceiver -a {PKG}.cmd.{name} {extra}")
    m = re.search(r'data="(.*)"\s*$', out, re.S)
    return m.group(1) if m else out


def status():
    return dict(kv.split("=", 1) for kv in cmd("STATUS").split() if "=" in kv)


def nodes():
    xml = ""
    for _ in range(6):
        sh("rm -f /sdcard/ui.xml")  # never read a stale dump
        out = sh("uiautomator dump /sdcard/ui.xml 2>&1")
        xml = sh("cat /sdcard/ui.xml 2>/dev/null")
        if "dumped" in out and xml.strip().startswith("<?xml"):
            break
        time.sleep(0.5)
    else:
        raise RuntimeError("uiautomator dump failed: " + out)
    root = ET.fromstring(xml[xml.index("<"):])
    out = []
    for n in root.iter("node"):
        b = re.findall(r"\d+", n.get("bounds", "[0,0][0,0]"))
        x1, y1, x2, y2 = map(int, b)
        out.append(dict(text=n.get("text", ""), cls=n.get("class", ""), x1=x1, y1=y1, x2=x2, y2=y2,
                        cx=(x1 + x2) // 2, cy=(y1 + y2) // 2, clickable=n.get("clickable") == "true"))
    return out


def find(text, exact=False, wait=0.0):
    end = time.time() + wait
    while True:
        for n in nodes():
            t = n["text"]
            if (t.lower() == text.lower()) if exact else (text.lower() in t.lower()):
                return n
        if time.time() >= end:
            return None
        time.sleep(0.7)


def tap(x, y):
    sh(f"input tap {x} {y}")


def tap_text(text, exact=False, wait=0.0):
    n = find(text, exact, wait)
    if n is None:
        raise RuntimeError(f"no '{text}' on screen: {[x['text'] for x in nodes() if x['text']]}")
    tap(n["cx"], n["cy"])
    return n


def slide():
    sl = [n for n in nodes() if n["cls"] == "android.view.View" and n["x2"] - n["x1"] > 400 and 90 < n["y2"] - n["y1"] < 130]
    if not sl:
        raise RuntimeError("no slider")
    s = sl[-1]
    h = s["y2"] - s["y1"]
    sh(f"input swipe {s['x1'] + h // 2} {s['cy']} {s['x2'] - 8} {s['cy']} 900")


def shot(name, settle=1.2, audit=True):
    time.sleep(settle)
    STEP[0] += 1
    base = f"{LANG}-{STEP[0]:02d}-{name}"
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, base + ".png"), "wb") as f:
        f.write(subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True).stdout)
    if audit:
        result = cmd("AUDIT")
        REPORT.append(f"{base}: {result}")
        print(f"{base}: {result}")
    else:
        print(base)


def note(line):
    REPORT.append(line)
    print(line)


def wake():
    sh("input keyevent KEYCODE_WAKEUP")
    time.sleep(0.6)


def sleep_screen():
    sh("input keyevent KEYCODE_SLEEP")
    time.sleep(1.0)


# ------------------------------------------------------------------ progress files

def java_hash_hex(s):
    h = 0
    for ch in s:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    return format(h, "x")


def riddle_keys(lang):
    text = open(f"{REPO}/app/src/main/assets/{lang}/riddles.txt", encoding="utf-8").read()
    keys, q, last = [], None, None
    for raw in (text + "\n\n").split("\n"):
        line = raw.strip()
        if line.startswith("#"):
            continue
        if not line:
            if q is not None:
                keys.append(java_hash_hex(re.sub(r"[^a-z0-9]", "", q.lower())))
            q, last = None, None
            continue
        if len(line) > 1 and line[1] == ":" and line[0] in "QAFL":
            last = line[0]
            if last == "Q":
                q = line[2:].strip()
        elif last == "Q":
            q += "\n" + line
    return keys


def starter():
    d = f"{REPO}/family-assets/{LANG}/stickers"
    return sorted(f for f in os.listdir(d) if f.endswith(".png")) if os.path.isdir(d) else []


def more():
    d = f"{REPO}/family-assets/{LANG}/stickers/more"
    return sorted("more/" + f for f in os.listdir(d) if f.endswith(".png")) if os.path.isdir(d) else []


def today_day():
    return int(time.time() // 86400)  # emulator is on GMT


def cards(tables, max_factor, due_ids=(), tricky_ids=(), state="REVIEW", seen_each=1, new_ids=()):
    now = int(time.time() * 1000)
    factors = sorted(set(tables) | set(range(2, max_factor + 1)))
    out = []
    for a in factors:
        for b in factors:
            if a not in tables and b not in tables:
                continue
            cid = f"{a}x{b}"
            st = "NEW" if cid in new_ids else state
            out.append(dict(a=a, b=b, state=st, ease=2.5, ivl=0 if st == "NEW" else 12,
                            due=now - 3600_000 if cid in due_ids else now + 9 * 86400_000,
                            step=0, reps=0 if st == "NEW" else 3, lapses=1 if cid in tricky_ids else 0,
                            seen=0 if st == "NEW" else seen_each, correct=0 if st == "NEW" else seen_each,
                            last=0 if st == "NEW" else now - 5 * 86400_000, missed=0,
                            tricky=cid in tricky_ids, revealMs=2500 if st != "NEW" else 0))
    return out


def deck(**kw):
    d = dict(version=1, newDay=0, newCount=0, fastRun=0, fastRunBest=0, days={}, badges={}, stickers=[],
             stickerDay=0, unlockedDay=0, unlockSeen=False, riddles=[], cards=[])
    d.update(kw)
    return d


def days(n, end_offset=1):
    t = today_day()
    return {str(t - i): dict(sessions=3, answers=15, correct=13, perfect=1, morning=i % 2 == 0)
            for i in range(end_offset, end_offset + n)}


def sandbox(progress):
    path = os.path.join(OUT, "progress.json")
    os.makedirs(OUT, exist_ok=True)
    json.dump(progress, open(path, "w"))
    adb("push", path, f"/sdcard/Android/data/{PKG}/files/sandbox-progress.json")
    wake()
    r = cmd("SANDBOX", "--ez on true --es progress sandbox-progress.json --ez force true --ez keep true")
    for _ in range(20):
        if status().get("sandbox") == "on":
            break
        time.sleep(0.5)
    else:
        raise RuntimeError("sandbox didn't start: " + r)
    time.sleep(1.0)


def sandbox_off():
    cmd("SANDBOX", "--ez on false")
    time.sleep(1)


def set_language(lang):
    cmd("SETTINGS", "--es json '{\"language\":\"%s\"}'" % lang)
    sleep_screen()
    wake()
    time.sleep(1.5)


QUESTION = re.compile(r"^\s*(\d+) ([×÷:]) (\d+)$")


def question():
    """(a, sign, b, remainder key shown) of the question on screen, or None."""
    ns = nodes()
    q = next((n for n in ns if QUESTION.match(n["text"])), None)
    if q is None:
        return None
    m = QUESTION.match(q["text"])
    return int(m.group(1)), m.group(2), int(m.group(3)), any(n["text"] == "r" for n in ns)


def answer_question(right=True):
    """Types the answer (or a wrong one) to the question on screen; returns (a, sign, b, remainder)."""
    q = None
    for _ in range(12):
        q = question()
        if q:
            break
        time.sleep(0.5)
    if q is None:
        raise RuntimeError("no question")
    a, sign, b, rem = q
    if sign == "×":
        keys = str(a * b if right else a * b + 1)
    elif rem:
        groups, left = divmod(a, b)
        wrong = groups - 1 if groups > 0 and len(str(groups - 1)) == len(str(groups)) else groups + 1
        keys = (str(groups) + ("r" + str(left) if left else "")) if right else str(wrong)
    else:
        keys = str(a // b if right else a // b + 1)
    for ch in keys:
        tap_text(ch, exact=True)
    if not right and sign == "×":
        tap_text("✓", exact=True)
    return q


DONE_BUTTONS = ("Bye bye", "Doei", "Next ➜", "Verder ➜")


def play_session(wrong=(), shots=None, max_cards=40):
    """Answers until the done screen (waiting through division intros). wrong: question indexes
    (0-based) to get wrong."""
    i = 0
    while i < max_cards:
        q = None
        for _ in range(30):
            ns = nodes()
            q = next((n for n in ns if QUESTION.match(n["text"])), None)
            if q and any(n["text"] == "✓" for n in ns):
                break
            if any(n["cls"].endswith("Button") and n["text"].startswith(DONE_BUTTONS) for n in ns):
                return i
            q = None
            time.sleep(0.4)
        if not q:
            return i
        if shots and i in shots:
            shot(shots[i], settle=0.3)
        right = i not in wrong
        answer_question(right)
        time.sleep(0.9 if right else 5.0)
        i += 1
    return i


def finish():
    path = os.path.join(OUT, f"report-{LANG}.txt")
    with open(path, "a") as f:
        f.write("\n".join(REPORT) + "\n")
    print("report:", path)
