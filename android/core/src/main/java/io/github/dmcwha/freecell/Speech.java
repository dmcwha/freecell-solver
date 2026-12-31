package io.github.dmcwha.freecell;

/** Describes the table in words, for screen readers. */
public final class Speech {
    private static final String[] SUITS = {"clubs", "diamonds", "hearts", "spades"};

    private Speech() {}

    public static String describe(Position position, Selection at) {
        String cards = cards(position, at);
        return (cards.isEmpty() ? "Empty" : cards) + ", " + words(at.place());
    }

    /** Describes a move about to be made from position. */
    public static String describe(Position position, Move move) {
        String target = words(move.dest());
        if (move.dest().kind() == Place.Kind.COLUMN) {
            String onto = cards(position, new Selection(move.dest(), 1));
            target = onto.isEmpty() ? target : onto + ", " + target;
        }
        return cards(position, new Selection(move.source(), move.count())) + " to " + target;
    }

    private static String words(int card) {
        int rank = Cards.rank(card);
        String name = switch (rank) {
            case 1 -> "ace";
            case 11 -> "jack";
            case 12 -> "queen";
            case 13 -> "king";
            default -> Integer.toString(rank);
        };
        return name + " of " + SUITS[Cards.suit(card)];
    }

    private static String words(Place place) {
        return switch (place.kind()) {
            case FOUNDATION -> SUITS[place.index()] + " foundation";
            case CELL -> "free cell " + (place.index() + 1);
            case COLUMN -> "column " + (place.index() + 1);
        };
    }

    /** The cards at a place, or nothing if it is empty. */
    private static String cards(Position position, Selection at) {
        int index = at.place().index();
        return switch (at.place().kind()) {
            case FOUNDATION -> {
                int top = position.top(index);
                yield top == 0 ? "" : words((top - 1) * 4 + index);
            }
            case CELL -> position.cell(index) == Position.EMPTY ? ""
                    : words(position.cell(index));
            case COLUMN -> {
                int size = position.columnSize(index);
                if (size == 0) {
                    yield "";
                }
                int onTop = at.count() - 1;
                yield words(position.cardAt(index, size - at.count())) + (onTop == 0 ? ""
                        : " and " + onTop + (onTop == 1 ? " card" : " cards") + " on it");
            }
        };
    }
}
