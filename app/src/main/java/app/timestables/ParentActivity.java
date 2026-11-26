package app.timestables;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import app.timestables.core.Deck;
import app.timestables.core.PinHasher;
import app.timestables.core.Settings;
import app.timestables.core.WeekPlan;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/** PIN-protected settings. Changes are saved and applied when leaving the screen. */
public class ParentActivity extends Activity {
    private static final long IDLE_CLOSE_MS = 3 * 60_000L;
    /** True while parent mode is on screen: a scheduled wake-up then leaves it alone. */
    static volatile boolean open;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable idleClose = this::finish;
    private Store store;
    private Settings settings;
    /** The week plan the times editor shows: the one in use when parent mode opens. */
    private String editing;
    private LinearLayout list;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.fixedTextSize(Lang.apply(base)));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = Store.get(this);
        settings = store.settings();
        editing = settings.week;
        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.parent_scroll); // keeps the place when a language switch redraws the screen
        scroll.setBackgroundColor(Ui.BG);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16);
        list.setPadding(pad, pad, pad, Ui.dp(this, 48));
        scroll.addView(list);
        setContentView(scroll);
        build();
        AppLog.log(this, "parent mode opened");
    }

    @Override
    protected void onResume() {
        super.onResume();
        LayoutAudit.resumed(this);
        open = true;
        onUserInteraction();
    }

    @Override
    public void onUserInteraction() {
        handler.removeCallbacks(idleClose);
        handler.postDelayed(idleClose, IDLE_CLOSE_MS);
    }

    @Override
    protected void onPause() {
        super.onPause();
        open = false;
        handler.removeCallbacks(idleClose);
        store.saveSettings();
        AppLog.log(this, "settings saved: " + settings.week + " week; school " + settings.school
                + "; holiday " + settings.holiday);
        Kiosk.applyDisplaySettings(this, settings);
        Alarms.scheduleNext(this, "settings");
    }

    /**
     * The screen went off (or something covered us): close, so whoever turns the screen on next finds
     * the kiosk, never an unlocked parent mode.
     */
    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations() && !isFinishing()) {
            AppLog.log(this, "parent mode closed: screen off");
            finish();
        }
    }

    private void build() {
        list.removeAllViews();
        long now = System.currentTimeMillis();

        title(getString(R.string.parent_title));

        section(getString(R.string.parent_progress));
        Deck.Stats st = Deck.stats(store.activeCards(), now);
        Deck deck = store.deck();
        long today = store.srs().dayNumber(now);
        body(getString(R.string.stats_cards, st.total) + "\n"
                + getString(R.string.stats_levels, st.mastered, st.learning, st.unseen) + "\n"
                + getString(R.string.stats_due, st.due, st.tricky, deck.newDay == today ? deck.newCount : 0, settings.newPerDay) + "\n"
                + getString(R.string.stats_answers, st.answers, st.accuracyPercent()) + "\n"
                + getString(R.string.stats_streak, deck.streak(today), deck.totalSessions()) + "\n"
                + getString(R.string.stats_stickers, deck.stickers.size(),
                        deck.stickersLeft(Stickers.starter(this)) + deck.stickersLeft(Stickers.more(this))) + "\n"
                + (deck.unlockedDay > 0 ? getString(R.string.stats_riddles, deck.riddles.size(), RiddleBank.get(this).size())
                        : getString(R.string.stats_riddles_locked)) + "\n"
                + getString(R.string.stats_next_wake, store.nextWake() > 0
                        ? Alarms.formatDay(store.nextWake(), Lang.locale(this)) : getString(R.string.stats_none)));
        if (!app.timestables.core.Division.OFF.equals(settings.division)) body(divisionStats());
        body(hardestCards());
        body(slowestCards());

        section(getString(R.string.parent_badges, deck.badges.size()));
        body(badgeList(deck));

        section(getString(R.string.parent_tables));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        for (int t = 1; t <= 12; t++) {
            final int table = t;
            CheckBox cb = new CheckBox(this);
            cb.setText(getString(R.string.table_short, t));
            cb.setTextSize(20);
            cb.setChecked(settings.tables.contains(t));
            cb.setOnCheckedChangeListener((v, on) -> {
                if (on) {
                    if (settings.tables.contains(table)) return;
                    TreeSet<Integer> next = new TreeSet<>(settings.tables);
                    next.add(table);
                    settings.tables = next;
                    AppLog.log(this, "parent: " + table + "x table on");
                    return;
                }
                if (!settings.tables.contains(table)) return; // set back by the dialog below
                // A tap while scrolling can untick a box without anyone noticing: tick it again
                // and only switch the table off once confirmed.
                v.setChecked(true);
                if (settings.tables.size() == 1) {
                    toast(getString(R.string.table_keep_one));
                    return;
                }
                LayoutAudit.track(new AlertDialog.Builder(this)
                        .setTitle(getString(R.string.table_stop_title, table))
                        .setMessage(RiddleCardView.keepSumsTogether(getString(R.string.table_stop_message, table)))
                        .setPositiveButton(R.string.table_stop, (d, w) -> {
                            TreeSet<Integer> next = new TreeSet<>(settings.tables);
                            next.remove(table);
                            settings.tables = next;
                            AppLog.log(this, "parent: " + table + "x table off");
                            v.setChecked(false);
                        })
                        .setNegativeButton(R.string.table_keep, null)
                        .show());
            });
            grid.addView(cb);
        }
        list.addView(grid);
        row(stepper(getString(R.string.multiply_up_to), settings.maxFactor, 10, 12, 2, v -> settings.maxFactor = v));

        section(getString(R.string.parent_division));
        divisionChoice();

        section(getString(R.string.parent_wake_times));
        weekPlans();

        section(getString(R.string.parent_sessions));
        row(stepper(getString(R.string.cards_per_session), settings.sessionSize, 1, 20, 1, v -> settings.sessionSize = v));
        row(stepper(getString(R.string.new_per_day), settings.newPerDay, 0, 20, 1, v -> settings.newPerDay = v));
        row(stepper(getString(R.string.beeps_if_no_answer), settings.beepRepeats, 1, 10, 1, v -> settings.beepRepeats = v));

        section(getString(R.string.parent_sound_screen));
        body(getString(R.string.beep_volume));
        row(slider(settings.volumePercent, 0, 100, v -> settings.volumePercent = v));
        row(small(getString(R.string.test_beep), v -> Chime.wake(this)));
        body(getString(R.string.brightness));
        row(slider(settings.brightness, 10, 255, v -> {
            settings.brightness = v;
            Kiosk.applyDisplaySettings(this, settings);
        }));

        section(getString(R.string.parent_language));
        languages();

        section(getString(R.string.parent_tools));
        row(button(getString(R.string.test_wake), Ui.ORANGE, v -> {
            store.saveSettings();
            Alarms.scheduleTest(this, 60, true);
            toast(getString(R.string.test_wake_toast));
            finish();
        }));
        row(button(getString(R.string.change_pin), Ui.BLUE, v -> changePin()));
        row(button(getString(R.string.reset_button), Ui.SOFT_INK, v -> LayoutAudit.track(new AlertDialog.Builder(this)
                .setTitle(R.string.reset_title)
                .setMessage(R.string.reset_message)
                .setPositiveButton(R.string.reset, (d, w) -> {
                    store.resetProgress();
                    build();
                })
                .setNegativeButton(R.string.cancel, null)
                .show())));
        if (store.inMaintenance(now)) {
            row(button(getString(R.string.resume_kiosk), Ui.GREEN, v -> {
                Maintenance.end(this);
                finish();
            }));
        } else {
            row(button(getString(R.string.exit_kiosk), Ui.SOFT_INK, v -> exitKiosk()));
        }
        row(button(getString(R.string.done), Ui.GREEN, v -> finish()));
    }

    private String badgeList(Deck deck) {
        if (deck.badges.isEmpty()) return getString(R.string.badges_none);
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM", Lang.locale(this));
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Long> e : deck.badges.entrySet()) {
            app.timestables.core.Badges.Badge b = app.timestables.core.Badges.byId(e.getKey());
            if (b == null) continue;
            sb.append(b.emoji).append(' ').append(BadgeText.title(this, b)).append(" — ").append(BadgeText.description(this, b)).append(" (")
                    .append(fmt.format(java.time.Instant.ofEpochMilli(e.getValue()).atZone(java.time.ZoneId.systemDefault())))
                    .append(")\n");
        }
        return sb.toString().trim();
    }

    /** Slowest to recall on average: right but not yet automatic. */
    private String slowestCards() {
        List<app.timestables.core.Card> timed = new ArrayList<>();
        for (app.timestables.core.Card c : store.sessionCards()) if (c.revealMsAvg > 0) timed.add(c);
        if (timed.isEmpty()) return "";
        Collections.sort(timed, (a, b) -> Long.compare(b.revealMsAvg, a.revealMsAvg));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(6, timed.size()); i++) {
            app.timestables.core.Card c = timed.get(i);
            sb.append(i == 0 ? "" : ", ").append(c.label(getString(R.string.div_sign), getString(R.string.remainder_word))).append(" (")
                    .append(String.format(Lang.locale(this), getString(R.string.seconds), c.revealMsAvg / 1000.0)).append(")");
        }
        return getString(R.string.cards_slowest, sb);
    }

    private String hardestCards() {
        List<app.timestables.core.Card> seen = new ArrayList<>();
        for (app.timestables.core.Card c : store.sessionCards()) if (c.lapses > 0 || c.tricky) seen.add(c);
        if (seen.isEmpty()) return getString(R.string.cards_no_forgotten);
        Collections.sort(seen, (a, b) -> a.lapses != b.lapses
                ? Integer.compare(b.lapses, a.lapses) : Double.compare(a.ease, b.ease));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(6, seen.size()); i++) {
            app.timestables.core.Card c = seen.get(i);
            sb.append(i == 0 ? "" : ", ").append(c.label(getString(R.string.div_sign), getString(R.string.remainder_word)))
                    .append(c.tricky ? " 💪" : "");
        }
        return getString(R.string.cards_trickiest, sb);
    }

    private void exitKiosk() {
        store.saveSettings();
        AppLog.log(this, "parent: exit kiosk for maintenance");
        Maintenance.start(this);
        // A lock screen hidden behind the kiosk would otherwise appear over Settings.
        getSystemService(android.app.KeyguardManager.class).requestDismissKeyguard(this, null);
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            toast(getString(R.string.settings_unavailable, e.getMessage()));
        }
        finish();
    }

    private void changePin() {
        PinPad.choose(this, getString(R.string.pin_new), pin -> {
            store.setPinHash(PinHasher.hash(pin));
            AppLog.log(this, "parent PIN changed");
            toast(getString(R.string.pin_changed));
        });
    }

    // ---------------------------------------------------------------- division

    /** Off, division facts, or facts and remainders; the one in use highlighted. */
    private void divisionChoice() {
        LinearLayout r = hbox();
        String[] modes = {app.timestables.core.Division.OFF, app.timestables.core.Division.FACTS,
            app.timestables.core.Division.REMAINDERS};
        int[] names = {R.string.division_off, R.string.division_facts, R.string.division_remainders};
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            boolean on = mode.equals(settings.division);
            Button b = Ui.button(this, getString(names[i]), on ? Ui.BOOK_PURPLE : Ui.FAINT, 16);
            if (!on) b.setTextColor(Ui.INK);
            b.setOnClickListener(v -> {
                if (mode.equals(settings.division)) return;
                settings.division = mode;
                AppLog.log(this, "parent: division " + mode);
                build();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
            if (i > 0) p.setMarginStart(Ui.dp(this, 6));
            r.addView(b, p);
        }
        row(r);
        TextView note = Ui.text(this, 14, Ui.SOFT_INK, false);
        note.setGravity(Gravity.START);
        note.setText(R.string.division_note);
        row(note);
    }

    /** "Division: 12 of 121 facts met, 3 mastered · remainders: 2, 5, 10" (the divisors started). */
    private String divisionStats() {
        int total = 0, met = 0, mastered = 0;
        TreeSet<Integer> remainders = new TreeSet<>();
        for (app.timestables.core.Card c : store.sessionCards()) {
            if (c.kind == app.timestables.core.Card.Kind.DIVIDE) {
                total++;
                if (c.state != app.timestables.core.Card.State.NEW) met++;
                if (c.isMastered()) mastered++;
            } else if (c.kind == app.timestables.core.Card.Kind.REMAINDER && c.state != app.timestables.core.Card.State.NEW) {
                remainders.add(c.b);
            }
        }
        String started = remainders.toString().replaceAll("[\\[\\]]", "");
        return getString(R.string.stats_division, met, total, mastered,
                remainders.isEmpty() ? getString(R.string.stats_remainders_none) : started);
    }

    // ---------------------------------------------------------------- language

    /**
     * One button per language, the one in use highlighted. Switching saves straight away and redraws
     * parent mode in the new language; the kiosk follows when parent mode closes.
     */
    private void languages() {
        LinearLayout r = hbox();
        String current = Lang.code(this);
        for (int i = 0; i < Lang.SUPPORTED.size(); i++) {
            String code = Lang.SUPPORTED.get(i);
            boolean on = code.equals(current);
            Button b = Ui.button(this, Lang.NAMES.get(i), on ? Ui.BOOK_PURPLE : Ui.FAINT, 16);
            if (!on) b.setTextColor(Ui.INK);
            b.setOnClickListener(v -> {
                if (code.equals(Lang.code(this))) return;
                settings.language = code;
                store.saveSettings();
                AppLog.log(this, "parent: language " + code);
                recreate();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
            if (i > 0) p.setMarginStart(Ui.dp(this, 8));
            r.addView(b, p);
        }
        row(r);
    }

    // ---------------------------------------------------------------- week plans

    private String weekName(String which) {
        return getString(Settings.HOLIDAY.equals(which) ? R.string.holiday_weeks : R.string.school_weeks);
    }

    /**
     * Two tabs (school weeks, holiday weeks; ✓ marks the one in use), then the shown plan's times
     * day by day, and its quiet hours. Each day can copy the day before, all of it or one time.
     */
    private void weekPlans() {
        LinearLayout tabs = hbox();
        for (String which : new String[] {Settings.SCHOOL, Settings.HOLIDAY}) {
            boolean shown = which.equals(editing);
            Button b = Ui.button(this, (which.equals(settings.week) ? "✓ " : "") + weekName(which),
                    shown ? Ui.BOOK_PURPLE : Ui.FAINT, 16);
            if (!shown) b.setTextColor(Ui.INK);
            b.setOnClickListener(v -> {
                editing = which;
                build();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
            if (which.equals(Settings.SCHOOL)) p.setMarginEnd(Ui.dp(this, 8));
            tabs.addView(b, p);
        }
        row(tabs);

        LinearLayout use = hbox();
        TextView inUse = Ui.text(this, 16, Ui.SOFT_INK, false);
        inUse.setGravity(Gravity.START);
        use.addView(inUse, new LinearLayout.LayoutParams(0, -2, 1f));
        if (editing.equals(settings.week)) {
            inUse.setText(R.string.plan_in_use);
        } else {
            inUse.setText(R.string.plan_not_in_use);
            use.addView(small(getString(R.string.plan_use_now), v -> {
                settings.week = editing;
                AppLog.log(this, "parent: " + editing + " weeks in use");
                build();
            }));
        }
        row(use);

        WeekPlan plan = settings.plan(editing);
        for (DayOfWeek d : DayOfWeek.values()) dayTimes(plan, d);

        TextView qt = Ui.text(this, 18, Ui.INK, true);
        qt.setGravity(Gravity.START);
        qt.setText(R.string.quiet_hours);
        qt.setPadding(0, Ui.dp(this, 14), 0, 0);
        list.addView(qt);
        body(getString(R.string.quiet_hours_note));
        LinearLayout q = hbox();
        q.addView(small(getString(R.string.quiet_from, plan.quietStart), v -> pickTime(plan.quietStart, p -> {
            plan.quietStart = p;
            build();
        })));
        q.addView(small(getString(R.string.quiet_to, plan.quietEnd), v -> pickTime(plan.quietEnd, p -> {
            plan.quietEnd = p;
            build();
        })));
        row(q);
    }

    /** "Monday" ("Maandag" in Dutch, where day names are lower case) or "Mon" ("ma"). */
    private String dayName(DayOfWeek d, java.time.format.TextStyle style) {
        java.util.Locale locale = Lang.locale(this);
        String n = d.getDisplayName(style, locale);
        return style == java.time.format.TextStyle.FULL ? n.substring(0, 1).toUpperCase(locale) + n.substring(1) : n;
    }

    /** One day: its name, "copy the day before", and its times as buttons (tap to change or remove). */
    private void dayTimes(WeekPlan plan, DayOfWeek d) {
        String name = dayName(d, java.time.format.TextStyle.FULL);
        String before = dayName(d.minus(1), java.time.format.TextStyle.SHORT);
        boolean first = d == DayOfWeek.MONDAY;

        LinearLayout head = hbox();
        TextView label = Ui.text(this, 18, Ui.INK, true);
        label.setGravity(Gravity.START);
        label.setText(name);
        head.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        if (!first && plan.sameAsPreviousDay(d)) {
            TextView same = Ui.text(this, 15, Ui.SOFT_INK, false);
            same.setText(getString(R.string.same_as, before));
            head.addView(same);
        } else if (!first) {
            head.addView(small(getString(R.string.copy_day, before), v -> {
                plan.copyPreviousDay(d);
                build();
            }));
        }
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        hp.topMargin = Ui.dp(this, 10);
        list.addView(head, hp);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        List<LocalTime> times = plan.on(d);
        for (LocalTime t : times) {
            boolean quiet = plan.isQuiet(t);
            Button b = Ui.button(this, t.toString(), quiet ? Ui.FAINT : Ui.BLUE, 16);
            if (quiet) {
                // Inside quiet hours: kept, but it won't ring.
                b.setTextColor(Ui.SOFT_INK);
                b.setPaintFlags(b.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            }
            b.setOnClickListener(v -> LayoutAudit.track(new AlertDialog.Builder(this)
                    .setTitle(getString(quiet ? R.string.time_title_quiet : R.string.time_title, name, t))
                    .setItems(new String[] {getString(R.string.time_change), getString(R.string.time_remove)}, (dlg, which) -> {
                        if (which == 0) {
                            pickTime(t, picked -> {
                                plan.remove(d, t);
                                plan.add(d, picked);
                                build();
                            });
                        } else {
                            plan.remove(d, t);
                            build();
                        }
                    })
                    .show()));
            grid.addView(b, cell());
        }
        if (times.size() < WeekPlan.MAX_PER_DAY) {
            Button add = Ui.button(this, "+", Ui.GREEN, 20);
            add.setOnClickListener(v -> addTime(plan, d, name, first));
            grid.addView(add, cell());
        }
        list.addView(grid, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Offers the day before's times that this day doesn't have yet, or any other time. */
    private void addTime(WeekPlan plan, DayOfWeek d, String name, boolean first) {
        List<LocalTime> offer = new ArrayList<>();
        if (!first) for (LocalTime t : plan.on(d.minus(1))) if (!plan.on(d).contains(t)) offer.add(t);
        TimeCallback add = picked -> {
            plan.add(d, picked);
            build();
        };
        List<LocalTime> today = plan.on(d);
        LocalTime suggest = today.isEmpty() ? LocalTime.of(17, 0) : today.get(today.size() - 1).plusHours(1);
        if (offer.isEmpty()) {
            pickTime(suggest, add);
            return;
        }
        String[] items = new String[offer.size() + 1];
        String from = dayName(d.minus(1), java.time.format.TextStyle.FULL);
        for (int i = 0; i < offer.size(); i++) items[i] = getString(R.string.time_as_on, offer.get(i), from);
        items[offer.size()] = getString(R.string.time_other);
        LayoutAudit.track(new AlertDialog.Builder(this)
                .setTitle(getString(R.string.time_add_title, name))
                .setItems(items, (dlg, which) -> {
                    if (which < offer.size()) add.onTime(offer.get(which));
                    else pickTime(suggest, add);
                })
                .show());
    }

    private GridLayout.LayoutParams cell() {
        GridLayout.LayoutParams p = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f));
        p.width = 0;
        p.height = Ui.dp(this, 44);
        int m = Ui.dp(this, 3);
        p.setMargins(m, m, m, m);
        return p;
    }

    private interface TimeCallback { void onTime(LocalTime t); }

    private interface IntCallback { void onValue(int v); }

    private void pickTime(LocalTime initial, TimeCallback cb) {
        TimePickerDialog picker = new TimePickerDialog(this, (v, h, m) -> cb.onTime(LocalTime.of(h, m)),
                initial.getHour(), initial.getMinute(), true);
        picker.show();
        LayoutAudit.track(picker);
    }

    // ---------------------------------------------------------------- view helpers

    private void title(String s) {
        TextView t = Ui.text(this, 28, Ui.INK, true);
        t.setText(s);
        list.addView(t);
    }

    private void section(String s) {
        TextView t = Ui.text(this, 20, Ui.ORANGE, true);
        t.setGravity(Gravity.START);
        t.setText(s);
        t.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 4));
        list.addView(t);
    }

    private void body(String s) {
        TextView t = Ui.text(this, 16, Ui.INK, false);
        t.setGravity(Gravity.START);
        t.setText(s);
        list.addView(t);
    }

    private void row(View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.dp(this, 6);
        list.addView(v, p);
    }

    private LinearLayout hbox() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private Button button(String label, int color, View.OnClickListener l) {
        Button b = Ui.button(this, label, color, 18);
        b.setMinHeight(Ui.dp(this, 56));
        b.setOnClickListener(l);
        return b;
    }

    private Button small(String label, View.OnClickListener l) {
        Button b = Ui.button(this, label, Ui.BLUE, 16);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, Ui.dp(this, 48));
        p.setMarginStart(Ui.dp(this, 6));
        b.setLayoutParams(p);
        b.setOnClickListener(l);
        return b;
    }

    private View stepper(String label, int value, int min, int max, int step, IntCallback cb) {
        LinearLayout r = hbox();
        TextView name = Ui.text(this, 18, Ui.INK, false);
        name.setGravity(Gravity.START);
        name.setText(label);
        r.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        final int[] current = {value};
        final TextView shown = Ui.text(this, 22, Ui.INK, true);
        shown.setTypeface(Typeface.DEFAULT_BOLD);
        shown.setText(String.valueOf(value));
        Button minus = small("−", v -> {
            current[0] = Math.max(min, current[0] - step);
            shown.setText(String.valueOf(current[0]));
            cb.onValue(current[0]);
        });
        Button plus = small("+", v -> {
            current[0] = Math.min(max, current[0] + step);
            shown.setText(String.valueOf(current[0]));
            cb.onValue(current[0]);
        });
        // Narrow − and + leave the label room for long words ("Keersommen") without splitting them.
        for (Button b : new Button[] {minus, plus}) {
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.getLayoutParams().width = Ui.dp(this, 56);
        }
        r.addView(minus);
        r.addView(shown, new LinearLayout.LayoutParams(Ui.dp(this, 48), -2));
        r.addView(plus);
        return r;
    }

    private SeekBar slider(int value, int min, int max, IntCallback cb) {
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setMinimumHeight(Ui.dp(this, 40));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) cb.onValue(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        return bar;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
