# Chimetables

A single-purpose, Tamagotchi-style times-tables (and division) flashcard device built from a MECHEN X55
"MP3 player" (MediaTek MT6750, Android 10, 480×800). The player sleeps, wakes itself at set
times, chimes, and runs a short spaced-repetition session (default 5 cards), then switches the
screen off and schedules the next wake-up. It is locked to this one app. It speaks English or
Dutch (see [Languages](#languages)).

Plain Android Views, Java, no AndroidX, no Play Services, no network, no ads.

## Documentation

- [Device setup](docs/device-setup.md): from the box to a locked kiosk, including Developer
  options and USB debugging on the X55 (and the menu **not** to tap)
- [How it works](docs/how-it-works.md): the wake-up chain, kiosk lock-down, data, test results
- [Learning design](docs/learning-design.md): session sizes, grading, bonus rounds, rewards and
  riddles, and the research behind them

## How it behaves

- **Wake-ups** follow one of two week plans, switched in parent mode: **school weeks** (weekdays:
  07:45, one after school, one mid-evening and 20:30; weekends: 10:00, 12:30, 16:00, 18:00; quiet
  hours 21:00–07:00) and **holiday weeks** (every day 10:00, 12:30, 16:00, 18:00; quiet hours
  19:30–07:00). Every day of each plan has its own times. A wake is skipped if nothing is due and
  no new card is allowed today, and never rings in quiet hours.
- **Calling:** the screen turns on and a friendly chime plays on the alarm stream, repeating every
  2 minutes up to 5 times. The child **slides** the big slider to start. Taps and pocket brushes
  do nothing, so a session can't start (or be answered) by accident.
- **Cards:** `7 × 8 = ?` in huge text; she **types the answer** on a big keypad (as in the UK
  Year 4 Multiplication Tables Check). The right number is accepted the moment it's typed; a wrong
  one shows a gentle "Not 54, let's remember 56!" and the card comes back two cards later. A wrong
  9× answer shows the 9s trick instead: "9 × 6 = 60 − 6 = 54".
  Happy sounds only. There are no self-rating buttons: the app grades her (see the scheduler below).
- **Division** comes in the same rounds, built on the facts she knows (see
  [learning design](docs/learning-design.md#division)): `56 ÷ 8` once 7 × 8 has been known for a
  week, introduced by "7 × 8 = 56" turning into "56 ÷ 8 = 7" on screen; a wrong answer shows a quick
  way for that divisor ("36 → 18 → 9") or the times fact behind it. Then **remainders**:
  `45 ÷ 7 = ?`, typed as 6 **r** 3, with a new sum each time and dots dropping into rows of 7 to
  show the groups and what's left over. A round has at most one new times card and one new
  division card.
- **End:** "Well done!", or confetti, a fanfare and a **sticker** when at least 80% were right first
  time or a badge was earned (at most one *new* sticker a day; later ones re-show her collection).
  Then the screen goes off.
- **Riddles:** collecting the whole first sticker set unlocks riddles, and more stickers. A short
  explainer introduces them. From then on the first finished session of each day turns over
  yesterday's riddle card to show the answer, then deals a new card under a wax seal. She just
  reads it and thinks about it: the app never asks for her answer.
- **Her book:** her stickers, every badge (earned with dates, and the ones still to find), a map of
  every times-table fact coloured by how well she knows it, and all her riddle cards. Look-only:
  nothing can be earned there.
- **Stopping halfway:** turning the screen off pauses the session. Sliding again within 10 minutes
  carries on where she left off, mistakes included, so restarting after a wrong answer doesn't buy
  a fresh "perfect" session. A wake-up that comes during a session is ignored.
- **Sleeping screen** (if the power button is pressed): today's riddle card, when the next wake-up
  is, her streak, sticker and badge counts, and one **"Slide to open"**. The slide turns into two
  buttons in the same place: a big **Play** on the right (or "Bonus round" / "Carry on") and a
  smaller **📒 Book**; with no choice in 10 seconds it goes back to the slider. The slide keeps
  pocket touches out; after it, plain taps are fine. Playing early uses the same due cards and
  daily new-card allowance, so a later wake-up just finds less to do (or stays silent).
- **Bonus round:** when nothing is due, the slider offers a bonus round instead: up to 5 cards she
  has already met, drawn at random from the least established ones. It is practice only: the
  schedule, streak, badges and stickers are untouched (confetti for a great round, nothing to
  collect), and `reviews.jsonl` marks those answers `"bonus":true`.
- **Battery:** the sleeping screen shows the level in its top-right corner, faint, like a phone's
  status bar (which the kiosk hides). At 20% or less, unplugged, it turns coral; a bolt shows while
  it charges.
- **Quiet hours** (those of the plan in use) also block playing by hand: no slider at all, just "Zzz…".
- **Text size:** the app ignores Android's text size setting, so the player looks exactly like the
  emulator. The X55 came set to "Largest" (1.3×), which wrapped the book's tabs and pushed buttons
  off the bottom of some screens.
- **No screenshots:** screen capture is turned off for the whole device (device-owner policy), so
  nothing collects in a photo library. `CAPTURE --ez allow true` from the Mac lifts it for checking.
  Checked on the player: the screenshot key saves nothing and `adb shell screencap` gives an empty
  file.

## Status: what was verified on the real device

| Gate | Result | Evidence |
|---|---|---|
| G1 sideload | PASS | `adb install` of the hello build, screenshot |
| G2 device owner | PASS | `dpm set-device-owner` with 0 accounts / 1 user, no reset needed |
| G3 lock task | PASS | Home, Back, Recents, shade, assist blocked (adb + by hand); power long-press shows no menu (by hand); no lock screen after power off/on; safe boot: entered without the restriction, blocked with `DISALLOW_SAFE_BOOT` (Volume Down held during boot) |
| G4 autonomous wake | PASS | `setAlarmClock` and `setExactAndAllowWhileIdle` both fired on time from screen-off, in forced deep Doze, and after the process was killed; screen on, chime heard, repeat chime heard. **Unplugged for 4.5 h:** the 12:30 wake fired 1 s late after 2 h with the screen off, chimed 5 times, went back to sleep; no shutdown (after fixing the vendor auto shutdown, see Known limits). **Unplugged 18¾ h overnight:** 18:00 and 08:30 fired 1 s late, silent in quiet hours, 18% battery used including a lot of play |
| G5 reboot | PASS | boots straight into the kiosk (HOME, lock task), `BOOT_COMPLETED` received, 07:45 alarm re-armed |
| G6 time | PASS (option A) | Europe/London; no network, so auto time is off and the clock is set from the Mac (≈0.1 s; it drifted 18 s in the first week); summer/winter time changes happen by themselves (verified 25 Oct 2026) |

Every screen was also checked on the player itself, through `scripts/sandbox.sh` with test
progress: the sleeping screen, play, the busiest done screen (new sticker, three new badges and a
streak), the six unlock screens, yesterday's answer and a new sealed card, all four pages of the
book, and parent mode with the week plans.

## Setting up from scratch

The full walkthrough, with troubleshooting, is in [docs/device-setup.md](docs/device-setup.md).
The short version:

### 1. Mac toolchain (Apple Silicon, Homebrew)

```sh
brew install --cask android-platform-tools android-commandlinetools
brew install openjdk@17 gradle libmtp
sdkmanager --sdk_root=/opt/homebrew/share/android-commandlinetools --licenses
sdkmanager --sdk_root=/opt/homebrew/share/android-commandlinetools "platforms;android-29"
```

The scripts find JDK 17 and the SDK at those Homebrew paths (see `scripts/env.sh`). The Gradle
wrapper pins Gradle 9.8.2; the Android Gradle Plugin downloads build-tools 36 on first build.

### 2. USB debugging on the X55 (quirks!)

- Use a **data** USB-C cable straight into the Mac. The player's original cable was charge-only,
  and the dock/monitor ports never passed data.
- Developer options: Settings → About phone → tap **Model** 7 times (not Build number).
  **Build number** taps open a vendor factory-test menu whose "device reset" button factory-resets
  the device. If any unexpected menu appears, press Back and touch nothing.
- Developer options → USB debugging on → Allow (tick "Always allow").
- If Developer options can't be reached, the `devopts` module builds a tiny helper APK that can be
  copied over USB file transfer (`mtp-sendfile devopts-debug.apk 2/DevOptions.apk`, 2 = Download).

### 3. Build, install, provision, lock

```sh
scripts/build.sh release        # runs the JVM unit tests too
scripts/install.sh release      # also sets the device clock from the Mac
scripts/provision.sh            # asks before making the app device owner
scripts/set-pin.sh              # or: tap the top-left corner 7 times on the device
scripts/harden.sh               # final lock-down (asks first)
```

Device owner needs **no accounts and a single user** on the device. If a Google account was added,
remove it first (or factory reset). `provision.sh` is safe to re-run.

## Parent mode

Tap the **top-left corner 7 times within 5 seconds**, then enter the PIN on the number pad
(3 wrong PINs lock it for a minute, doubling after that). Parent mode closes itself after
3 idle minutes. It shows:

- progress: mastered / learning / unseen / due / tricky cards, accuracy, streak, trickiest and
  slowest cards, every badge earned and when
- division: off, facts, or facts and remainders (the default)
- tables (1–12) and "multiply up to" 10 or 12. Switching a table off asks first ("Stop practising
  the 9× table?"), so a tap while scrolling can't do it unnoticed
- wake-up times: two tabs, **School weeks** and **Holiday weeks** (✓ marks the one in use, "Use
  from now" switches), then each day's times. Tap a time to change or remove it; **+** adds one,
  offering the day before's times that this day doesn't have yet; **Copy Mon** (on each day from
  Tuesday) copies all of the day before ("same as Mon" when they already match). Each plan has its
  own quiet hours; a time inside them is shown struck through and doesn't ring.
- cards per session, new cards per day, beeps if no answer
- beep volume (with test beep) and brightness
- language: English or Nederlands (switches straight away, parent mode included)
- test wake-up in 1 minute, change PIN, reset all progress
- **Exit kiosk for 30 min (maintenance)**: leaves lock task and opens Settings. Because the
  navigation bar is off-screen, the way back is the **"Kiosk paused" notification** in the shade
  (or wait 30 minutes; it returns by itself).

## Changing cards and schedule

On the device: parent mode (above). From the Mac:

```sh
scripts/settings.sh                                              # show
scripts/settings.sh '{"week":"holiday"}'                         # holiday weeks from now
scripts/settings.sh '{"school":{"tue":["07:45","16:00","20:30"],"quietStart":"21:15"}}'
scripts/settings.sh '{"tables":[2,3,4,5,10],"maxFactor":10}'
scripts/settings.sh '{"sessionSize":6,"newPerDay":4}'
scripts/settings.sh '{"volumePercent":60,"beepRepeats":3,"brightness":90}'
scripts/settings.sh '{"language":"nl"}'                          # Dutch ("" = the player's own language)
scripts/settings.sh '{"division":"facts"}'                       # division without remainders ("off", "remainders")
```

Only the fields given change (in a plan, only the days given); the next wake-up is rescheduled
immediately. The plans are `"school"` and `"holiday"`, with days `"mon"` to `"sun"`. Cards are every `a × b`
where a or b is a selected table and both are in 2..maxFactor (plus the selected tables
themselves); `7×8` and `8×7` are separate cards. Defaults (2–12, up to 12×12 = 121 cards; on a player
set to Dutch, 2–10 up to 10×10 = 81 cards, as Dutch schools teach "de tafels t/m 10") live in
`app/src/main/java/app/timestables/core/Settings.java`.

## Updating the app

```sh
scripts/build.sh release && scripts/install.sh release
```

Progress and settings are kept. On a hardened device `install.sh` lifts the install block, installs
and re-hardens automatically. **Back up `keystore/`** (git-ignored): updates must be signed with the
same key, and a device-owner app can't simply be uninstalled and reinstalled.

## Scripts

| Script | Does |
|---|---|
| `build.sh [debug\|release]` | unit tests + APK. Debug builds are `testOnly` (removable device owner) |
| `install.sh [debug\|release] [--force]` | install/update in place, handles hardened devices, syncs the clock, saves her progress to `logs/backup-*/` before and after; refuses while she's using the player (a call, a play, her book) unless `--force` |
| `provision.sh [--keep-radios] [--tz Europe/Amsterdam]` | device owner (asks), Doze whitelist, DuraSpeed + vendor auto shutdown off, Wi-Fi/BT off, nav bar off-screen, DND off, kiosk policies, time zone (Europe/London unless `--tz`), hides 41 apps, clock |
| `set-pin.sh` | set or reset the parent PIN (hidden input, stored only as a salted PBKDF2 hash) |
| `settings.sh [json]` | show or change settings |
| `sandbox.sh on [progress.json] \| off` | check any screen on the player without touching her progress: a throwaway copy (her progress, or a test file) with her settings and a parent PIN of its own; ends when the screen goes off, after 20 minutes or when a real call is due |
| `harden.sh [--yes]` | restrictions: no factory reset (Settings), safe boot, users, installs/uninstalls, accounts, date/time, Bluetooth, crash dialogs. **USB debugging stays on.** |
| `unharden.sh [--keep-owner] [--yes]` | emergency undo (see Recovery) |
| `logs.sh [lines\|--follow]` | pulls `app.log` (wakes, beeps, sessions), `reviews.jsonl` and a copy of her progress and settings (`logs/backup-*/`) into `logs/`; prints the device state and her collection, and says when the extra stickers are running out |
| `sync-time.sh` | sets the device clock from the Mac |

Under the hood the scripts talk to the app through `CommandReceiver`, an adb-only broadcast receiver
(protected by `android.permission.DUMP`, which `adb shell` has and apps can't get):
`adb shell am broadcast -n app.timestables/.CommandReceiver -a app.timestables.cmd.STATUS`.

## The scheduler (child-tuned SM-2)

Implemented from the Anki manual's description of its SM-2 variant (not Anki's AGPL code):

- **New cards:** a wrong answer repeats 2 cards later in the same session; a right one comes back at
  the next session the same day; right again → 1 day. Easy → 3 days.
- **Reviews:** Good → interval × ease (start 2.5), Easy → × ease × 1.3 and ease +0.15, Again → ease
  −0.20, relearn in the session, then 1 day. Overdue cards get credit for the extra days (Anki's rule).
- **Graded automatically** from the typed answer and how long she took to **start** typing (so
  typing speed doesn't count): wrong → Again; right within 3 s → Easy; right later → Good; right but
  after **more than 10 s** → Hard (interval × 1.2, ease −0.15, and a learning card doesn't graduate
  yet). Times tables should be automatic, not worked out. Over 90 s is ignored as distraction.
  A card missed earlier the same day (in this session or an earlier one) can't come back as Easy.
- A wrong number is marked wrong as soon as it has as many digits as the answer, so she can't keep
  trying numbers until one is accepted.
- **Tricky cards:** forgotten 4 times → "tricky" (💪 shown, interval capped at 14 days) until
  remembered at that cap.
- Intervals capped at **60 days** so facts stay fresh, ±5% fuzz from 7 days so cards spread out,
  and **7×8 and 8×7 never in the same session** (Anki's "bury siblings").
- **What goes in a session**, in this order: cards she is still learning (missed ones, and new ones
  waiting for their second go, counted as due up to 30 minutes early so they don't miss a call by a
  few minutes), then due reviews, oldest first, then new cards. At most **2 new cards a session**,
  and **none while 2 cards are still being learned**, so hard facts settle before more arrive (all at
  once, 9×6, 9×7 and 9×8 got 1 in 5 right for three calls running). Up to 5 new cards a day by
  default (15 on ours); due cards come first, so new cards slow down by themselves when reviews pile up.
- **Practice cards fill the rest:** places nothing needs go to cards she has already met, least
  established first, skipping ones answered today. Like a bonus round they are practice only (the
  schedule is untouched) and `reviews.jsonl` marks them `"practice":true`. A session with nothing
  due and no new card allowed is not a practice session: the call stays silent, and playing by
  hand gives a bonus round. The log says what each session was made of, e.g.
  `session start: 8 cards (2 learning, 3 due, 2 new, 1 practice)`.
- Every answer is appended to `reviews.jsonl` (time, card, what she typed, grade, response time, interval),
  enough to fit an FSRS model to her own data later if wanted.

Tests: `app/src/test/java/app/timestables/core/` (JVM, run by `build.sh`).

## Badges

🌱 First steps · 🔥 3-day streak · 📅 7 days · 🚀 14 days · 🏆 30 days · 🎯 perfect session ·
💎 10 perfect sessions · 🐦 early bird (5 mornings) · 🏠 full house (every call in a day) ·
⚡ 10 quick right answers in a row · 💪 beat a tricky card · 💯/🎖️/👑 100/500/1000 answers ·
🌓 half mastered · 🌕 everything mastered · 🏅 "7× master" for each table. With division:
➗ first division fact · 🍪 first remainder · 🏅 "÷7 master" for each table.
A streak counts days with at least one finished session; it isn't broken until a whole day is missed.

## Stickers

Celebration screens can show a sticker with a line under it. Stickers are personal pictures, so they
live in **`family-assets/`, which is git-ignored** and only bundled into your local build, with one
set per language (the lines under them are in that language): `family-assets/en/stickers/`,
`family-assets/nl/stickers/`.

- the **first set** goes straight in `family-assets/<lang>/stickers/` (we use 9). She collects these
  with a count ("New sticker! 4 of 9"), and completing the set unlocks riddles
- the **extra stickers** go in `family-assets/<lang>/stickers/more/`. They join after the unlock with no
  total shown, so the collection just keeps growing and finishing it isn't a goal in itself
- PNG/JPG/WebP, about 300–360 px, transparent background with a white sticker border looks best
- `family-assets/<lang>/stickers/phrases.txt` maps each file to its line: `wow.png: Wow!! Amazing!`,
  `more/cap.png: Hats off to you!`
- rebuild and install: `scripts/build.sh release && scripts/install.sh release`

One sticker appears per celebration. Before the unlock at most one a day is new; after it the first
extra sticker comes the next day, then a new one at most every 3 days (`newStickerEveryDays`), and
other celebrations re-show ones she has. `scripts/logs.sh` says when fewer than 4 new ones are left.
With no stickers at all the app uses emoji, and riddles unlock after 7 days of practice instead.
Back this folder up along with `keystore/`.

## Riddles

`app/src/main/assets/en/riddles.txt` holds 100+ riddles in the order she gets them: classic riddles
and number riddles she can work out in her head, each with an answer and sometimes a "did you
know?" for the back of the card. The format is in the file's header. `assets/nl/riddles.txt` is the
Dutch bank: written in Dutch rather than translated, since most riddles are wordplay (Dutch ones
such as "zeven" without its z being "even"), with the number riddles in euros and Dutch names. Your
own riddles (family jokes and so on) can go in the git-ignored `family-assets/<lang>/riddles-family.txt`,
same format; one is mixed in after every four. Progress remembers riddles by their question, so the list can be
edited or reordered later without her getting one twice. When the list runs out it starts again
from the riddle she had longest ago.
Each bank has division riddles mixed in, including what a remainder means in real life (100
children, coaches of 52: 2 coaches, not 1 r 48).

## Languages

Everything on screen is in English or Dutch: the child's screens, her book, the riddles, the
badges, parent mode and the PIN pad. The language is the player's own (Android's language
setting) unless parent mode or `scripts/settings.sh '{"language":"nl"}'` picks one.

- **Texts** are Android string resources: `app/src/main/res/values/strings.xml` (English) and
  `values-nl/strings.xml` (Dutch). Dates, day names and decimals follow the language ("do 26 nov.",
  "2,5 s").
- **Riddles and stickers** are written per language rather than translated: `assets/<lang>/riddles.txt`
  and `family-assets/<lang>/stickers/` (see [Stickers](#stickers) and [Riddles](#riddles)). A language
  with no stickers yet celebrates with emoji, and riddles unlock after 7 days of practice.
- **Adding a language:** a `values-xx/strings.xml` with every string of the English one,
  `assets/xx/riddles.txt`, and `xx` in `Lang.SUPPORTED`. `LanguagesTest` fails until every string,
  badge and riddle bank is there with the same placeholders.
- **Fitting the screen:** longer words mustn't break a layout, so the app checks itself. Texts that
  shrink to fit never grow so big that a word has to be split, and the slider's label shrinks to
  its track. `adb shell am broadcast -n app.timestables/.CommandReceiver -a app.timestables.cmd.AUDIT`
  reports any text on screen that is clipped, cut short, split mid-word or running off the edge;
  `AUDIT_RIDDLES` lays every riddle of the bank out on the riddle cards showing (front and back),
  and `AUDIT_PHRASES`, on a done screen with a sticker, tries every sticker line and badge line.
  `tools/screen-tour/` drives the emulator through every screen in a language, screenshotting and
  auditing each one: run it after changing texts, and on new stickers' phrases.

## Recovery and unlocking

- **Forgot the PIN:** `scripts/set-pin.sh`.
- **Unlock the device completely** (back to a normal player): `scripts/unharden.sh`. Clears all
  restrictions, unhides apps, drops the kiosk as home, re-enables the status bar and lock screen,
  puts the navigation bar back, makes Launcher3 home and removes device owner. `--keep-owner` keeps
  ownership so `provision.sh` can re-lock later. Progress is kept.
- **App broken but adb works:** install a fixed build (`install.sh`), or `unharden.sh`. With a
  debug (testOnly) build, `adb shell dpm remove-active-admin app.timestables/.AdminReceiver` also
  removes device owner.
- **No adb at all:** parent mode → Exit kiosk → Settings → Developer options → USB debugging.
  Hardening never sets `DISALLOW_DEBUGGING_FEATURES`.
- **Last resort:** the hardware recovery factory reset (on MediaTek usually Power + Volume Up from
  off → recovery → Wipe data). **Software can't prevent this**; `DISALLOW_FACTORY_RESET` only blocks
  the Settings route. It wipes everything, including the app and progress.

## Known limits and device quirks

- Holding power ~10 s forces a hardware restart (it comes back into the kiosk); recovery-mode reset
  can't be blocked.
- The navigation bar is pushed off-screen with `wm overscan` (Android 10 only). Without it, Android's
  "immersive panic" re-shows it for ~2.5 s when power is pressed off and on within 5 s.
- `FLAG_KEEP_SCREEN_ON` is unreliable on this firmware after an alarm wake, so the app holds its own
  screen wake lock while calling (up to ~10.5 min) and during a session (until 3 min after the last touch).
- No network: the clock drifts slowly and loses a second or so per reboot; every `install.sh` resyncs.
- **Vendor auto shutdown**: out of the box this firmware powers the phone **off 60 minutes after the
  screen goes off** whenever no USB cable is attached (a hidden "Auto Shutdown" in Settings,
  property `persist.sys.auto.sd.time`; skipped while charging over USB or playing music, which is
  why cabled tests never showed it). That would silently kill every wake after the first. `provision.sh`
  sets it to `0` (never) and checks it; `scripts/logs.sh` prints it. If the player is ever found off
  with its charging screen, check `adb shell getprop sys.boot.reason` (`shutdown,shutdown_by_time` =
  this) and re-run `adb shell setprop persist.sys.auto.sd.time 0`.
- Vendor firmware: SELinux is **permissive**, the build fingerprint is spoofed, MediaTek DuraSpeed
  (background killer) is turned off and hidden by `provision.sh`, and the vendor factory-test app
  (`com.teksun.factorytest`) is hidden.

Not proven yet on the real device:

- **Battery over many days:** "about 4 days per charge" is extrapolated from one day and one night.
- **Weeks without a reboot:** the longest uninterrupted run so far is 2 days. The alarm is re-armed
  after every wake, so no trouble is expected.
- **A completely flat battery, then recharging:** a normal reboot comes straight back into the
  kiosk, but a flat-battery start hasn't been tried.
- **The 10-minute limit for carrying on a session** was waited out on the emulator (paused at
  17:31:52, "Carry on" offered at 17:32, gone at 17:42:09), not yet on the player.
- **Long-term badges** (30-day streak, everything mastered) are covered only by the JVM tests.
- **School weeks** were checked by moving the emulator's clock through a week; the player starts
  its first one on 2 November 2026.
- **A determined child:** only the escape routes in G3 were tried. A hardware factory reset through
  recovery can't be blocked by any app.

## Layout

```
app/src/main/java/app/timestables/
  core/            pure Java: Srs (scheduler), Answer (grading), Session, Deck, Badges, WakePlanner,
                   Settings, WeekPlan, Json, PinHasher, Riddle, Division, Question, Tricks
  KioskActivity    the child's screen          ParentActivity  PIN-protected settings
  StoryView, RiddleCardView, RiddleBank        unlock explainer, riddle cards (seal, flip), the list
  BookView, TablesMapView, StickerIcon         her book
  Alarms, WakeReceiver, SystemEventsReceiver   wake-ups and rescheduling
  Kiosk, Maintenance, AdminReceiver            device-owner policy
  CommandReceiver  adb commands for scripts/   Stickers, Chime, ConfettiView, SlideToStart, PinPad, Ui
  Lang, BadgeText, LayoutAudit                 languages, badge names, the text-fit check
  BatteryView                                  the battery corner of the sleeping screen
  FactFlipView, GroupsView                     division: a new fact's intro, a remainder's dots
app/src/main/res/values*/strings.xml           every text, per language
app/src/main/assets/<lang>/riddles.txt         the riddles, per language
devopts/           helper APK to open Developer options
family-assets/     (git-ignored) personal stickers (and optional riddles), per language, bundled into local builds
scripts/           build/install/provision/harden/unharden/logs/...
tools/screen-tour/ emulator tour of every screen with the text-fit audit
```

## Licence

[MIT](LICENSE). The riddle cards' decorative capitals are Cinzel Decorative by Natanael Gama (SIL
Open Font License, `app/src/main/assets/fonts/`); the sticker icon is "sticker" from
[Phosphor Icons](https://phosphoricons.com) (MIT), redrawn in `StickerIcon.java`.
