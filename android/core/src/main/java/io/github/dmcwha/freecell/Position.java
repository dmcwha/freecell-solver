package io.github.dmcwha.freecell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** An unchanging position, and the rules for moving between positions. */
public final class Position {
    public static final int COLUMNS = 8;
    public static final int CELLS = 4;
    public static final int SUITS = 4;
    /** In a free cell, no card. */
    public static final int EMPTY = -1;

    private final int[][] columns; // the last card in each is playable
    private final int[] cells;
    private final int[] tops; // top rank on each foundation, 0 when empty

    public Position(int[][] columns, int[] cells, int[] tops) {
        this.columns = new int[COLUMNS][];
        for (int i = 0; i < COLUMNS; i++) {
            this.columns[i] = columns[i].clone();
        }
        this.cells = cells.clone();
        this.tops = tops.clone();
    }

    public int columnSize(int column) {
        return columns[column].length;
    }

    /** A card in a column, counting from 0 at the covered end. */
    public int cardAt(int column, int index) {
        return columns[column][index];
    }

    /** The card in a free cell, or EMPTY. */
    public int cell(int index) {
        return cells[index];
    }

    /** The top rank on a foundation, or 0. */
    public int top(int suit) {
        return tops[suit];
    }

    public boolean isWon() {
        return Arrays.stream(tops).allMatch(top -> top == 13);
    }

    public boolean isLegal(Move move) {
        Place source = move.source();
        Place dest = move.dest();
        int count = move.count();
        if (source.equals(dest) || !dest.exists()) {
            return false;
        }
        int[] cards = cardsToMove(source, count);
        if (cards == null) {
            return false;
        }
        return switch (dest.kind()) {
            case COLUMN -> {
                int[] target = columns[dest.index()];
                boolean fits = target.length == 0
                        || Cards.stacksOn(cards[0], target[target.length - 1]);
                yield fits && count <= mostCards(target.length == 0);
            }
            case CELL -> count == 1 && source.kind() == Place.Kind.COLUMN
                    && cells[dest.index()] == EMPTY;
            case FOUNDATION -> count == 1 && Cards.suit(cards[0]) == dest.index()
                    && Cards.rank(cards[0]) == tops[dest.index()] + 1;
        };
    }

    /** The position after a move. Throws IllegalArgumentException if it isn't legal. */
    public Position apply(Move move) {
        if (!isLegal(move)) {
            throw new IllegalArgumentException("illegal move: " + move);
        }
        int[] cards = cardsToMove(move.source(), move.count());
        Position after = new Position(columns, cells, tops);
        int from = move.source().index();
        if (move.source().kind() == Place.Kind.COLUMN) {
            after.columns[from] =
                    Arrays.copyOf(columns[from], columns[from].length - cards.length);
        } else {
            after.cells[from] = EMPTY;
        }
        int to = move.dest().index();
        switch (move.dest().kind()) {
            case COLUMN -> {
                int size = columns[to].length;
                after.columns[to] = Arrays.copyOf(columns[to], size + cards.length);
                System.arraycopy(cards, 0, after.columns[to], size, cards.length);
            }
            case CELL -> after.cells[to] = cards[0];
            case FOUNDATION -> after.tops[to]++;
        }
        return after;
    }

    /** Every legal move, including equivalent ones such as to each empty cell. */
    public List<Move> legalMoves() {
        List<Move> moves = new ArrayList<>();
        for (int i = 0; i < COLUMNS; i++) {
            for (int count = 1; count <= columns[i].length; count++) {
                for (int j = 0; j < COLUMNS; j++) {
                    addIfLegal(moves, new Move(Place.column(i), Place.column(j), count));
                }
            }
            for (int j = 0; j < CELLS; j++) {
                addIfLegal(moves, new Move(Place.column(i), Place.cell(j)));
            }
            for (int j = 0; j < SUITS; j++) {
                addIfLegal(moves, new Move(Place.column(i), Place.foundation(j)));
            }
        }
        for (int i = 0; i < CELLS; i++) {
            for (int j = 0; j < COLUMNS; j++) {
                addIfLegal(moves, new Move(Place.cell(i), Place.column(j)));
            }
            for (int j = 0; j < SUITS; j++) {
                addIfLegal(moves, new Move(Place.cell(i), Place.foundation(j)));
            }
        }
        return moves;
    }

    private void addIfLegal(List<Move> moves, Move move) {
        if (isLegal(move)) {
            moves.add(move);
        }
    }

    /** The cards a move would pick up, or null if they can't be picked up. */
    public int[] cardsToMove(Place source, int count) {
        if (!source.exists() || source.kind() == Place.Kind.FOUNDATION) {
            return null;
        }
        if (source.kind() == Place.Kind.CELL) {
            int card = cells[source.index()];
            return card == EMPTY || count != 1 ? null : new int[] {card};
        }
        int[] cards = columns[source.index()];
        if (count < 1 || count > cards.length) {
            return null;
        }
        int[] moving = Arrays.copyOfRange(cards, cards.length - count, cards.length);
        for (int i = 1; i < count; i++) {
            if (!Cards.stacksOn(moving[i], moving[i - 1])) {
                return null;
            }
        }
        return moving;
    }

    /** How many cards can move at once by way of free cells and empty columns. */
    private int mostCards(boolean toEmptyColumn) {
        int free = (int) Arrays.stream(cells).filter(card -> card == EMPTY).count();
        int empty = (int) Arrays.stream(columns).filter(cards -> cards.length == 0).count();
        if (toEmptyColumn) {
            empty--;
        }
        return (free + 1) << empty;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Position that && Arrays.deepEquals(columns, that.columns)
                && Arrays.equals(cells, that.cells) && Arrays.equals(tops, that.tops);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * Arrays.deepHashCode(columns) + Arrays.hashCode(cells))
                + Arrays.hashCode(tops);
    }

    /** Columns, free cells and top foundation ranks, as in android/make_vectors.py. */
    @Override
    public String toString() {
        return Arrays.stream(columns)
                        .map(cards -> Arrays.stream(cards).mapToObj(Cards::name)
                                .collect(Collectors.joining()))
                        .collect(Collectors.joining("/"))
                + " " + Arrays.stream(cells)
                        .mapToObj(card -> card == EMPTY ? "-" : Cards.name(card))
                        .collect(Collectors.joining(","))
                + " " + Arrays.stream(tops).mapToObj(String::valueOf)
                        .collect(Collectors.joining(","));
    }
}
