package io.github.dmcwha.freecell;

/** Cards as numbers 0-51: (rank - 1) * 4 + suit, the order Microsoft deals use. */
public final class Cards {
    public static final int CLUBS = 0;
    public static final int DIAMONDS = 1;
    public static final int HEARTS = 2;
    public static final int SPADES = 3;

    private static final String RANKS = "A23456789TJQK";
    private static final String SUITS = "CDHS";

    private Cards() {}

    /** 1 for an ace up to 13 for a king. */
    public static int rank(int card) {
        return card / 4 + 1;
    }

    public static int suit(int card) {
        return card % 4;
    }

    public static boolean isRed(int card) {
        int suit = suit(card);
        return suit == DIAMONDS || suit == HEARTS;
    }

    /** Whether card may be placed on target in a column. */
    public static boolean stacksOn(int card, int target) {
        return rank(card) + 1 == rank(target) && isRed(card) != isRed(target);
    }

    /** A two-letter name such as "TD" for the ten of diamonds. */
    public static String name(int card) {
        return "" + RANKS.charAt(rank(card) - 1) + SUITS.charAt(suit(card));
    }

    public static int parse(String name) {
        if (name.length() == 2) {
            int rank = RANKS.indexOf(name.charAt(0));
            int suit = SUITS.indexOf(name.charAt(1));
            if (rank >= 0 && suit >= 0) {
                return rank * 4 + suit;
            }
        }
        throw new IllegalArgumentException("not a card: " + name);
    }
}
