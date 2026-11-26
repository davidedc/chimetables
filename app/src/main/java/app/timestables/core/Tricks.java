package app.timestables.core;

/** Quick ways to work a fact out, shown after a wrong answer instead of only the answer. */
public final class Tricks {
    private Tricks() {}

    /**
     * "9 × 6 = 60 − 6 = 54" for a 9× fact either way round (ten times the other number, take it
     * away once), or null. Not for 9 × 1 or 9 × 10, which need no trick.
     */
    public static String nines(int a, int b) {
        int other = a == 9 ? b : b == 9 ? a : 0;
        if (other < 2 || other == 10) return null;
        return a + " × " + b + " = " + 10 * other + " − " + other + " = " + a * b;
    }

    /**
     * A quick way to divide {@code n} by {@code d}, as numbers only (the words that go with it are
     * per language): ÷2 "56 → 28" (half), ÷4 "72 → 36 → 18" (half of half), ÷8 halving three
     * times, ÷5 "45 → 90 → 9" (double, then ÷10), ÷6 "54 → 27 → 9" (half, then ÷3), ÷10 "70 → 7",
     * ÷9 "63 → 6 + 1 = 7" (one more than the tens digit, up to 90), ÷11 "77 → 7" (the repeated
     * digit, up to 99). Null for the others (3, 7, 12): those use the times fact itself.
     */
    public static String divide(int n, int d) {
        switch (d) {
            case 2: return n + " → " + n / 2;
            case 4: return n + " → " + n / 2 + " → " + n / 4;
            case 8: return n + " → " + n / 2 + " → " + n / 4 + " → " + n / 8;
            case 5: return n + " → " + 2 * n + " → " + n / 5;
            case 6: return n + " → " + n / 2 + " → " + n / 6;
            case 10: return n + " → " + n / 10;
            case 9: return n >= 18 && n <= 90 ? n + " → " + (n / 10) + " + 1 = " + n / 9 : null;
            case 11: return n >= 22 && n <= 99 ? n + " → " + n / 11 : null;
            default: return null;
        }
    }
}
