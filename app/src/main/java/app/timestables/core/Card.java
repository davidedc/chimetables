package app.timestables.core;

/**
 * One flashcard plus its spaced-repetition state. Three kinds:
 * <ul>
 *   <li>{@link Kind#TIMES} "a × b" (id "7x8"); 7x8 and 8x7 are different cards.</li>
 *   <li>{@link Kind#DIVIDE} "a·b ÷ b = a" (id "56/8": a = 7 is the answer, b = 8 the divisor), one for
 *       each times card, so 56 ÷ 8 and 56 ÷ 7 are different cards.</li>
 *   <li>{@link Kind#REMAINDER} "dividing by b, with a remainder" (id "r7", a = 0): one card per divisor
 *       for the skill, with a new sum each time ({@link Division#remainderQuestion}).</li>
 * </ul>
 * A times fact's family (7x8, 8x7, 56/8, 56/7) shares {@link #family}: never two in one session.
 */
public final class Card {
    public enum State { NEW, LEARNING, REVIEW, RELEARNING }

    public enum Kind {
        TIMES(1.0), DIVIDE(1.5), REMAINDER(2.5);

        /**
         * How much longer than a times fact this kind may take and still count as quick (or not
         * slow): division is a step more, a remainder two.
         */
        final double time;

        Kind(double time) {
            this.time = time;
        }
    }

    public final Kind kind;
    public final int a;
    public final int b;

    public State state = State.NEW;
    public double ease = Srs.START_EASE;
    /** Current interval in days once the card is in REVIEW. */
    public int intervalDays;
    /** When the card is next due (epoch millis). Unused while NEW. */
    public long dueAt;
    /** Learning step: 0 = repeat within this session, 1 = repeat at a later session today. */
    public int step;
    /** Successful reviews since the card graduated or last lapsed. */
    public int reps;
    public int lapses;
    /** "Leech": forgotten {@link Srs#LEECH_LAPSES} times; reviewed more often until it sticks. */
    public boolean tricky;
    /** Total answers, and answers rated Good or Easy (for parent stats). */
    public int seen;
    public int correct;
    public long lastSeenAt;
    /** When it was last answered wrong (epoch millis, 0 = never). */
    public long missedAt;
    /** Moving average of question-to-reveal time in ms (0 = not measured yet). */
    public long revealMsAvg;

    public Card(int a, int b) {
        this(Kind.TIMES, a, b);
    }

    public Card(Kind kind, int a, int b) {
        this.kind = kind;
        this.a = a;
        this.b = b;
    }

    /** The answer of a times or division fact (a remainder card's answer depends on its sum). */
    public int answer() {
        return kind == Kind.TIMES ? a * b : a;
    }

    public String id() {
        switch (kind) {
            case DIVIDE: return divideId(a, b);
            case REMAINDER: return remainderId(b);
            default: return id(a, b);
        }
    }

    /** The times fact's family this card belongs to ("7x8" for 7x8, 8x7, 56/8 and 56/7); "r7" for a remainder card. */
    public String family() {
        return kind == Kind.REMAINDER ? id() : Math.min(a, b) + "x" + Math.max(a, b);
    }

    public static String id(int a, int b) {
        return a + "x" + b;
    }

    /** "56/8": 56 ÷ 8 = {@code quotient}. */
    public static String divideId(int quotient, int divisor) {
        return quotient * divisor + "/" + divisor;
    }

    public static String remainderId(int divisor) {
        return "r" + divisor;
    }

    /** For parents and logs: "7×8", "56÷8", "÷7 r". */
    public String label(String divide) {
        return label(divide, "r");
    }

    /** As {@link #label(String)}, with the language's word for a remainder (Dutch: ":7 rest"). */
    public String label(String divide, String remainder) {
        switch (kind) {
            case DIVIDE: return a * b + divide + b;
            case REMAINDER: return divide + b + " " + remainder;
            default: return a + "×" + b;
        }
    }

    /** {@code ms} as if it were a times fact: division may take longer and still be quick. */
    public long asTimesMs(long ms) {
        return ms <= 0 ? ms : Math.round(ms / kind.time);
    }

    public boolean isDue(long now) {
        return state != State.NEW && dueAt <= now;
    }

    public boolean isMastered() {
        return state == State.REVIEW && intervalDays >= Srs.MASTERED_DAYS;
    }

    @Override
    public String toString() {
        return id() + "[" + state + " ease=" + Math.round(ease * 100) / 100.0 + " ivl=" + intervalDays
                + " step=" + step + (tricky ? " tricky" : "") + "]";
    }
}
