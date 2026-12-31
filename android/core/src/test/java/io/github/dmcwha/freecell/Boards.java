package io.github.dmcwha.freecell;

import java.util.Arrays;

/** Builds small positions from text. They need not hold a full deck. */
final class Boards {
    private Boards() {}

    /** Columns such as "KS QH", then free cells and top foundation ranks. */
    static Position board(String cells, int[] tops, String... columns) {
        int[][] cards = new int[Position.COLUMNS][0];
        for (int i = 0; i < columns.length; i++) {
            cards[i] = parse(columns[i]);
        }
        int[] held = Arrays.copyOf(parse(cells), Position.CELLS);
        Arrays.fill(held, parse(cells).length, Position.CELLS, Position.EMPTY);
        return new Position(cards, held, tops);
    }

    static Position board(String... columns) {
        return board("", new int[4], columns);
    }

    static int[] tops(int clubs, int diamonds, int hearts, int spades) {
        return new int[] {clubs, diamonds, hearts, spades};
    }

    /** Reads the form that Position.toString() writes. */
    static Position parsePosition(String text) {
        String[] parts = text.split(" ");
        String[] columns = parts[0].split("/", -1);
        int[][] cards = new int[Position.COLUMNS][];
        for (int i = 0; i < cards.length; i++) {
            cards[i] = parse(columns[i].replaceAll("(..)", "$1 "));
        }
        int[] cells = Arrays.stream(parts[1].split(","))
                .mapToInt(c -> c.equals("-") ? Position.EMPTY : Cards.parse(c)).toArray();
        int[] tops = Arrays.stream(parts[2].split(",")).mapToInt(Integer::parseInt).toArray();
        return new Position(cards, cells, tops);
    }

    private static int[] parse(String cards) {
        return cards.isBlank() ? new int[0]
                : Arrays.stream(cards.trim().split(" ")).mapToInt(Cards::parse).toArray();
    }
}
