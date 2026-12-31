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
    static boolean isSafe(int card, int clubs, int diamonds, int hearts, int spades) {
        int below = Cards.rank(card) - 1;
        return switch (Cards.suit(card)) {
            case Cards.CLUBS -> clubs == below
                    && diamonds >= below - 1 && hearts >= below - 1 && spades >= below - 2;
            case Cards.DIAMONDS -> diamonds == below
                    && clubs >= below - 1 && spades >= below - 1 && hearts >= below - 2;
            case Cards.HEARTS -> hearts == below
                    && clubs >= below - 1 && spades >= below - 1 && diamonds >= below - 2;
            default -> spades == below
                    && diamonds >= below - 1 && hearts >= below - 1 && clubs >= below - 2;
        };
    }

    private static boolean isSafe(int card, Position position) {
        return isSafe(card, position.top(0), position.top(1), position.top(2), position.top(3));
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
