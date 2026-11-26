package app.timestables.core;

import static app.timestables.core.SrsTest.LONDON;
import static app.timestables.core.SrsTest.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.Test;

public class DivisionTest {
    final Srs srs = new Srs(LONDON, null);
    final Settings settings = new Settings();
    final long now = at("2026-11-26T17:00");

    List<Card> all(Deck deck) {
        return deck.activeWithDivision(settings.tables, settings.maxFactor, settings.division);
    }

    /** Every times card known for {@code days} days. */
    static void knowTimes(Deck deck, List<Card> cards, int days) {
        for (Card c : cards) {
            if (c.kind != Card.Kind.TIMES) continue;
            c.state = Card.State.REVIEW;
            c.intervalDays = days;
            c.dueAt = Long.MAX_VALUE / 2;
        }
    }

    static Card card(Deck deck, String id) {
        return deck.cards.get(id);
    }

    // ---------------------------------------------------------------- cards

    @Test
    public void idsAndFamilies() {
        Card times = new Card(7, 8);
        Card divide = new Card(Card.Kind.DIVIDE, 7, 8);
        Card other = new Card(Card.Kind.DIVIDE, 8, 7);
        Card rem = new Card(Card.Kind.REMAINDER, 0, 7);
        assertEquals("7x8", times.id());
        assertEquals("56/8", divide.id());
        assertEquals(7, divide.answer());
        assertEquals("56/7", other.id());
        assertEquals("r7", rem.id());
        assertEquals("7x8", times.family());
        assertEquals("7x8", new Card(8, 7).family());
        assertEquals("7x8", divide.family());
        assertEquals("7x8", other.family());
        assertEquals("r7", rem.family());
        assertEquals("56÷8", divide.label("÷"));
        assertEquals(":7 r", rem.label(":"));
    }

    @Test
    public void divisionCardsComeTableByTableAfterTheirTimesCards() {
        settings.tables = new TreeSet<>(Arrays.asList(2, 10));
        settings.maxFactor = 10;
        List<String> ids = new ArrayList<>();
        for (Card c : all(new Deck())) ids.add(c.id());
        int times2 = ids.indexOf("2x3"), div2 = ids.indexOf("6/3"), rem2 = ids.indexOf("r2"), times10 = ids.indexOf("10x3");
        assertTrue(times2 < div2 && div2 < rem2 && rem2 < times10);
        assertTrue(ids.contains("30/10") && ids.contains("r10"));
        assertFalse(ids.contains("r3")); // only selected tables get a remainder card
    }

    @Test
    public void offMeansTimesOnlyAndFactsMeansNoRemainders() {
        settings.division = Division.OFF;
        for (Card c : all(new Deck())) assertEquals(Card.Kind.TIMES, c.kind);
        settings.division = Division.FACTS;
        for (Card c : all(new Deck())) assertNotEquals(Card.Kind.REMAINDER, c.kind);
    }

    // ---------------------------------------------------------------- when they start

    @Test
    public void aDivisionFactWaitsForItsTimesFactToSettle() {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        Card div = card(deck, "56/8");
        assertFalse(Division.ready(div, deck, cards)); // 7x8 not met yet
        Card times = card(deck, "7x8");
        times.state = Card.State.REVIEW;
        times.intervalDays = 3;
        assertFalse(Division.ready(div, deck, cards)); // known, but not for a week
        times.intervalDays = 8;
        assertTrue(Division.ready(div, deck, cards));
        card(deck, "8x7").state = Card.State.RELEARNING; // the other way round was just forgotten
        assertFalse(Division.ready(div, deck, cards));
        card(deck, "8x7").state = Card.State.REVIEW;
        times.tricky = true;
        assertFalse(Division.ready(div, deck, cards));
    }

    @Test
    public void remaindersWaitForTheDivisorsDivisionFacts() {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 20);
        Card rem = card(deck, "r7");
        assertFalse(Division.ready(rem, deck, cards)); // no ÷7 facts met yet
        List<Card> sevens = new ArrayList<>();
        for (Card c : cards) if (c.kind == Card.Kind.DIVIDE && c.b == 7) sevens.add(c);
        for (Card c : sevens) {
            c.state = Card.State.REVIEW;
            c.intervalDays = 3;
        }
        assertFalse(Division.ready(rem, deck, cards)); // met, but not settled
        for (int i = 0; i < sevens.size() * 2 / 3 + 1; i++) sevens.get(i).intervalDays = 10;
        assertTrue(Division.ready(rem, deck, cards));
        sevens.get(0).state = Card.State.LEARNING;
        assertFalse(Division.ready(rem, deck, cards));
    }

    // ---------------------------------------------------------------- sessions

    @Test
    public void newCardsTakeTurnsBetweenTimesAndDivision() {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 10);
        card(deck, "12x12").state = Card.State.NEW; // one times fact still to meet
        Session s = Session.plan(deck, srs, cards, 8, 15, now);
        Set<Card.Kind> fresh = new HashSet<>();
        int n = 0;
        while (!s.isDone()) {
            Card c = s.current();
            if (c.state == Card.State.NEW) {
                fresh.add(c.kind);
                n++;
            }
            s.answer(Rating.GOOD, now);
        }
        assertEquals(2, n);
        assertEquals(new HashSet<>(Arrays.asList(Card.Kind.TIMES, Card.Kind.DIVIDE)), fresh);
    }

    @Test
    public void aFactFamilyNeverMeetsInOneSession() {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 10);
        long due = now - 3600_000L;
        for (String id : new String[] {"7x8", "8x7", "56/8", "56/7"}) {
            Card c = card(deck, id);
            c.state = Card.State.REVIEW;
            c.intervalDays = 10;
            c.dueAt = due;
        }
        Session s = Session.plan(deck, srs, cards, 8, 0, now);
        Set<String> families = new HashSet<>();
        while (!s.isDone()) {
            assertTrue(s.current().id(), families.add(s.current().family()));
            s.answer(Rating.GOOD, now);
        }
    }

    @Test
    public void aNewDivisionFactIsShownWorkedOutOnceAndThenCantBeEasy() {
        Deck deck = new Deck();
        settings.tables = new TreeSet<>(Arrays.asList(2));
        settings.maxFactor = 10;
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 10);
        Session s = Session.plan(deck, srs, cards, 1, 15, now);
        Card c = s.current();
        assertEquals(Card.Kind.DIVIDE, c.kind);
        assertTrue(s.needsIntro(c));
        Question shown = s.intro(c);
        assertEquals(c.answer(), shown.value);
        assertFalse(s.needsIntro(c));
        assertEquals(Rating.GOOD, s.answer(Rating.EASY, now));
    }

    @Test
    public void aRemainderCardGetsANewSumEachTimeAndItsIntroAnother() {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 20);
        Card rem = card(deck, "r7");
        Random random = new Random(3);
        Question intro = Division.remainderQuestion(rem, deck, random, -1);
        Question next = Division.remainderQuestion(rem, deck, random, intro.left);
        assertNotEquals(intro.left, next.left);
        for (int i = 0; i < 200; i++) {
            Question q = Division.remainderQuestion(rem, deck, random, -1);
            assertEquals(7, q.right);
            assertTrue(q.remainder >= 0 && q.remainder < 7);
            assertEquals(q.left, q.value * 7 + q.remainder);
            assertTrue(q.value >= 1 && q.value <= 12);
        }
    }

    // ---------------------------------------------------------------- answers

    @Test
    public void remainderAnswersAreCheckedPartByPart() {
        Card rem = new Card(Card.Kind.REMAINDER, 0, 7);
        Question q = new Question(rem, 45, 7, 6, 3);
        assertEquals("6r3", q.answer());
        assertEquals(Answer.Check.CORRECT, Answer.check("6r3", q, false));
        assertEquals(Answer.Check.INCOMPLETE, Answer.check("6", q, false));
        assertEquals(Answer.Check.INCOMPLETE, Answer.check("6r", q, false));
        assertEquals(Answer.Check.WRONG, Answer.check("5", q, false));
        assertEquals(Answer.Check.WRONG, Answer.check("6r2", q, false));
        assertEquals(Answer.Check.WRONG, Answer.check("6", q, true));

        Question exact = new Question(rem, 42, 7, 6, 0);
        assertEquals("6", exact.answer());
        assertEquals(Answer.Check.CORRECT, Answer.check("6", exact, false));
        assertEquals(Answer.Check.CORRECT, Answer.check("6r0", exact, false));
        assertEquals(Answer.Check.WRONG, Answer.check("6r1", exact, false));

        Question big = new Question(rem, 143, 12, 11, 11);
        assertEquals(Answer.Check.INCOMPLETE, Answer.check("11r1", big, false));
        assertEquals(Answer.Check.WRONG, Answer.check("11r12", big, false));
        assertEquals("6 r 3", Question.shown("6r3", "r"));
        assertEquals("6 rest", Question.shown("6r", "rest"));
    }

    @Test
    public void slipsSayWhatWentWrong() {
        Question q = new Question(new Card(Card.Kind.REMAINDER, 0, 7), 45, 7, 6, 3);
        assertEquals(Division.Slip.TOO_MUCH_LEFT, Division.slip(q, "5r10"));
        assertEquals(Division.Slip.TOO_MANY, Division.slip(q, "7r1"));
        assertEquals(Division.Slip.TOO_FEW, Division.slip(q, "5r3"));
        assertEquals(Division.Slip.NO_REMAINDER, Division.slip(q, "6"));
        assertEquals(Division.Slip.WRONG_REMAINDER, Division.slip(q, "6r2"));
    }

    @Test
    public void divisionIsAllowedMoreTimeToCountAsQuick() {
        Card div = new Card(Card.Kind.DIVIDE, 7, 8);
        Card rem = new Card(Card.Kind.REMAINDER, 0, 7);
        assertEquals(Rating.EASY, Answer.rate(true, 4000, div));
        assertEquals(Rating.GOOD, Answer.rate(true, 4000, new Card(7, 8)));
        assertEquals(Rating.EASY, Answer.rate(true, 7000, rem));
        assertEquals(Rating.GOOD, Answer.rate(true, 8000, rem));
    }

    @Test
    public void divisionTricks() {
        assertEquals("72 → 36 → 18", Tricks.divide(72, 4));
        assertEquals("96 → 48 → 24 → 12", Tricks.divide(96, 8));
        assertEquals("45 → 90 → 9", Tricks.divide(45, 5));
        assertEquals("54 → 27 → 9", Tricks.divide(54, 6));
        assertEquals("63 → 6 + 1 = 7", Tricks.divide(63, 9));
        assertNull(Tricks.divide(99, 9)); // 11 × 9: the trick only works up to 90
        assertEquals("77 → 7", Tricks.divide(77, 11));
        assertNull(Tricks.divide(121, 11));
        assertNull(Tricks.divide(56, 7));
    }

    // ---------------------------------------------------------------- saving, badges

    @Test
    public void divisionCardsAreSavedApartSoAVersionWithoutThemKeepsEveryTimesCard() throws Exception {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 12);
        Card div = card(deck, "56/8");
        div.state = Card.State.REVIEW;
        div.intervalDays = 4;
        card(deck, "r7").seen = 3;
        String json = Json.deckToJson(deck);
        org.json.JSONObject o = new org.json.JSONObject(json);
        assertEquals(Json.VERSION, o.getInt("version"));
        org.json.JSONArray times = o.getJSONArray("cards");
        for (int i = 0; i < times.length(); i++) assertFalse(times.getJSONObject(i).has("kind"));
        assertEquals(121, times.length());

        Deck back = Json.deckFromJson(json);
        assertEquals(deck.cards.size(), back.cards.size());
        assertEquals(4, back.cards.get("56/8").intervalDays);
        assertEquals(Card.Kind.DIVIDE, back.cards.get("56/8").kind);
        assertEquals(3, back.cards.get("r7").seen);
        assertEquals(12, back.cards.get("7x8").intervalDays);

        // A file from before division reads as before.
        o.remove("divCards");
        o.put("version", 1);
        Deck old = Json.deckFromJson(o.toString());
        assertEquals(121, old.cards.size());
        assertEquals(1, Json.deckVersion(o.toString()));
    }

    @Test
    public void divisionBadges() {
        Deck deck = new Deck();
        List<Card> cards = all(deck);
        knowTimes(deck, cards, 30);
        List<Card> times = deck.active(settings.tables, settings.maxFactor);
        assertFalse(Badges.fixed(settings).isEmpty());
        settings.division = Division.OFF;
        for (Badges.Badge b : Badges.fixed(settings)) assertFalse(b.division);
        settings.division = Division.REMAINDERS;

        List<String> ids = new ArrayList<>();
        card(deck, "56/8").correct = 1;
        for (Badges.Badge b : Badges.evaluate(deck, times, settings, 4, 100, null, now)) ids.add(b.id);
        assertTrue(ids.contains("first_division"));
        assertFalse(ids.contains("first_remainder"));
        assertFalse(ids.contains("div_7"));

        for (Card c : all(deck)) {
            if (c.kind == Card.Kind.DIVIDE && c.b == 7) {
                c.state = Card.State.REVIEW;
                c.intervalDays = Srs.MASTERED_DAYS;
            }
        }
        ids.clear();
        for (Badges.Badge b : Badges.evaluate(deck, times, settings, 4, 100, null, now)) ids.add(b.id);
        assertTrue(ids.contains("div_7"));
        assertEquals("div_7", Badges.byId("div_7").id);
        assertTrue(Badges.byId("div_7").division);
    }
}
