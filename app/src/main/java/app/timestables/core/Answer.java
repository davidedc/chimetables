package app.timestables.core;

/**
 * Typed-answer checking and automatic grading (the child no longer rates herself).
 *
 * <ul>
 *   <li>The right number is accepted the moment it is typed.</li>
 *   <li>A wrong number is marked wrong once it has as many digits as the answer (or on ✓), so
 *       she can't keep trying numbers until one is accepted. A remainder answer ("6r3") is checked
 *       part by part the same way: the groups, then what is left over after "r".</li>
 *   <li>Grade from recall speed, measured to the <em>first</em> key press so typing speed doesn't
 *       count: right within 3 s = Easy, right later = Good (which {@link Srs#grade} turns into Hard
 *       after 10 s), wrong = Again. Division may take longer ({@link Card.Kind}).</li>
 * </ul>
 */
public final class Answer {
    public enum Check { INCOMPLETE, CORRECT, WRONG }

    public static final long QUICK_MS = 3000;

    private Answer() {}

    public static Check check(String typed, int answer, boolean submitted) {
        return check(typed, String.valueOf(answer), submitted);
    }

    public static Check check(String typed, Question q, boolean submitted) {
        if (typed != null && q.accepts(typed)) return Check.CORRECT;
        return check(typed, q.answer(), submitted);
    }

    static Check check(String typed, String target, boolean submitted) {
        if (typed == null || typed.isEmpty()) return Check.INCOMPLETE;
        if (typed.equals(target)) return Check.CORRECT;
        if (submitted) return Check.WRONG;
        String[] t = parts(typed), a = parts(target);
        if (!t[0].equals(a[0]) && t[0].length() >= a[0].length()) return Check.WRONG;
        if (t[1] != null && !t[1].isEmpty()) {
            String want = a[1] == null ? "0" : a[1];
            if (!t[1].equals(want) && t[1].length() >= want.length()) return Check.WRONG;
        }
        return Check.INCOMPLETE;
    }

    /** "6r3" -> {"6", "3"}; "56" -> {"56", null}. */
    private static String[] parts(String s) {
        int at = s.indexOf('r');
        return at < 0 ? new String[] {s, null} : new String[] {s.substring(0, at), s.substring(at + 1)};
    }

    /** Most characters worth typing for {@code q}: the answer and a little more. */
    public static int maxLength(Question q) {
        return Math.max(3, q.answer().length() + 2);
    }

    public static Rating rate(boolean correct, long firstKeyMs) {
        if (!correct) return Rating.AGAIN;
        return firstKeyMs > 0 && firstKeyMs <= QUICK_MS ? Rating.EASY : Rating.GOOD;
    }

    /** As {@link #rate(boolean, long)}, allowing division its extra time. */
    public static Rating rate(boolean correct, long firstKeyMs, Card card) {
        return rate(correct, card.asTimesMs(firstKeyMs));
    }
}
