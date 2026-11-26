package app.timestables.core;

/**
 * What is on screen for a card: "7 × 8", "56 ÷ 8", or for a remainder card one of its sums,
 * "45 ÷ 7" (answer 6 r 3). She types digits, and "r" before a remainder.
 */
public final class Question {
    public final Card card;
    /** {@code left × right} for a times card, otherwise {@code left ÷ right}. */
    public final int left;
    public final int right;
    /** The product, or the quotient. */
    public final int value;
    /** What is left over (remainder cards; 0 otherwise). */
    public final int remainder;

    Question(Card card, int left, int right, int value, int remainder) {
        this.card = card;
        this.left = left;
        this.right = right;
        this.value = value;
        this.remainder = remainder;
    }

    /** The question for a times or division card (remainder cards: {@link Division#remainderQuestion}). */
    public static Question of(Card card) {
        if (card.kind == Card.Kind.DIVIDE) return new Question(card, card.a * card.b, card.b, card.a, 0);
        if (card.kind == Card.Kind.REMAINDER) throw new IllegalArgumentException("a remainder card needs a sum");
        return new Question(card, card.a, card.b, card.a * card.b, 0);
    }

    /** {@code dividend ÷ card.b} on a remainder card. */
    public static Question remainder(Card card, int dividend) {
        return new Question(card, dividend, card.b, dividend / card.b, dividend % card.b);
    }

    public boolean isTimes() {
        return card.kind == Card.Kind.TIMES;
    }

    public boolean isRemainder() {
        return card.kind == Card.Kind.REMAINDER;
    }

    /** "7 × 8", or "56 ÷ 8" with the language's division sign (Dutch schools write "56 : 8"). */
    public String prompt(String divide) {
        return left + (isTimes() ? " × " : " " + divide + " ") + right;
    }

    /** What she must type: "56", "7", "6r3", or "6" when nothing is left over ("6r0" is right too). */
    public String answer() {
        return remainder > 0 ? value + "r" + remainder : String.valueOf(value);
    }

    public boolean accepts(String typed) {
        return answer().equals(typed) || (isRemainder() && remainder == 0 && (value + "r0").equals(typed));
    }

    /** {@code typed} for the screen: "6 r 3", with the language's word for "r" (Dutch: "6 rest 3"). */
    public static String shown(String typed, String r) {
        int at = typed.indexOf('r');
        return at < 0 ? typed : typed.substring(0, at) + " " + r + (at + 1 < typed.length() ? " " + typed.substring(at + 1) : "");
    }
}
