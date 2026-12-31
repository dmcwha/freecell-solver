package io.github.dmcwha.freecell;

/** Finds cards that can go to a foundation without ever being missed. */
public final class AutoPlay {
    private AutoPlay() {}

    /**
     * Whether card can go home now and never be needed in a column again.
     *
     * <p>That holds once any card that could be placed on it could go to its own
     * foundation instead: both suits of the other colour are within two ranks below,
     * and the other suit of the same colour within three.
     */
    static boolean isSafe(int card, Position position) {
        int rank = Cards.rank(card);
        int suit = Cards.suit(card);
        if (position.top(suit) != rank - 1) {
            return false;
        }
        for (int other = 0; other < Position.SUITS; other++) {
            boolean sameColour = Cards.isRed(other) == Cards.isRed(card);
            if (other != suit && position.top(other) < rank - (sameColour ? 3 : 2)) {
                return false;
            }
        }
        return true;
    }

    /** A move that sends a safe card home, or null if there is none. */
    public static Move nextSafeMove(Position position) {
        for (int i = 0; i < Position.COLUMNS; i++) {
            int size = position.columnSize(i);
            if (size > 0 && isSafe(position.cardAt(i, size - 1), position)) {
                return home(Place.column(i), position.cardAt(i, size - 1));
            }
        }
        for (int i = 0; i < Position.CELLS; i++) {
            int card = position.cell(i);
            if (card != Position.EMPTY && isSafe(card, position)) {
                return home(Place.cell(i), card);
            }
        }
        return null;
    }

    private static Move home(Place source, int card) {
        return new Move(source, Place.foundation(Cards.suit(card)));
    }
}
