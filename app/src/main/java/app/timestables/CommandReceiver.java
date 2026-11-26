package app.timestables;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.PowerManager;

import app.timestables.core.Deck;
import app.timestables.core.Json;
import app.timestables.core.PinHasher;
import app.timestables.core.Settings;

import java.util.Arrays;
import java.util.List;

/**
 * Maintenance commands for the scripts in scripts/. Protected by android.permission.DUMP in the
 * manifest: `adb shell` holds it, ordinary apps cannot. Results come back as the broadcast's result
 * data, which `adb shell am broadcast` prints.
 *
 * <pre>
 * am broadcast -n app.timestables/.CommandReceiver -a app.timestables.cmd.STATUS
 *   PROVISION [--es hide pkg1,pkg2] [--es tz Europe/London]
 *   HARDEN | ALLOW_INSTALLS | UNHARDEN [--ez remove_owner true]
 *   SET_PIN --es pin 1234
 *   TEST_WAKE --ei seconds 60 [--es method alarmclock|exact]
 *   SETTINGS [--es json '{"week":"holiday","school":{"mon":["07:45","17:00"]}}']   show, or merge and apply
 *   SET_TIME --el millis <epoch ms>        (auto time is switched off)
 *   RESTRICT --es add|clear no_safe_boot
 *   CAPTURE --ez allow true|false          screenshots (blocked unless allowed)
 *   SANDBOX --ez on true|false [--es progress file.json] [--ez force true] [--ez keep true]
 *                                          a throwaway copy on screen (see Store); ends at screen off,
 *                                          unless keep (screen tours), after 20 min, or at a real call
 *   AUDIT | AUDIT_RIDDLES | AUDIT_PHRASES | AUDIT_FEEDBACK   text that doesn't fit: on screen now,
 *                                          every riddle on the riddle cards showing, every sticker phrase
 *                                          on a done screen, every wrong-answer explanation on a question
 *   BACKUP                                 copies progress and settings (and older copies kept by an
 *                                          update) to files/backup/ in the external dir, for adb pull
 *   SCHEDULE | BEEP | RESET_PROGRESS
 * </pre>
 */
public class CommandReceiver extends BroadcastReceiver {
    private static final String PREFIX = "app.timestables.cmd.";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = String.valueOf(intent.getAction());
        String cmd = action.startsWith(PREFIX) ? action.substring(PREFIX.length()) : action;
        String result;
        try {
            result = run(context, cmd, intent);
        } catch (RuntimeException e) {
            result = "ERROR " + e;
        }
        AppLog.log(context, "adb command " + cmd + ": " + result);
        setResultData(result);
    }

    private String run(Context context, String cmd, Intent intent) {
        switch (cmd) {
            case "STATUS":
                return status(context);
            case "PROVISION": {
                StringBuilder sb = new StringBuilder(Kiosk.applyBasePolicies(context));
                String tz = intent.getStringExtra("tz");
                if (tz != null) sb.append("; ").append(Kiosk.setTimeZone(context, tz));
                String hide = intent.getStringExtra("hide");
                if (hide != null) sb.append("; ").append(Kiosk.hidePackages(context, Arrays.asList(hide.split(","))));
                sb.append("; next wake ").append(Alarms.format(Alarms.scheduleNext(context, "provision")));
                return sb.toString();
            }
            case "HARDEN":
                return Kiosk.harden(context);
            case "ALLOW_INSTALLS":
                return Kiosk.allowInstalls(context);
            case "UNHARDEN":
                return Kiosk.unharden(context, intent.getBooleanExtra("remove_owner", false));
            case "SET_PIN": {
                String pin = intent.getStringExtra("pin");
                if (!PinHasher.isValidPin(pin)) return "ERROR pin must be 4-8 digits";
                Store.get(context).setPinHash(PinHasher.hash(pin));
                return "PIN set";
            }
            case "TEST_WAKE": {
                int seconds = intent.getIntExtra("seconds", 60);
                boolean alarmClock = !"exact".equals(intent.getStringExtra("method"));
                return "test wake at " + Alarms.format(Alarms.scheduleTest(context, seconds, alarmClock));
            }
            case "SETTINGS": {
                Store store = Store.get(context);
                String json = intent.getStringExtra("json");
                if (json != null) {
                    try {
                        Json.settingsFromJson(json, store.settings());
                    } catch (org.json.JSONException e) {
                        return "ERROR bad json: " + e.getMessage();
                    }
                    store.saveSettings();
                    Kiosk.applyDisplaySettings(context, store.settings());
                    Alarms.scheduleNext(context, "settings via adb");
                }
                return Json.settingsToJson(store.settings()).replace("\n", "");
            }
            case "SET_TIME": {
                long millis = intent.getLongExtra("millis", 0);
                if (millis < 1_600_000_000_000L) return "ERROR --el millis <epoch ms> required";
                return Kiosk.setTime(context, millis) + "; now " + Alarms.format(System.currentTimeMillis());
            }
            case "RESTRICT": {
                String add = intent.getStringExtra("add");
                String clear = intent.getStringExtra("clear");
                if (add != null) return Kiosk.restrict(context, add, true);
                if (clear != null) return Kiosk.restrict(context, clear, false);
                return "ERROR --es add|clear <restriction> required";
            }
            case "CAPTURE":
                if (!intent.hasExtra("allow")) return "ERROR --ez allow true|false required";
                return Kiosk.allowScreenCapture(context, intent.getBooleanExtra("allow", false));
            case "SANDBOX": {
                if (!intent.hasExtra("on")) return "ERROR --ez on true|false required";
                boolean on = intent.getBooleanExtra("on", false);
                String mode = ParentActivity.open ? "PARENT" : KioskActivity.currentMode;
                if (on && !"SLEEPING".equals(mode) && !intent.getBooleanExtra("force", false)) {
                    return "ERROR the player is in use right now (" + mode + "); add --ez force true";
                }
                // The kiosk switches stores itself, on its own thread, after dropping what it shows.
                context.startActivity(new Intent(context, KioskActivity.class)
                        .setAction(KioskActivity.ACTION_SANDBOX)
                        .putExtra("on", on)
                        .putExtra("progress", intent.getStringExtra("progress"))
                        .putExtra("keep", intent.getBooleanExtra("keep", false))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                return on ? "sandbox requested: check STATUS for sandbox=on" : "sandbox ending";
            }
            case "AUDIT":
                return audit(LayoutAudit.screen());
            case "AUDIT_RIDDLES":
                return audit(LayoutAudit.riddles());
            case "AUDIT_FEEDBACK": {
                android.app.Activity a = LayoutAudit.current();
                if (!(a instanceof KioskActivity)) return "ERROR needs the kiosk's question or feedback screen";
                return audit(((KioskActivity) a).auditFeedback());
            }
            case "AUDIT_PHRASES": {
                android.app.Activity a = LayoutAudit.current();
                if (!(a instanceof KioskActivity)) return "ERROR needs the kiosk's done screen";
                return audit(((KioskActivity) a).auditPhrases());
            }
            case "BACKUP":
                return Store.real(context).exportBackup(); // always hers, even during a sandbox
            case "SCHEDULE":
                return "next wake " + Alarms.format(Alarms.scheduleNext(context, "adb"));
            case "BEEP":
                Chime.wake(context);
                return "beep played";
            case "RESET_PROGRESS":
                Store.get(context).resetProgress();
                return "progress reset";
            default:
                return "ERROR unknown command " + cmd;
        }
    }

    /** "ok" or the problems, one per line (the first line of riddle and phrase audits says what was tried). */
    private static String audit(List<String> found) {
        int problems = 0;
        for (String f : found) if (!f.startsWith("(") && !f.matches("^\\d+ (riddles|phrases|explanations).*")) problems++;
        return (problems == 0 ? "ok" : problems + " problem(s)") + (found.isEmpty() ? "" : "\n" + String.join("\n", found));
    }

    private static int divisionMet(Store store) {
        int n = 0;
        for (app.timestables.core.Card c : store.deck().cards.values()) {
            if (c.kind != app.timestables.core.Card.Kind.TIMES && c.state != app.timestables.core.Card.State.NEW) n++;
        }
        return n;
    }

    private static String status(Context context) {
        Store store = Store.get(context);
        Context lang = Lang.apply(context);
        Settings s = store.settings();
        long now = System.currentTimeMillis();
        List<?> active = store.activeCards();
        Deck.Stats stats = Deck.stats(store.activeCards(), now);
        PowerManager pm = context.getSystemService(PowerManager.class);
        AudioManager am = context.getSystemService(AudioManager.class);
        BatteryManager bm = context.getSystemService(BatteryManager.class);
        ActivityManager.RunningAppProcessInfo me = new ActivityManager.RunningAppProcessInfo();
        ActivityManager.getMyMemoryState(me);
        java.time.DayOfWeek today = java.time.LocalDate.now().getDayOfWeek();
        return "mode=" + (ParentActivity.open ? "PARENT" : KioskActivity.currentMode)
                + " sandbox=" + (Store.inSandbox() ? "on" : "off")
                + " deviceOwner=" + Kiosk.isDeviceOwner(context)
                + " lockTask=" + Kiosk.lockTaskStateName(context)
                + " maintenance=" + store.inMaintenance(now)
                + " pinSet=" + (store.pinHash() != null)
                + " nextWake=" + Alarms.format(store.nextWake()).replace(' ', '_')
                + " cards=" + active.size() + " due=" + stats.due + " unseen=" + stats.unseen
                + " sessionSize=" + s.sessionSize + " week=" + s.week
                + " today=" + s.plan().on(today).toString().replace(" ", "")
                + " lang=" + Lang.code(lang)
                + " division=" + s.division + " divMet=" + divisionMet(store)
                + " stickers=" + store.deck().stickers.size() + " newStickersLeft=" + store.deck().stickersLeft(Stickers.more(lang))
                + " riddles=" + (store.deck().unlockedDay > 0 ? store.deck().riddles.size() + "/" + RiddleBank.get(lang).size() : "locked")
                + " alarmVol=" + am.getStreamVolume(AudioManager.STREAM_ALARM) + "/" + am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                + " screenOn=" + pm.isInteractive()
                + " ignoringBatteryOpt=" + pm.isIgnoringBatteryOptimizations(context.getPackageName())
                + " battery=" + bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + "%"
                + " importance=" + me.importance
                + " restrictions=" + Kiosk.activeRestrictions(context)
                + " screenshots=" + (Kiosk.isDeviceOwner(context)
                        && Kiosk.dpm(context).getScreenCaptureDisabled(AdminReceiver.component(context)) ? "blocked" : "allowed")
                + " hidden=" + Kiosk.hiddenPackages(context).size();
    }
}
