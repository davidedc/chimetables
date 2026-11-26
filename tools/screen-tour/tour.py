#!/usr/bin/env python3
"""Every screen of the kiosk in one language, on the emulator: a screenshot of each, the app's layout
audit (AUDIT) on each, and every riddle (AUDIT_RIDDLES) and sticker line (AUDIT_PHRASES) tried on
the cards and done screens that show them. Everything runs in sandboxes, so the emulator's own
progress is untouched.

    tools/screen-tour/tour.py nl                    all scenarios
    tools/screen-tour/tour.py en daily parent       some
    tools/screen-tour/sheet.sh out.png build/screen-tour/nl-*.png    contact sheet (ffmpeg)

Screenshots and report-<lang>.txt go to build/screen-tour/ (AUDIT_OUT to change). Needs the debug
or release app on an emulator shaped like the player (480x800, 210 dpi) and, for the sticker and
riddle-unlock screens, stickers in family-assets/<lang>/stickers/ (for a layout check, a copy of
another language's will do, with a phrases.txt in the language)."""
import hashlib, random, re, sys, time
import drive as d

T = {
    "en": dict(play="Play", book="Book", next="Next", bye="Bye bye", bonus="Bonus round", carry="Carry on",
               stickers="Stickers", badges="Badges", map="Map", riddles="Riddles", done="Done", cancel="Cancel",
               keep="Keep it", reset="Reset all progress", change_pin="Change PIN", table2="2×",
               quiet_from="From ", other_lang="Nederlands", this_lang="English",
               intro_div="backwards", intro_rem="the remainder"),
    "nl": dict(play="Spelen", book="Boek", next="Verder", bye="Doei", bonus="Bonusronde", carry="Verder",
               stickers="Stickers", badges="Badges", map="Kaart", riddles="Raadsels", done="Klaar", cancel="Annuleren",
               keep="Houden", reset="Alle voortgang wissen", change_pin="Pincode wijzigen", table2="2",
               quiet_from="Van ", other_lang="English", this_lang="Nederlands",
               intro_div="andersom", intro_rem="de rest"),
}


def open_choice(which):
    for attempt in range(3):
        d.slide()
        time.sleep(0.8)
        if d.find(which, wait=2.5):
            d.tap_text(which)
            return
    raise RuntimeError("choice " + which + " not offered")


def tap_next(t, story=False, timeout=14):
    """Taps Next once it shows, then waits for it to go (the next step hides it), so each tap is one step."""
    end = time.time() + timeout
    while time.time() < end:
        n = next((x for x in d.nodes() if x["cls"].endswith("Button") and x["text"].startswith(t["next"])), None)
        if n:
            time.sleep(0.5)
            d.tap(n["cx"], n["cy"])
            for _ in range(8):
                time.sleep(0.4)
                if not any(x["cls"].endswith("Button") and x["text"].startswith(t["next"]) for x in d.nodes()):
                    return
            return
        time.sleep(0.7)
    raise RuntimeError("no Next")


def call():
    d.sh("am start -n app.timestables/.KioskActivity -a app.timestables.action.WAKE >/dev/null")
    time.sleep(1.5)


def corner_pin(pin=None, choose=True):
    """Opens parent mode in the sandbox, which has a PIN of its own: a random one, chosen here."""
    pin = pin or "".join(random.choice("0123456789") for _ in range(6))
    for _ in range(7):
        d.tap(15, 15)
    time.sleep(1.2)
    d.shot("pin-choose" if choose else "pin", settle=0.3)
    for ch in pin:
        d.tap_text(ch, exact=True)
    d.tap_text("OK", exact=True)
    time.sleep(0.8)
    if choose:
        d.shot("pin-again", settle=0.3)
        for ch in pin:
            d.tap_text(ch, exact=True)
        d.tap_text("OK", exact=True)
    time.sleep(1.5)


def screen_hash():
    import subprocess
    png = subprocess.run(["adb", "-s", d.SERIAL, "exec-out", "screencap", "-p"], capture_output=True).stdout
    return hashlib.md5(png).hexdigest()


def back():
    """Closes a dialog; never presses Back without one (that would close parent mode)."""
    if "(dialog open)" in d.cmd("AUDIT"):
        d.sh("input keyevent KEYCODE_BACK")
        time.sleep(0.8)
    else:
        d.note("(no dialog to close)")


# ------------------------------------------------------------------ scenarios

def fresh(t):
    """A new player: first play, sleeping chips, call, book before riddles, parent mode."""
    d.sandbox(d.deck())
    d.shot("sleeping-fresh")
    d.slide(); time.sleep(0.8)
    d.shot("choice", settle=0.2)
    d.tap_text(t["play"], wait=3)
    d.shot("question-first", settle=0.8)
    d.play_session()
    d.shot("done-first-sticker", settle=2.5)
    d.tap_text(t["bye"], wait=5)
    time.sleep(1.5)
    d.wake()
    d.shot("sleeping-chips")
    call()
    d.shot("calling")
    d.slide(); time.sleep(1.5)
    d.shot("after-call-slide")
    d.play_session()
    d.shot("done-2", settle=2.0)
    if d.find(t["bye"], wait=3):
        d.tap_text(t["bye"])
    time.sleep(1.5)
    d.wake()
    open_choice(t["book"])
    d.shot("book-stickers-locked", settle=1.0)
    tabs(t, riddles=False)
    d.tap_text("✕")
    time.sleep(1)


def parent_mode(t):
    d.sandbox(d.deck(days=d.days(3), badges={"first_session": int(time.time() * 1000) - 86400_000},
                     cards=d.cards(range(2, 13), 12, due_ids=["3x4"], tricky_ids=["7x8", "6x9"])))
    parent(t)


def tabs(t, riddles):
    imgs = [n for n in d.nodes() if n["cls"] == "android.widget.ImageView" and n["y1"] > 150]
    if imgs:
        d.tap(imgs[0]["cx"], imgs[0]["cy"])
        d.shot("book-sticker-big", settle=0.8)
        d.tap(240, 700)
        time.sleep(0.6)
    d.tap_text(t["badges"]); d.shot("book-badges", settle=0.8)
    d.sh("input swipe 240 650 240 150 500"); d.shot("book-badges-2", settle=0.8)
    d.sh("input swipe 240 650 240 150 500"); d.shot("book-badges-3", settle=0.8)
    d.tap_text(t["map"]); d.shot("book-map", settle=0.8)
    d.sh("input swipe 240 650 240 150 500"); d.shot("book-map-2", settle=0.8)
    if riddles:
        d.tap_text(t["riddles"]); d.shot("book-riddles", settle=1.0)
        print(d.cmd("AUDIT_RIDDLES"))
        d.tap_text("◀"); d.shot("book-riddles-prev", settle=0.8)
        call()
        d.shot("book-play-banner", settle=0.8)


def parent(t):
    corner_pin()
    d.shot("parent-1", settle=0.8)
    last = None
    for i in range(2, 16):
        d.sh("input swipe 240 700 240 160 600")
        time.sleep(0.8)
        h = screen_hash()
        if h == last:
            break
        last = h
        d.shot(f"parent-{i}", settle=0.2)
    # dialogs, from the top
    for _ in range(16):
        d.sh("input swipe 240 160 240 700 200")
    time.sleep(0.8)
    d.tap_text(t["table2"], exact=True, wait=2)
    d.shot("dialog-stop-table", settle=0.8)
    d.tap_text(t["keep"])
    time.sleep(0.6)
    for _ in range(3):
        d.sh("input swipe 240 700 240 160 600")
    time.sleep(0.8)
    tb = next((n for n in d.nodes() if re.match(r"^\d\d:\d\d$", n["text"])), None)
    if tb:
        d.tap(tb["cx"], tb["cy"]); d.shot("dialog-time", settle=0.8); back()
    plus = next((n for n in d.nodes() if n["text"] == "+" and n["y1"] > 100), None)
    if plus:
        d.tap(plus["cx"], plus["cy"]); d.shot("dialog-add-time", settle=0.8); back()
    for _ in range(4):
        d.sh("input swipe 240 700 240 160 600")
        time.sleep(0.5)
        if next((x for x in d.nodes() if x["text"].startswith(t["quiet_from"])), None):
            break
    n = next((x for x in d.nodes() if x["text"].startswith(t["quiet_from"])), None)
    if n:
        d.tap(n["cx"], n["cy"]); d.shot("dialog-time-picker", settle=0.8); back()
    for _ in range(10):
        d.sh("input swipe 240 700 240 160 300")
    time.sleep(0.8)
    d.tap_text(t["reset"]); d.shot("dialog-reset", settle=0.8); d.tap_text(t["cancel"]); time.sleep(0.5)
    d.tap_text(t["change_pin"]); d.shot("pin-new", settle=0.8); back()
    # language switch and back
    d.tap_text(t["other_lang"], exact=True)
    time.sleep(2.0)
    d.shot("parent-switched", settle=0.5)
    d.tap_text(t["this_lang"], exact=True, wait=3)
    time.sleep(2.0)
    d.shot("parent-switched-back", settle=0.5)
    for _ in range(10):
        d.sh("input swipe 240 700 240 160 300")
    d.tap_text(t["done"], exact=True, wait=2)
    time.sleep(1)


def unlock(t):
    """8 of the 9 first stickers; a perfect play brings the 9th and the riddles explainer."""
    st = d.starter()
    due = ["3x4", "6x7", "5x8", "7x9", "4x6"]
    d.sandbox(d.deck(stickers=st[:-1], stickerDay=d.today_day() - 2, days=d.days(4),
                     badges={"first_session": int(time.time() * 1000) - 5 * 86400_000},
                     cards=d.cards(range(2, 13), 12, due_ids=due)))
    open_choice(t["play"])
    d.play_session()
    d.shot("done-perfect-9th", settle=2.5)
    for step in range(1, 7):
        tap_next(t, story=step > 1)
        time.sleep(1.5)
        if step == 6:
            break
        d.shot(f"story-{step}", settle=1.0)
    # the first riddle, sealed
    d.shot("story-first-riddle-sealed", settle=1.5)
    time.sleep(1.0)
    d.tap(240, 380)
    d.shot("story-first-riddle-open", settle=3.0)
    print(d.cmd("AUDIT_RIDDLES"))
    d.tap_text(t["bye"], wait=5)
    time.sleep(1.5)
    d.wake()
    d.shot("sleeping-riddle")
    print(d.cmd("AUDIT_RIDDLES"))


def daily(t):
    """Riddles unlocked, yesterday's riddle waiting; the play earns a sticker, a badge and a streak line."""
    keys = d.riddle_keys(d.LANG)
    td = d.today_day()
    riddles = [dict(key=keys[i], day=td - 5 + i, opened=True) for i in range(5)]
    due = ["3x4", "6x7", "5x8", "7x9", "4x6"]
    cards = d.cards(range(2, 13), 12, due_ids=due, tricky_ids=["7x9"])
    total = sum(c["seen"] for c in cards)
    cards[0]["seen"] += max(0, 98 - total)
    ms = int(time.time() * 1000)
    d.sandbox(d.deck(stickers=d.starter() + d.more()[:5], stickerDay=td - 5, days=d.days(8),
                     unlockedDay=td - 10, unlockSeen=True, riddles=riddles,
                     badges={"first_session": ms - 20 * 86400_000, "streak_3": ms - 15 * 86400_000,
                             "streak_7": ms - 2 * 86400_000, "perfect_1": ms - 9 * 86400_000,
                             "table_2": ms - 3 * 86400_000, "early_bird": ms - 86400_000},
                     cards=cards))
    d.shot("sleeping-riddle-yesterday")
    print(d.cmd("AUDIT_RIDDLES"))
    call()
    d.shot("calling-answer-waiting")
    d.slide(); time.sleep(1.2)
    d.shot("question-tricky", settle=0.3)
    d.play_session()
    d.shot("done-sticker-badge-streak", settle=2.5)
    print(d.cmd("AUDIT_PHRASES"))
    tap_next(t, story=False)
    d.shot("story-yesterday", settle=2.0)
    time.sleep(3.5)
    d.tap(240, 380)
    d.shot("story-yesterday-answer", settle=2.0)
    print(d.cmd("AUDIT_RIDDLES"))
    tap_next(t, story=True)
    d.shot("story-today-sealed", settle=2.0)
    time.sleep(1.0)
    d.tap(240, 380)
    d.shot("story-today-open", settle=3.0)
    d.tap_text(t["bye"], wait=5)
    time.sleep(1.5)
    d.wake()
    open_choice(t["book"])
    d.shot("book-stickers", settle=1.0)
    d.sh("input swipe 240 650 240 150 500"); d.shot("book-stickers-2", settle=0.8)
    tabs(t, riddles=True)


def errors(t):
    """Wrong answers (plain and the 9s trick), a tricky card, carrying on after the screen went off."""
    due = ["9x6", "7x8", "4x7", "6x8", "3x9"]
    d.sandbox(d.deck(days=d.days(3), cards=d.cards(range(2, 13), 12, due_ids=due, tricky_ids=["7x8"])))
    open_choice(t["play"])
    nine = plain = False
    for i in range(3):
        q = d.find("×", wait=4)
        a, b = map(int, re.findall(r"\d+", q["text"])[:2])
        if (a == 9 or b == 9) and not nine:
            d.answer_question(False); nine = True
            d.shot("feedback-nines", settle=0.6)
            time.sleep(4.5)
        elif not plain and a != 9 and b != 9:
            if d.find("💪"):
                d.shot("question-tricky-footer", settle=0.2)
            d.answer_question(False); plain = True
            d.shot("feedback-wrong", settle=0.6)
            time.sleep(3.0)
        else:
            d.answer_question(True)
            time.sleep(1.0)
    d.sleep_screen()
    d.wake()
    time.sleep(1)
    d.slide(); time.sleep(0.8)
    d.shot("choice-carry-on", settle=0.2)
    d.tap_text(t["carry"], wait=3)
    d.play_session()
    d.shot("done-not-great", settle=2.5)


def division(t):
    """Division on: a new fact's intro, a new remainder card's intro, wrong answers with a trick, with
    the times fact, and with a remainder (dots); then the book's division map and medals."""
    cards = d.cards(range(2, 13), 12, seen_each=3)
    for c in cards:
        c["ivl"] = 20
    div = []
    for c in cards:
        dv = dict(c, kind="DIVIDE", ivl=10)
        div.append(dv)
    for dv in div:
        dv["due"] = int(time.time() * 1000) + 9 * 86400_000
        if (dv["a"], dv["b"]) in ((9, 4), (8, 7)):  # 36 ÷ 4 and 56 ÷ 7: due now
            dv["due"] = int(time.time() * 1000) - 3600_000
        if (dv["a"], dv["b"]) == (7, 9):  # 63 ÷ 9: new
            dv.update(state="NEW", ivl=0, reps=0, seen=0, correct=0, last=0)
    rems = []
    for divisor in range(2, 13):
        r = dict(cards[0], kind="REMAINDER", a=0, b=divisor, ivl=10, due=int(time.time() * 1000) + 9 * 86400_000)
        if divisor == 7:
            r.update(state="NEW", ivl=0, reps=0, seen=0, correct=0, last=0)
        rems.append(r)
    deck = d.deck(days=d.days(5), cards=cards)
    deck["divCards"] = div + rems
    deck["version"] = 2
    d.sandbox(deck)
    open_choice(t["play"])
    seen = set()
    for i in range(14):
        # Wait for the next question, shooting an intro (flip, dots) on the way if one comes.
        q = None
        for _ in range(40):
            ns = d.nodes()
            texts = " ".join(n["text"] for n in ns)
            if t["intro_div"] in texts and "intro-divide" not in seen:
                seen.add("intro-divide")
                d.shot("intro-divide-start", settle=0.0)
                d.shot("intro-divide-end", settle=2.0)
            elif t["intro_rem"] in texts and "intro-remainder" not in seen:
                seen.add("intro-remainder")
                d.shot("intro-remainder", settle=3.0)
            q = d.question()
            if q or any(n["text"].startswith(t["bye"]) or n["text"].startswith(t["next"]) for n in ns):
                break
            time.sleep(0.3)
        if not q:
            break
        a, sign, b, rem = q
        kind = "times" if sign == "×" else "remainder" if rem else "trick" if b == 4 else "family" if b == 7 else "divide"
        if kind in ("times", "divide") or kind in seen:
            if rem and "remainder-question" not in seen:
                seen.add("remainder-question")
                d.shot("remainder-question", settle=0.2)
            d.answer_question(True)
            if rem and "remainder-right" not in seen:
                seen.add("remainder-right")
                d.shot("remainder-right", settle=0.2)
            time.sleep(0.8)
            continue
        seen.add(kind)
        d.shot("question-" + kind, settle=0.2)
        d.answer_question(False)
        d.shot("wrong-" + kind, settle=0.6 if not rem else 3.2)
        if "feedback-audit" not in seen and not rem:
            seen.add("feedback-audit")
            print(d.cmd("AUDIT_FEEDBACK"))
    d.shot("done-division", settle=2.5)
    if d.find(t["bye"], wait=3):
        d.tap_text(t["bye"])
    time.sleep(1.5)
    d.wake()
    open_choice(t["book"])
    time.sleep(1)
    d.tap_text(t["map"])
    d.shot("book-map-times", settle=0.8)
    sign = "÷" if d.LANG == "en" else ":"
    n = next((x for x in d.nodes() if x["text"] == sign and x["y1"] < 200), None)
    if n:
        d.tap(n["cx"], n["cy"])
        d.shot("book-map-division", settle=0.8)
        d.sh("input swipe 240 650 240 150 500")
        d.shot("book-map-division-2", settle=0.8)
    d.tap_text(t["badges"])
    for _ in range(4):
        d.sh("input swipe 240 650 240 150 300")
    d.shot("book-badges-division", settle=0.8)
    d.tap_text("✕")
    time.sleep(1)
    corner_pin()
    d.shot("parent-division-stats", settle=0.8)
    for _ in range(2):
        d.sh("input swipe 240 700 240 160 600")
    d.shot("parent-division-choice", settle=0.8)


def bonus(t):
    """Nothing due: the play button offers a bonus round."""
    d.sandbox(d.deck(days=d.days(2), newDay=d.today_day(), newCount=99, cards=d.cards(range(2, 13), 12)))
    d.slide(); time.sleep(0.8)
    d.shot("choice-bonus", settle=0.2)
    d.tap_text(t["bonus"], wait=3)
    d.shot("question-bonus", settle=0.8)
    d.play_session()
    d.shot("done-bonus", settle=2.5)


SCENARIOS = dict(fresh=fresh, parent=parent_mode, unlock=unlock, daily=daily, errors=errors, bonus=bonus,
                 division=division)
START = {"fresh": 0, "parent": 16, "unlock": 40, "daily": 60, "errors": 90, "bonus": 100, "division": 110}

if __name__ == "__main__":
    d.LANG = sys.argv[1]
    t = T[d.LANG]
    names = sys.argv[2:] or list(SCENARIOS)
    d.STEP[0] = START[names[0]]
    if d.status().get("lang") != d.LANG:
        d.set_language(d.LANG)
    for name in names:
        print("==", name)
        d.STEP[0] = max(d.STEP[0], START[name])
        try:
            SCENARIOS[name](t)
        except Exception as e:
            d.note(f"{name} FAILED: {e}")
            d.shot(f"{name}-failed", audit=False)
        d.sandbox_off()
    d.finish()
