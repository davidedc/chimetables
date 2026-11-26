package app.timestables.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Division, built on the times tables she knows (see docs/learning-design.md#division):
 * <ul>
 *   <li>A division fact (56 ÷ 8) is only introduced once its times fact is settled: 7 × 8 or 8 × 7
 *       known for {@link #SETTLED_DAYS} days or more, and neither still being learned or tricky.
 *       Division needs its own practice (knowing 7 × 8 helps 56 ÷ 8 only partly), but leans on it.</li>
 *   <li>Remainders for a divisor start once its division facts are settled: all met, none being
 *       learned, two thirds known for a week. A remainder card is a skill, not a fact: each time it
 *       comes up it has a new sum, made from times facts she knows.</li>
 * </ul>
 */
public final class Division {
    /** Settings.division: nothing, division facts, or division facts and remainders. */
    public static final String OFF = "off";
    public static final String FACTS = "facts";
    public static final String REMAINDERS = "remainders";

    static final int SETTLED_DAYS = 7;

    private Division() {}

    /** Whether a NEW card may be introduced now (times cards always may). */
    public static boolean ready(Card c, Deck deck, List<Card> active) {
        switch (c.kind) {
            case DIVIDE: {
                Card x = deck.cards.get(Card.id(c.a, c.b));
                Card y = deck.cards.get(Card.id(c.b, c.a));
                return (settled(x) || settled(y)) && !shaky(x) && !shaky(y);
            }
            case REMAINDER: {
                int n = 0, settled = 0;
                for (Card d : active) {
                    if (d.kind != Card.Kind.DIVIDE || d.b != c.b) continue;
                    if (d.state == Card.State.NEW || shaky(d)) return false;
                    n++;
                    if (settled(d)) settled++;
                }
                return n > 0 && settled * 3 >= n * 2;
            }
            default:
                return true;
        }
    }

    static boolean settled(Card c) {
        return c != null && c.state == Card.State.REVIEW && c.intervalDays >= SETTLED_DAYS && !c.tricky;
    }

    private static boolean shaky(Card c) {
        return c != null && (c.tricky || c.state == Card.State.LEARNING || c.state == Card.State.RELEARNING);
    }

    /**
     * A sum for a remainder card: {@code q × divisor + r}, with q from the times facts she knows
     * (1 to 12, or 2 to 10 if she knows none) and r anything from 0 to divisor − 1, so sometimes
     * nothing is left over. Not {@code avoid} (the sum she has just had). {@code random == null}
     * picks the first known q and the largest remainder (for tests).
     */
    public static Question remainderQuestion(Card card, Deck deck, Random random, int avoid) {
        int d = card.b;
        List<Integer> known = new ArrayList<>();
        for (int q = 1; q <= 12; q++) {
            Card x = deck.cards.get(Card.id(q, d));
            Card y = deck.cards.get(Card.id(d, q));
            if (q == 1 || (x != null && x.state == Card.State.REVIEW) || (y != null && y.state == Card.State.REVIEW)) {
                known.add(q);
            }
        }
        if (known.size() < 3) {
            known.clear();
            for (int q = 2; q <= 10; q++) known.add(q);
        }
        if (random == null) {
            int q = known.get(known.size() > 1 ? 1 : 0);
            int r = q * d + d - 1 == avoid ? d - 2 : d - 1;
            return new Question(card, q * d + r, d, q, r);
        }
        for (int tries = 0; ; tries++) {
            int q = known.get(random.nextInt(known.size()));
            int r = random.nextInt(d);
            if (q * d + r != avoid || tries > 20) return new Question(card, q * d + r, d, q, r);
        }
    }

    /** What went wrong in a remainder answer, for the feedback line. */
    public enum Slip {
        /** "5 r 10" for 45 ÷ 7: more left over than the divisor. */
        TOO_MUCH_LEFT,
        /** "7 r …": 7 × 7 is already more than 45. */
        TOO_MANY,
        /** "5 r 3": another 7 still fits. */
        TOO_FEW,
        /** "6": something is left over. */
        NO_REMAINDER,
        /** The right number of groups, the wrong remainder. */
        WRONG_REMAINDER
    }

    public static Slip slip(Question q, String typed) {
        int at = typed.indexOf('r');
        int groups = parse(at < 0 ? typed : typed.substring(0, at));
        int left = at < 0 ? -1 : parse(typed.substring(at + 1));
        if (left >= q.right) return Slip.TOO_MUCH_LEFT;
        if (groups * q.right > q.left) return Slip.TOO_MANY;
        if (groups < q.value) return Slip.TOO_FEW;
        if (left < 0 && q.remainder > 0) return Slip.NO_REMAINDER;
        return Slip.WRONG_REMAINDER;
    }

    private static int parse(String digits) {
        try {
            return digits.isEmpty() ? 0 : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
