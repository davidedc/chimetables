package app.timestables.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * One short session: up to {@code size} cards. Cards she is still learning come first (missed ones,
 * and new ones waiting for their second go), then due reviews, oldest first, then new cards: at most
 * {@link #MAX_NEW} a session, none while {@link #LEARNING_LIMIT} cards are still being learned, and
 * within the daily cap. With division on, new cards alternate between times and division (which
 * only start once their times fact is settled, {@link Division#ready}). Any places left go to
 * practice cards ({@link #isPractice}). Cards of one fact family (7x8, 8x7, 56 ÷ 8, 56 ÷ 7) are
 * never in the same session, so one isn't answered from the other in short-term memory (Anki's
 * "bury siblings").
 * A new division card is shown worked out first ({@link #needsIntro}); after that it can be Good at
 * best. A remainder card has a new sum every time it comes up ({@link #question}).
 *
 * A card rated Again comes back {@link #RELEARN_GAP} cards later, at most {@link #MAX_SHOWS} times,
 * after which it simply stays due for the next session. A card missed earlier the same day, in this
 * session or an earlier one, can be Good at best: right after seeing the answer isn't "easy".
 * Practice cards, and every card of a bonus round ({@link #bonus}), are practice only: answers don't
 * touch the schedule or the deck.
 */
public final class Session {
    static final int RELEARN_GAP = 2;
    static final int MAX_SHOWS = 3;
    /** Sessions with fewer cards than this can't be "perfect". */
    static final int PERFECT_MIN_CARDS = 3;
    /** A bonus round picks at random from this many times its size of the least established cards. */
    static final int BONUS_POOL = 3;
    /** New cards in one session, so a round is never a pile of facts she has never seen. */
    static final int MAX_NEW = 2;
    /** No new cards while this many are still being learned: the hard ones settle first. */
    static final int LEARNING_LIMIT = 2;
    /**
     * A learning card due within this long counts as due, so a card waiting for its "later today"
     * go doesn't miss a call by a few minutes (Anki's "learn ahead limit").
     */
    static final long LEARN_AHEAD_MS = 30 * 60_000L;

    private final Deck deck;
    private final Srs srs;
    private final List<Card> queue;
    private final Map<String, Integer> shows = new HashMap<>();
    private final Map<String, Boolean> firstTry = new HashMap<>();
    private final int planned;
    private final boolean bonus;
    /** Ids of the practice cards filling the places nothing else needed. */
    private final Set<String> practice;
    /** What the session was made of, for the log. */
    private final String makeup;
    /** New division cards already shown worked out in this session. */
    private final Set<String> introduced = new HashSet<>();
    private Random random;
    private Question question;
    private int lastRemainderSum;
    private int finished;
    private int answers;
    private boolean comeback;
    /** What has already gone into the day's history, so a paused and resumed session counts once. */
    private boolean recorded;
    private int recordedAnswers;
    private int recordedCorrect;

    private Session(Deck deck, Srs srs, List<Card> picked, boolean bonus, Set<String> practice, String makeup) {
        this.deck = deck;
        this.srs = srs;
        this.queue = new ArrayList<>(picked);
        this.planned = picked.size();
        this.bonus = bonus;
        this.practice = practice;
        this.makeup = makeup;
    }

    public static Session plan(Deck deck, Srs srs, List<Card> active, int size, int newPerDay, long now) {
        return plan(deck, srs, active, size, newPerDay, now, null);
    }

    /**
     * The cards that need doing ({@link #pick}), then practice cards up to {@code size} if there is
     * room: cards she has met, least established first, drawn at random from a few times as many
     * ({@code random == null} keeps that order, for tests). Nothing to do means an empty session,
     * not a practice-only one: that is a bonus round.
     */
    public static Session plan(Deck deck, Srs srs, List<Card> active, int size, int newPerDay, long now,
                               Random random) {
        List<Card> picked = pick(deck, srs, active, size, newPerDay, now);
        Set<String> taken = new HashSet<>();
        for (Card c : picked) taken.add(c.family());
        int learning = 0, fresh = 0;
        for (Card c : picked) {
            if (c.state == Card.State.NEW) fresh++;
            else if (c.state != Card.State.REVIEW) learning++;
        }
        int due = picked.size() - learning - fresh;
        Set<String> practice = new HashSet<>();
        if (!picked.isEmpty() && picked.size() < size) {
            long today = srs.dayNumber(now);
            List<Card> candidates = new ArrayList<>();
            for (Card c : active) if (c.state == Card.State.REVIEW && !taken.contains(c.family())) candidates.add(c);
            // Cards she hasn't answered today first: no point practising one she just reviewed.
            Comparator<Card> order = Comparator.comparing((Card c) -> srs.dayNumber(c.lastSeenAt) == today);
            for (Card c : leastEstablished(candidates, order, size - picked.size(), taken, random)) {
                picked.add(c);
                practice.add(c.id());
            }
        }
        String makeup = learning + " learning, " + due + " due, " + fresh + " new, " + practice.size() + " practice";
        Session session = new Session(deck, srs, picked, false, practice, makeup);
        session.random = random;
        return session;
    }

    /**
     * A bonus round for when nothing is due: up to {@code size} cards she has already met, drawn at
     * random from the least established ones (tricky first, then shortest interval, then slowest
     * recall). {@code random == null} keeps that order (for tests).
     */
    public static Session bonus(Deck deck, Srs srs, List<Card> active, int size, Random random) {
        List<Card> seen = new ArrayList<>();
        for (Card c : active) if (c.state != Card.State.NEW) seen.add(c);
        List<Card> picked = leastEstablished(seen, (x, y) -> 0, size, new HashSet<>(), random);
        Session session = new Session(deck, srs, picked, true, new HashSet<>(), "bonus");
        session.random = random;
        return session;
    }

    /**
     * Up to {@code size} of {@code cards} for practice: sorted by {@code first}, then tricky first,
     * shortest interval, slowest recall; drawn at random from {@link #BONUS_POOL} times as many.
     * Skips cards whose family is in {@code taken} (fact families), and adds the ones it picks to it.
     */
    private static List<Card> leastEstablished(List<Card> cards, Comparator<Card> first, int size,
                                               Set<String> taken, Random random) {
        List<Card> sorted = new ArrayList<>();
        for (Card c : cards) if (!taken.contains(c.family())) sorted.add(c);
        Collections.sort(sorted, first
                .thenComparing((Card c) -> !c.tricky)
                .thenComparingInt(c -> c.intervalDays)
                .thenComparingLong(c -> -c.revealMsAvg));
        List<Card> pool = new ArrayList<>(sorted.subList(0, Math.min(sorted.size(), size * BONUS_POOL)));
        if (random != null) Collections.shuffle(pool, random);

        List<Card> picked = new ArrayList<>();
        for (Card c : pool) {
            if (picked.size() >= size) break;
            if (taken.contains(c.family())) continue;
            picked.add(c);
            taken.add(c.family());
        }
        return picked;
    }

    /** True once she has met at least one card, so a bonus round has something to ask. */
    public static boolean bonusAvailable(List<Card> active) {
        for (Card c : active) if (c.state != Card.State.NEW) return true;
        return false;
    }

    /** The cards that need doing now: learning, then due reviews, then new cards (see the class comment). */
    static List<Card> pick(Deck deck, Srs srs, List<Card> active, int size, int newPerDay, long now) {
        List<Card> learning = new ArrayList<>();
        List<Card> due = new ArrayList<>();
        List<Card> freshTimes = new ArrayList<>();
        List<Card> freshDivision = new ArrayList<>();
        int stillLearning = 0;
        for (Card c : active) {
            if (c.state == Card.State.NEW) {
                if (Division.ready(c, deck, active)) (c.kind == Card.Kind.TIMES ? freshTimes : freshDivision).add(c);
            } else if (c.state == Card.State.REVIEW) {
                if (c.isDue(now)) due.add(c);
            } else {
                stillLearning++;
                if (c.dueAt <= now + LEARN_AHEAD_MS) learning.add(c);
            }
        }
        Collections.sort(learning, Comparator.comparingLong((Card c) -> c.dueAt));
        Collections.sort(due, Comparator.comparingLong((Card c) -> c.dueAt));
        List<Card> needed = new ArrayList<>(learning);
        needed.addAll(due);

        List<Card> picked = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        for (Card c : needed) {
            if (picked.size() >= size) break;
            if (taken.contains(c.family())) continue;
            picked.add(c);
            taken.add(c.family());
        }
        int newSlots = stillLearning >= LEARNING_LIMIT ? 0 : Math.min(Math.min(size - picked.size(), MAX_NEW),
                deck.newAllowedToday(srs.dayNumber(now), newPerDay));
        // Times first, then division, taking turns, so neither waits for the other to run out.
        int t = 0, d = 0;
        boolean timesTurn = true;
        while (newSlots > 0 && (t < freshTimes.size() || d < freshDivision.size())) {
            boolean fromTimes = timesTurn ? t < freshTimes.size() : d >= freshDivision.size();
            Card c = fromTimes ? freshTimes.get(t++) : freshDivision.get(d++);
            if (taken.contains(c.family())) continue;
            picked.add(c);
            taken.add(c.family());
            newSlots--;
            timesTurn = !fromTimes;
        }
        return picked;
    }

    /** True when nothing is due and no new card may be introduced, i.e. no point waking up. */
    public static boolean nothingToDo(Deck deck, Srs srs, List<Card> active, int newPerDay, long now) {
        return pick(deck, srs, active, 1, newPerDay, now).isEmpty();
    }

    public boolean isBonus() {
        return bonus;
    }

    /** True for a card that is only practice: in a bonus round, or filling a place in a session. */
    public boolean isPractice(Card card) {
        return bonus || practice.contains(card.id());
    }

    /** E.g. "1 learning, 3 due, 2 new, 2 practice", or "bonus". */
    public String makeup() {
        return makeup;
    }

    public boolean isEmpty() {
        return planned == 0;
    }

    public boolean isDone() {
        return queue.isEmpty();
    }

    public Card current() {
        return queue.isEmpty() ? null : queue.get(0);
    }

    /**
     * What to ask for the current card: its fact, or for a remainder card a sum of its own, new each
     * time the card comes up (and not the one just had or shown).
     */
    public Question question() {
        Card card = current();
        if (card == null) return null;
        if (question == null || question.card != card) question = make(card);
        return question;
    }

    private Question make(Card card) {
        if (card.kind != Card.Kind.REMAINDER) return Question.of(card);
        Question q = Division.remainderQuestion(card, deck, random, lastRemainderSum);
        lastRemainderSum = q.left;
        return q;
    }

    /**
     * True for a new division card not yet shown worked out in this session: the screen shows it
     * (7 × 8 = 56 turning into 56 ÷ 8 = 7, or a remainder sum with its groups) before asking.
     * Asking it right after can't be "easy", so it is Good at best.
     */
    public boolean needsIntro(Card card) {
        return card.kind != Card.Kind.TIMES && card.state == Card.State.NEW && !isPractice(card)
                && !introduced.contains(card.id());
    }

    /** The worked example for {@link #needsIntro}: for a remainder card, a sum other than the one asked next. */
    public Question intro(Card card) {
        introduced.add(card.id());
        if (card.kind != Card.Kind.REMAINDER) return Question.of(card);
        Question example = Division.remainderQuestion(card, deck, random, -1);
        // A small example (2 to 6 groups) with something left over, so it shows what a remainder is.
        for (int i = 0; i < 40 && (example.remainder == 0 || example.value < 2 || example.value > 6); i++) {
            example = Division.remainderQuestion(card, deck, random, example.left);
        }
        lastRemainderSum = example.left;
        question = null;
        return example;
    }

    public int planned() {
        return planned;
    }

    /** Cards completed so far (for the progress stars). */
    public int finished() {
        return finished;
    }

    public int answers() {
        return answers;
    }

    /** Cards answered Good/Easy the first time they came up in this session. */
    public int firstTryCorrect() {
        int n = 0;
        for (boolean ok : firstTry.values()) if (ok) n++;
        return n;
    }

    public int firstTryCount() {
        return firstTry.size();
    }

    public boolean perfect() {
        return planned >= PERFECT_MIN_CARDS && isDone() && firstTryCorrect() == planned;
    }

    /** True once (part of) this session has been added to the day's history. */
    public boolean recorded() {
        return recorded;
    }

    /** Answers not yet added to the day's history. */
    public int unrecordedAnswers() {
        return answers - recordedAnswers;
    }

    /** Right-first-time cards not yet added to the day's history. */
    public int unrecordedCorrect() {
        return firstTryCorrect() - recordedCorrect;
    }

    public void markRecorded() {
        recorded = true;
        recordedAnswers = answers;
        recordedCorrect = firstTryCorrect();
    }

    /** True if a tricky card stopped being tricky during this session. */
    public boolean comeback() {
        return comeback;
    }

    public Rating answer(Rating rating, long now) {
        return answer(rating, now, -1);
    }

    /** Records an answer for the current card; returns the rating actually applied. */
    public Rating answer(Rating rating, long now, long revealMs) {
        Card card = queue.remove(0);
        boolean practiceOnly = isPractice(card);
        if (!practiceOnly && card.state == Card.State.NEW) deck.countNewCard(srs.dayNumber(now));
        Integer prev = shows.get(card.id());
        int count = (prev == null ? 0 : prev) + 1;
        shows.put(card.id(), count);
        Boolean first = firstTry.get(card.id());
        if (first == null) firstTry.put(card.id(), rating != Rating.AGAIN);
        // Missed earlier in this session or earlier today, or just shown worked out: getting it right
        // now is good, but not "easy".
        if (rating == Rating.EASY && (Boolean.FALSE.equals(first) || srs.missedToday(card, now)
                || introduced.contains(card.id()))) {
            rating = Rating.GOOD;
        }
        answers++;
        question = null; // a remainder card coming back gets a new sum

        boolean again;
        if (practiceOnly) {
            again = rating == Rating.AGAIN; // the card and its schedule stay as they were
        } else {
            deck.recordAnswer(rating, card.asTimesMs(revealMs));
            boolean wasTricky = card.tricky;
            again = srs.answer(card, rating, now, revealMs);
            if (wasTricky && !card.tricky) comeback = true;
        }
        if (again && count < MAX_SHOWS) {
            queue.add(Math.min(RELEARN_GAP, queue.size()), card);
        } else {
            finished++;
        }
        return rating;
    }
}
