# How it works

A tour of the moving parts, for anyone changing the code or porting it to another device.

## The wake-up chain

```
Alarms.scheduleNext ──setAlarmClock()──▶ WakeReceiver ──▶ KioskActivity (CALLING) ──slide──▶ session
        ▲                                     │                                                │
        └──── after every wake, screen-off, ◀─┘ schedules the next one first                   │
              boot, time change, update,                                                       │
              app resume                       ◀──────────── screen off, back to SLEEPING ◀────┘
```

- **One alarm at a time.** `Alarms.scheduleNext` asks `WakePlanner` for the next wake-up time in
  the week plan in use (school or holiday weeks: each day has its own times) that isn't in that
  plan's quiet hours, and sets a single `AlarmManager.setAlarmClock()` alarm. That's the strongest
  alarm Android has: it leaves Doze early and is never deferred.
- **Rescheduled from everywhere**, so a missed broadcast can't break the chain: right after each wake
  fires, when the screen goes off, on boot (`BOOT_COMPLETED` and `LOCKED_BOOT_COMPLETED`), when the
  time or time zone changes, after an app update, and whenever the kiosk screen resumes (as HOME,
  it resumes after every boot).
- **`WakeReceiver`** logs the wake (how late it was, screen state, Doze, battery %), schedules the
  next one, and skips this one if `Session.nothingToDo` says nothing is due and no new card is
  allowed today. Otherwise it turns the screen on with a wake lock and starts `KioskActivity`.
- **`KioskActivity`** moves through `SLEEPING → CALLING → QUESTION ⇄ FEEDBACK → DONE → SLEEPING`,
  with `DONE → STORY` (unlock explainer, riddle cards) after the first finished session of a day,
  and `SLEEPING ⇄ BOOK` when she opens her book.
  While calling it holds its own screen wake lock and chimes on the alarm stream every 2 minutes,
  up to 5 times. `FLAG_KEEP_SCREEN_ON` isn't used because it proved unreliable on this firmware
  after an alarm wake.
- **What a wake-up does depends on what she's doing:**
  - screen off, or the sleeping screen → the normal call
  - answering cards, the done screen, or the riddle screens → nothing; she carries on
  - reading her book → no alarm and the book stays open: a soft chime and a "🔔 Time to play!"
    banner with a Play button at the bottom
  - parent mode open → scheduled calls are skipped (a test wake-up still goes through)
- **When the screen goes off, everything lands somewhere sensible:**
  - mid-play (power button, or 3 minutes without a touch) → the play is kept, and "↩ Carry on"
    picks it up if she comes back within 10 minutes
  - the done screen or the riddle screens → the riddle is already saved and stays **sealed**
    (on the sleeping screen too) until she opens it, there or in her book; an unfinished unlock
    explainer replays after her next play
  - parent mode → it closes, so the next person to turn the screen on finds the kiosk
- **Timeouts:** the call chimes 5 times, 2 minutes apart; a play pauses 3 minutes after the last
  touch; the done screen sleeps after 6–10 s (60 s when riddles are waiting); the book and the
  riddle screens after 90 s untouched; the Play/Book buttons go back to the slider after 10 s;
  parent mode closes after 3 minutes.
- `scripts/install.sh` asks the app what it is showing first and refuses to update while she's
  using it (`--force` overrides).

## Kiosk lock-down

The app is the **device owner** (set once over adb with `dpm set-device-owner`), which lets it:

- run in **lock task** mode with no system UI features, so Home, Recents, the notification shade
  and the power menu do nothing
- be the **permanent HOME** app, so it is what Android starts after every boot
- turn off the lock screen and the status bar, set the screen timeout and brightness, postpone
  system updates, set the time and time zone, and hide other apps
- add user restrictions: `no_safe_boot` and `no_add_managed_profile` at provisioning time, and the
  rest in `harden.sh` (factory reset from Settings, installs and uninstalls, accounts, users,
  date/time, Bluetooth, crash dialogs)
- turn off screenshots and screen recording for the whole device, re-applied every time the kiosk
  resumes (`CAPTURE --ez allow true` lifts it while checking screens from the Mac)

`Kiosk.java` applies these, `Maintenance.java` handles the 30-minute "exit kiosk" from parent
mode, and `AdminReceiver` is the device-admin component. The navigation bar is pushed off-screen
with `wm overscan` by `provision.sh`, because Android 10's immersive mode briefly lets it reappear.

## Talking to the app from the Mac

The scripts drive the app through `CommandReceiver`, a broadcast receiver protected by
`android.permission.DUMP`. `adb shell` holds that permission and ordinary apps can't get it, so only
someone with USB debugging access can send commands:

```sh
adb shell am broadcast -n app.timestables/.CommandReceiver -a app.timestables.cmd.STATUS
```

The commands are `STATUS`, `PROVISION`, `HARDEN`, `ALLOW_INSTALLS`, `UNHARDEN`, `SET_PIN`,
`TEST_WAKE`, `SETTINGS`, `SET_TIME`, `RESTRICT`, `CAPTURE`, `SANDBOX`, `BACKUP`, `SCHEDULE`, `BEEP`,
`RESET_PROGRESS`, and `AUDIT`, `AUDIT_RIDDLES`, `AUDIT_PHRASES` (text that doesn't fit, see the
README's [Languages](../README.md#languages)).
`scripts/env.sh` wraps them as `app_cmd`.

## Data

| What | Where | Notes |
|---|---|---|
| cards, streaks, badges, stickers collected, riddles dealt | `progress.json` in app-private storage | written atomically after every answer; a corrupt file is kept aside, not lost. Riddles are stored by a hash of the question, so the list can change. Division cards are a separate list (`divCards`) that a version without division ignores. When an update changes the format, the old file is first kept as `progress.v1.json` (and so on). `BACKUP` copies these where adb can pull them (`logs.sh` and `install.sh` do) |
| riddles | `assets/<lang>/riddles.txt` (+ optional `riddles-family.txt`) | in the APK, one bank per language; see the README |
| texts | `res/values/strings.xml`, `res/values-nl/strings.xml` | in the APK; the language is the player's own unless the settings pick one |
| settings | `settings.json` in app-private storage | parent mode or `scripts/settings.sh`; holds both week plans and which is in use. A file from before week plans becomes the holiday plan, still in use |
| parent PIN | SharedPreferences | salted PBKDF2-HMAC-SHA256 hash (20,000 iterations); wrong PINs lock it out for a minute, doubling |
| event log | `/sdcard/Android/data/app.timestables/files/app.log` | wakes, chimes, sessions, policies; rotates at 512 KB |
| answer history | `.../files/reviews.jsonl` | one JSON line per answer: card, what was typed, right or wrong, grade, response time, interval |

App updates keep everything. Unhardening keeps everything. A factory reset loses everything.

**Sandbox** (`scripts/sandbox.sh`): `Store` can swap in a throwaway copy, in `files/sandbox/`, of
her progress (or a test file pushed with adb) and settings, with a parent PIN of its own. Every
screen, parent mode included, can then be checked on the player itself, and nothing done there
reaches her data: answers aren't added to `reviews.jsonl`, log lines are marked `[sandbox]`, and
the alarm keeps following her real schedule (`Store.real`). The kiosk makes the switch itself,
after dropping whatever it was showing, and switches back when the screen goes off, after
20 minutes, or when a real call is due.

## Code layout

- `core/` is plain Java with no Android dependencies, and has the JVM unit tests:
  - `Srs`: the scheduler
  - `Answer`: grading
  - `Session`: picking and running cards
  - `Deck`: all cards and history
  - `Badges`, `WakePlanner`, `WeekPlan` (one kind of week: times per day, quiet hours), `Settings`,
    `Json`, `PinHasher`
  - `Riddle`: the riddle list format; dealing riddles and unlocking them lives in `Deck`
- The Android side is deliberately small: plain Views built in code, no AndroidX, no XML layouts.
  The activities ignore Android's text size setting (`Ui.fixedTextSize`), so every screen is laid
  out at one size: the X55 ships set to "Largest", which wrapped labels and cut buttons off.
  `Ui` holds the colours, the button style and the riddle cards' decorative font (Cinzel
  Decorative, SIL Open Font License, in `assets/fonts/` with its licence). `RiddleCardView` draws
  the cards (the wax seal, the 3D flip), `StoryView` the screens after a session, `BookView` and
  `TablesMapView` her book.

## Verified on the real device

| Gate | Result | How |
|---|---|---|
| G1 sideload | PASS | `adb install` |
| G2 device owner | PASS | `dpm set-device-owner` with 0 accounts and 1 user; no reset needed |
| G3 lock task | PASS | Home, Back, Recents, shade, assistant blocked; power long-press shows no menu; no lock screen after power off and on; safe mode blocked by `DISALLOW_SAFE_BOOT` |
| G4 autonomous wake | PASS | short tests from screen-off, in forced deep Doze and with the process killed; **unplugged for 4.5 hours**, the 12:30 wake fired 1 s late after 2 hours with the screen off, chimed 5 times and went back to sleep; **unplugged for 18¾ hours overnight**, 16:00 correctly stayed asleep (nothing due), 18:00 and 08:30 fired 1 s late, silent through quiet hours, no shutdown |
| G5 reboot | PASS | boots straight into the kiosk, lock task on, alarm re-armed |
| G6 time | PASS | no network, so auto time is off and the clock is set from the Mac to within about 0.1 s (it drifted about 1 s in 18 hours); the switch from summer to winter time (25 Oct 2026) happened by itself, and the 08:30 wake set the evening before fired at 08:30 GMT |

The unplugged test is the one that matters most. The first overnight run failed because of the vendor
auto shutdown (see [device setup](device-setup.md#7-provision-device-owner-and-kiosk)), which no
cabled test could reveal.
