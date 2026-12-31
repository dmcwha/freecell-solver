package io.github.dmcwha.freecell;

/** The last count cards at a place. */
public record Selection(Place place, int count) {
    /** Where a card is, counting those on top of it in a column. Null if it isn't there. */
    public static Selection of(Position position, int card) {
        for (int i = 0; i < Position.CELLS; i++) {
            if (position.cell(i) == card) {
                return new Selection(Place.cell(i), 1);
            }
        }
        for (int i = 0; i < Position.COLUMNS; i++) {
            int size = position.columnSize(i);
            for (int at = 0; at < size; at++) {
                if (position.cardAt(i, at) == card) {
                    return new Selection(Place.column(i), size - at);
                }
            }
        }
        int suit = Cards.suit(card);
        return Cards.rank(card) <= position.top(suit)
                ? new Selection(Place.foundation(suit), 1) : null;
    }
}
