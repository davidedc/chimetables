package app.timestables.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Achievement badges. Each is awarded once and remembered in {@link Deck#badges}. */
public final class Badges {
    /** A badge: its names and descriptions are string resources badge_<id> and badge_<id>_desc. */
    public static final class Badge {
        public final String id;
        public final String emoji;
        /** For a table badge ("7× master", "÷7 master"), the table; 0 for the fixed badges. */
        public final int table;
        /** A division badge: shown only with division on. */
        public final boolean division;

        Badge(String id, String emoji, int table, boolean division) {
            this.id = id;
            this.emoji = emoji;
            this.table = table;
            this.division = division;
        }

        Badge(String id, String emoji) {
            this(id, emoji, 0, false);
        }

        @Override
        public String toString() {
            return emoji + " " + id;
        }
    }

    static final int EARLY_HOUR = 9;
    static final int EARLY_DAYS = 5;
    static final int SPEEDY_RUN = 10;
    static final long SPEEDY_MS = 3000;

    /** Fixed badges, in display order. Table badges ("7x master") are generated per table. */
    public static final List<Badge> FIXED = Arrays.asList(
            new Badge("first_session", "🌱"),
            new Badge("streak_3", "🔥"),
            new Badge("streak_7", "📅"),
            new Badge("streak_14", "🚀"),
            new Badge("streak_30", "🏆"),
            new Badge("perfect_1", "🎯"),
            new Badge("perfect_10", "💎"),
            new Badge("early_bird", "🐦"),
            new Badge("full_house", "🏠"),
            new Badge("speedy", "⚡"),
            new Badge("comeback", "💪"),
            new Badge("first_division", "➗", 0, true),
            new Badge("first_remainder", "🍪", 0, true),
            new Badge("answers_100", "💯"),
            new Badge("answers_500", "🎖️"),
            new Badge("answers_1000", "👑"),
            new Badge("half_way", "🌓"),
            new Badge("champion", "🌕"));

    private Badges() {}

    public static Badge table(int t) {
        return new Badge("table_" + t, "🏅", t, false);
    }

    /** "÷7 master": every division fact with divisor 7 mastered. */
    public static Badge divisionTable(int t) {
        return new Badge("div_" + t, "🏅", t, true);
    }

    /** Looks up any badge by id, including table badges. */
    public static Badge byId(String id) {
        for (Badge b : FIXED) if (b.id.equals(id)) return b;
        if (id.startsWith("table_")) return table(Integer.parseInt(id.substring(6)));
        if (id.startsWith("div_")) return divisionTable(Integer.parseInt(id.substring(4)));
        return null;
    }

    /** The fixed badges there are to find with these settings (the division ones only with division on). */
    public static List<Badge> fixed(Settings settings) {
        List<Badge> out = new ArrayList<>();
        boolean division = !Division.OFF.equals(settings.division);
        boolean remainders = Division.REMAINDERS.equals(settings.division);
        for (Badge b : FIXED) {
            if (b.id.equals("first_remainder") ? remainders : !b.division || division) out.add(b);
        }
        return out;
    }

    /** Facts about the session that just ended, for the per-session badges. */
    public static final class SessionResult {
        public boolean perfect;
        public boolean comeback;
        public boolean morning;
    }

    /**
     * Awards any newly earned badges (recording them in the deck) and returns them.
     *
     * @param active     cards of the currently selected tables
     * @param wakesPerDay scheduled wake-ups outside quiet hours (for "full house")
     */
    public static List<Badge> evaluate(Deck deck, Collection<Card> active, Settings settings, int wakesPerDay,
                                       long today, SessionResult session, long now) {
        List<Badge> earned = new ArrayList<>();
        Map<String, Long> have = deck.badges;

        award(earned, have, "first_session", deck.totalSessions() >= 1, now);
        int streak = deck.streak(today);
        award(earned, have, "streak_3", streak >= 3, now);
        award(earned, have, "streak_7", streak >= 7, now);
        award(earned, have, "streak_14", streak >= 14, now);
        award(earned, have, "streak_30", streak >= 30, now);
        award(earned, have, "perfect_1", session != null && session.perfect, now);
        award(earned, have, "perfect_10", deck.totalPerfect() >= 10, now);
        award(earned, have, "early_bird", deck.morningDays() >= EARLY_DAYS, now);
        Deck.DayStats day = deck.days.get(today);
        award(earned, have, "full_house", wakesPerDay >= 3 && day != null && day.sessions >= wakesPerDay, now);
        award(earned, have, "speedy", deck.fastRunBest >= SPEEDY_RUN, now);
        award(earned, have, "comeback", session != null && session.comeback, now);

        int answers = 0, mastered = 0;
        for (Card c : deck.cards.values()) answers += c.seen;
        for (Card c : active) if (c.isMastered()) mastered++;
        award(earned, have, "answers_100", answers >= 100, now);
        award(earned, have, "answers_500", answers >= 500, now);
        award(earned, have, "answers_1000", answers >= 1000, now);
        award(earned, have, "half_way", !active.isEmpty() && mastered * 2 >= active.size(), now);
        award(earned, have, "champion", !active.isEmpty() && mastered == active.size(), now);

        for (int t : settings.tables) {
            boolean all = false;
            for (Card c : active) {
                if (c.a != t && c.b != t) continue;
                if (!c.isMastered()) {
                    all = false;
                    break;
                }
                all = true;
            }
            Badge b = table(t);
            if (all && !have.containsKey(b.id)) {
                have.put(b.id, now);
                earned.add(b);
            }
        }

        if (!Division.OFF.equals(settings.division)) {
            List<Card> division = new ArrayList<>();
            for (Card c : deck.activeWithDivision(settings.tables, settings.maxFactor, settings.division)) {
                if (c.kind != Card.Kind.TIMES) division.add(c);
            }
            boolean anyDivide = false, anyRemainder = false;
            for (Card c : division) {
                if (c.correct == 0) continue;
                if (c.kind == Card.Kind.DIVIDE) anyDivide = true;
                else anyRemainder = true;
            }
            award(earned, have, "first_division", anyDivide, now);
            award(earned, have, "first_remainder", anyRemainder, now);
            for (int t : settings.tables) {
                int n = 0;
                boolean all = true;
                for (Card c : division) {
                    if (c.kind != Card.Kind.DIVIDE || c.b != t) continue;
                    n++;
                    all &= c.isMastered();
                }
                Badge b = divisionTable(t);
                if (n > 0 && all && !have.containsKey(b.id)) {
                    have.put(b.id, now);
                    earned.add(b);
                }
            }
        }
        return earned;
    }

    private static void award(List<Badge> earned, Map<String, Long> have, String id, boolean condition, long now) {
        if (!condition || have.containsKey(id)) return;
        have.put(id, now);
        earned.add(byId(id));
    }
}
