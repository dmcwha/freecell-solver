package io.github.dmcwha.freecell.app;

import io.github.dmcwha.freecell.Deals;
import io.github.dmcwha.freecell.Move;
import io.github.dmcwha.freecell.Position;
import io.github.dmcwha.freecell.Solver;
import java.util.Arrays;
import java.util.List;

/** Tables for judging how readable the cards are. Only needed until games can be played. */
final class Samples {
    static final List<String> NAMES = List.of("New deal", "Half-way through", "Longest column");

    private Samples() {}

    static List<Position> positions() {
        return List.of(Deals.deal(1), halfWay(), longest());
    }

    private static Position halfWay() {
        Position position = Deals.deal(1);
        List<Move> moves = new Solver().solve(position).moves();
        for (Move move : moves.subList(0, moves.size() / 2)) {
            position = position.apply(move);
        }
        return position;
    }

    /** Six dealt cards with a full run from king to ace on top. */
    private static Position longest() {
        int[] column = new int[19];
        boolean[] used = new boolean[52];
        for (int i = 0; i < 13; i++) {
            column[6 + i] = (12 - i) * 4 + (i % 2 == 0 ? 3 : 2); // spades and hearts in turn
            used[column[6 + i]] = true;
        }
        int[] rest = new int[39];
        int count = 0;
        for (int card = 0; card < 52; card++) {
            int mixed = card * 23 % 52;
            if (!used[mixed]) {
                rest[count++] = mixed;
            }
        }
        System.arraycopy(rest, 0, column, 0, 6);
        int[][] columns = new int[Position.COLUMNS][];
        columns[0] = column;
        for (int i = 1, from = 6; i < columns.length; i++) {
            int to = from + (i <= 5 ? 5 : 4);
            columns[i] = Arrays.copyOfRange(rest, from, to);
            from = to;
        }
        int[] cells = new int[Position.CELLS];
        Arrays.fill(cells, Position.EMPTY);
        return new Position(columns, cells, new int[Position.SUITS]);
    }
}
