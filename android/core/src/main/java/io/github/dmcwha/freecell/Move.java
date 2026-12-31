package io.github.dmcwha.freecell;

/** Moves the last count cards at source to dest. */
public record Move(Place source, Place dest, int count) {
    public Move(Place source, Place dest) {
        this(source, dest, 1);
    }

    /** Reads the form that toString() writes, such as "c3>f0" or "c3>c5x2". */
    public static Move parse(String text) {
        int arrow = text.indexOf('>');
        if (arrow < 0) {
            throw new IllegalArgumentException("not a move: " + text);
        }
        int times = text.indexOf('x', arrow);
        int end = times < 0 ? text.length() : times;
        return new Move(Place.parse(text.substring(0, arrow)),
                Place.parse(text.substring(arrow + 1, end)),
                times < 0 ? 1 : Integer.parseInt(text.substring(times + 1)));
    }

    @Override
    public String toString() {
        return source + ">" + dest + (count == 1 ? "" : "x" + count);
    }
}
