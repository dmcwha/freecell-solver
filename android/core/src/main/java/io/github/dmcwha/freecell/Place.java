package io.github.dmcwha.freecell;

/** A column, free cell or foundation. Foundations are numbered by suit. */
public record Place(Kind kind, int index) {
    public enum Kind {
        COLUMN('c', Position.COLUMNS),
        CELL('f', Position.CELLS),
        FOUNDATION('h', Position.SUITS);

        private final char letter;
        private final int size;

        Kind(char letter, int size) {
            this.letter = letter;
            this.size = size;
        }
    }

    public static Place column(int index) {
        return new Place(Kind.COLUMN, index);
    }

    public static Place cell(int index) {
        return new Place(Kind.CELL, index);
    }

    public static Place foundation(int suit) {
        return new Place(Kind.FOUNDATION, suit);
    }

    boolean exists() {
        return index >= 0 && index < kind.size;
    }

    /** Reads the form that toString() writes, such as "c3". */
    public static Place parse(String text) {
        if (!text.isEmpty()) {
            for (Kind kind : Kind.values()) {
                if (kind.letter == text.charAt(0)) {
                    return new Place(kind, Integer.parseInt(text.substring(1)));
                }
            }
        }
        throw new IllegalArgumentException("not a place: " + text);
    }

    @Override
    public String toString() {
        return "" + kind.letter + index;
    }
}
