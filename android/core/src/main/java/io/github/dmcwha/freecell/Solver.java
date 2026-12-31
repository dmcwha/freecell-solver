package io.github.dmcwha.freecell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Best-first search for a winning line from any position. Set any limits, then call solve().
 *
 * <p>This searches in exactly the same order as solver.py, and the tests rely on that. For speed
 * it works on a packed form of each position: a column is an array with one card per byte, the
 * playable card last; held cards are a sorted array; and the foundations are the top rank of each
 * suit. A position's key joins the sorted columns, the held cards and the foundations. Sorting
 * makes positions that differ only in column or cell order share a key.
 */
public final class Solver {
    public static final int DEFAULT_MAX_POSITIONS = 500_000;

    public enum Status { SOLVED, UNSOLVABLE, GAVE_UP }

    /** Moves is empty unless solved. Positions is how many different ones were found. */
    public record Result(Status status, List<Move> moves, int positions, long millis) {}

    // How strongly each feature counts against a position when choosing what to try next.
    private static final int CARD_LEFT = 4;
    private static final int DISORDER = 2;
    private static final int BURIED = 2;
    private static final int HELD = 3;
    private static final int EMPTY_COLUMN = -3;
    private static final int STEP = 1;

    private static final byte SEPARATOR = (byte) 255;
    private static final byte[] NONE = {};
    private static final int CHECK_EVERY = 128;

    private int maxPositions = DEFAULT_MAX_POSITIONS;
    private long maxMillis = Long.MAX_VALUE;
    private BooleanSupplier cancelled = () -> false;

    public Solver maxPositions(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("the limit must be at least 1");
        }
        maxPositions = limit;
        return this;
    }

    public Solver maxMillis(long limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("the limit can't be negative");
        }
        maxMillis = limit;
        return this;
    }

    /** Makes solve() throw CancellationException soon after this becomes true. */
    public Solver cancelledWhen(BooleanSupplier cancelled) {
        this.cancelled = cancelled;
        return this;
    }

    public Result solve(Position start) {
        long began = System.nanoTime();
        Table table = pack(start);
        refuseDuplicates(table);
        table.playSafeCards();
        Found first = new Found(table.key(), null, 0, 0);
        FoundSet all = new FoundSet();
        all.add(first);
        if (table.cardsHome() == 52) {
            return result(Status.SOLVED, start, first, all, began);
        }

        PriorityQueue<Found> queue = new PriorityQueue<>();
        queue.add(first);
        int expanded = 0;
        while (!queue.isEmpty()) {
            if (++expanded % CHECK_EVERY == 0) {
                if (cancelled.getAsBoolean()) {
                    throw new CancellationException();
                }
                if (millisSince(began) >= maxMillis) {
                    return result(Status.GAVE_UP, start, null, all, began);
                }
            }
            Found parent = queue.poll();
            int steps = parent.steps + 1;
            for (Step step : steps(unpack(parent.key))) {
                Table after = step.after;
                after.playSafeCards();
                byte[] key = after.key();
                if (all.contains(key)) {
                    continue;
                }
                if (all.size() >= maxPositions) {
                    return result(Status.GAVE_UP, start, null, all, began);
                }
                Found child = new Found(key, parent, steps, after.score(key, steps));
                all.add(child);
                if (after.cardsHome() == 52) {
                    return result(Status.SOLVED, start, child, all, began);
                }
                queue.add(child);
            }
        }
        return result(Status.UNSOLVABLE, start, null, all, began);
    }

    private static Result result(
            Status status, Position start, Found end, FoundSet all, long began) {
        List<Move> moves = end == null ? List.of() : rebuild(start, end);
        return new Result(status, moves, all.size(), millisSince(began));
    }

    private static long millisSince(long began) {
        return (System.nanoTime() - began) / 1_000_000;
    }

    // --- positions found so far ---

    private static final class Found implements Comparable<Found> {
        final byte[] key;
        final int hash;
        final Found parent;
        final int steps;
        final int score;

        Found(byte[] key, Found parent, int steps, int score) {
            this.key = key;
            this.hash = spread(key);
            this.parent = parent;
            this.steps = steps;
            this.score = score;
        }

        static int spread(byte[] key) {
            int hash = Arrays.hashCode(key) * 0x9E3779B9;
            return hash ^ (hash >>> 16);
        }

        @Override
        public int compareTo(Found other) {
            return score != other.score ? Integer.compare(score, other.score)
                    : Arrays.compareUnsigned(key, other.key);
        }
    }

    /** A hash set that takes far less memory for each entry than HashSet does. */
    private static final class FoundSet {
        private Found[] slots = new Found[1 << 12];
        private int size;

        int size() {
            return size;
        }

        boolean contains(byte[] key) {
            int hash = Found.spread(key);
            for (int i = hash & (slots.length - 1); slots[i] != null;
                    i = (i + 1) & (slots.length - 1)) {
                if (slots[i].hash == hash && Arrays.equals(slots[i].key, key)) {
                    return true;
                }
            }
            return false;
        }

        /** Adds an entry that isn't there yet. */
        void add(Found found) {
            if (++size > slots.length / 3 * 2) {
                Found[] old = slots;
                slots = new Found[old.length * 2];
                for (Found each : old) {
                    if (each != null) {
                        place(each);
                    }
                }
            }
            place(found);
        }

        private void place(Found found) {
            int i = found.hash & (slots.length - 1);
            while (slots[i] != null) {
                i = (i + 1) & (slots.length - 1);
            }
            slots[i] = found;
        }
    }

    // --- packed positions ---

    private static final class Table {
        final byte[][] columns; // the arrays in it are shared, so are never written to
        byte[] held;
        final byte[] tops;

        Table(byte[][] columns, byte[] held, byte[] tops) {
            this.columns = columns;
            this.held = held;
            this.tops = tops;
        }

        Table copy() {
            return new Table(columns.clone(), held, tops.clone());
        }

        int cardsHome() {
            return tops[0] + tops[1] + tops[2] + tops[3];
        }

        /** Sorts the columns and joins everything. */
        byte[] key() {
            Arrays.sort(columns, Arrays::compareUnsigned);
            int length = Position.COLUMNS + held.length + 1 + tops.length;
            for (byte[] cards : columns) {
                length += cards.length;
            }
            byte[] key = new byte[length];
            int at = 0;
            for (byte[] cards : columns) {
                System.arraycopy(cards, 0, key, at, cards.length);
                at += cards.length;
                key[at++] = SEPARATOR;
            }
            System.arraycopy(held, 0, key, at, held.length);
            at += held.length;
            key[at++] = SEPARATOR;
            System.arraycopy(tops, 0, key, at, tops.length);
            return key;
        }

        /** Plays every card that AutoPlay calls safe, and returns them in order. */
        List<Integer> playSafeCards() {
            List<Integer> played = null;
            boolean again = true;
            while (again) {
                again = false;
                for (int i = 0; i < columns.length; i++) {
                    while (columns[i].length > 0 && isSafe(last(columns[i]))) {
                        played = playHome(last(columns[i]), played);
                        columns[i] = without(columns[i], 1);
                        again = true;
                    }
                }
                for (byte card : held) { // the array as it was, though held changes
                    if (isSafe(card)) {
                        played = playHome(card, played);
                        held = withoutCard(held, card);
                        again = true;
                    }
                }
            }
            return played == null ? List.of() : played;
        }

        private boolean isSafe(int card) {
            return AutoPlay.isSafe(card, tops[0], tops[1], tops[2], tops[3]);
        }

        private List<Integer> playHome(int card, List<Integer> played) {
            tops[card & 3]++;
            List<Integer> list = played == null ? new ArrayList<>() : played;
            list.add(card);
            return list;
        }

        /** How unpromising this is. The key must be this table's own. */
        int score(byte[] key, int steps) {
            int disorder = 0;
            int empty = 0;
            for (byte[] cards : columns) {
                disorder += disorder(cards);
                empty += cards.length == 0 ? 1 : 0;
            }
            int buried = 0;
            for (int suit = 0; suit < 4; suit++) {
                if (tops[suit] < 13) {
                    buried += cardsAfter(key, tops[suit] * 4 + suit);
                }
            }
            return CARD_LEFT * (52 - cardsHome()) + DISORDER * disorder + BURIED * buried
                    + HELD * held.length + EMPTY_COLUMN * empty + STEP * steps;
        }

        /** How many cards are on top of one in a column, or follow one that is held. */
        private static int cardsAfter(byte[] key, int card) {
            int end = key.length - 4;
            for (int at = 0; at < end; at++) {
                if (key[at] == card) {
                    int after = at + 1;
                    while (key[after] != SEPARATOR) {
                        after++;
                    }
                    return after - at - 1;
                }
            }
            return 0;
        }

        /** Counts cards above a lower one, and cards out of sequence with the one below. */
        private static int disorder(byte[] cards) {
            int disorder = 0;
            int lowest = cards.length == 0 ? 0 : cards[0] >> 2;
            for (int i = 1; i < cards.length; i++) {
                int rank = cards[i] >> 2;
                if (rank > lowest) {
                    disorder++;
                } else {
                    lowest = rank;
                }
                if (!Cards.stacksOn(cards[i], cards[i - 1])) {
                    disorder++;
                }
            }
            return disorder;
        }
    }

    private static Table pack(Position position) {
        byte[][] columns = new byte[Position.COLUMNS][];
        for (int i = 0; i < columns.length; i++) {
            columns[i] = new byte[position.columnSize(i)];
            for (int j = 0; j < columns[i].length; j++) {
                columns[i][j] = (byte) position.cardAt(i, j);
            }
        }
        byte[] held = NONE;
        for (int i = 0; i < Position.CELLS; i++) {
            if (position.cell(i) != Position.EMPTY) {
                held = withCard(held, (byte) position.cell(i));
            }
        }
        byte[] tops = new byte[Position.SUITS];
        for (int i = 0; i < tops.length; i++) {
            tops[i] = (byte) position.top(i);
        }
        return new Table(columns, held, tops);
    }

    private static Table unpack(byte[] key) {
        byte[][] parts = new byte[Position.COLUMNS + 1][];
        int from = 0;
        for (int i = 0; i < parts.length; i++) {
            int to = from;
            while (key[to] != SEPARATOR) {
                to++;
            }
            parts[i] = to == from ? NONE : Arrays.copyOfRange(key, from, to);
            from = to + 1;
        }
        return new Table(Arrays.copyOf(parts, Position.COLUMNS), parts[Position.COLUMNS],
                Arrays.copyOfRange(key, from, key.length));
    }

    private static void refuseDuplicates(Table table) {
        long seen = 0;
        byte[][] all = Arrays.copyOf(table.columns, Position.COLUMNS + 1);
        all[Position.COLUMNS] = table.held;
        for (byte[] cards : all) {
            for (byte card : cards) {
                if ((seen & 1L << card) != 0) {
                    throw new IllegalArgumentException("a card appears more than once");
                }
                seen |= 1L << card;
            }
        }
    }

    // --- moves ---

    /** One move. A card is given for moves from or to anywhere but a column. */
    private record Step(Place.Kind from, int source, Place.Kind to, int dest, int count, int card,
            Table after) {}

    /**
     * Every useful move. Between them they cover every single-card move except those leading to
     * an equivalent position, so running out of moves proves that a position can't be won.
     */
    private static List<Step> steps(Table table) {
        List<Step> steps = new ArrayList<>();
        byte[][] columns = table.columns;
        int room = Position.CELLS - table.held.length;
        int empties = 0;
        int empty = -1;
        for (int i = columns.length - 1; i >= 0; i--) {
            if (columns[i].length == 0) {
                empties++;
                empty = i;
            }
        }
        int most = (room + 1) << empties;

        for (int i = 0; i < columns.length; i++) {
            byte[] cards = columns[i];
            if (cards.length == 0) {
                continue;
            }
            byte card = last(cards);
            int rank = card >> 2;
            int suit = card & 3;
            if (table.tops[suit] == rank) {
                Table after = table.copy();
                after.columns[i] = without(cards, 1);
                after.tops[suit]++;
                steps.add(new Step(Place.Kind.COLUMN, i, Place.Kind.FOUNDATION, suit, 1, card,
                        after));
            }
            int run = run(cards);
            for (int j = 0; j < columns.length; j++) {
                if (columns[j].length == 0) {
                    continue;
                }
                // Only one run length can fit: the one whose top card is next in rank.
                int target = last(columns[j]);
                int count = (target >> 2) - rank;
                if (count > 0 && count <= run && count <= most
                        && Cards.isRed(cards[cards.length - count]) != Cards.isRed(target)) {
                    steps.add(moveRun(table, i, j, count));
                }
            }
            if (empties > 0) {
                // Moving a whole column would only swap it with the empty one.
                int limit = Math.min(Math.min(run, most >> 1), cards.length - 1);
                for (int count = 1; count <= limit; count++) {
                    steps.add(moveRun(table, i, empty, count));
                }
            }
            if (room > 0) {
                Table after = table.copy();
                after.columns[i] = without(cards, 1);
                after.held = withCard(table.held, card);
                steps.add(new Step(Place.Kind.COLUMN, i, Place.Kind.CELL, 0, 1, card, after));
            }
        }

        for (byte card : table.held) {
            int suit = card & 3;
            if (table.tops[suit] == card >> 2) {
                Table after = table.copy();
                after.held = withoutCard(table.held, card);
                after.tops[suit]++;
                steps.add(new Step(Place.Kind.CELL, 0, Place.Kind.FOUNDATION, suit, 1, card,
                        after));
            }
            for (int j = 0; j < columns.length; j++) {
                if (columns[j].length > 0 && Cards.stacksOn(card, last(columns[j]))) {
                    steps.add(unhold(table, card, j));
                }
            }
            if (empties > 0) {
                steps.add(unhold(table, card, empty));
            }
        }
        return steps;
    }

    private static Step moveRun(Table table, int source, int dest, int count) {
        byte[] cards = table.columns[source];
        byte[] target = table.columns[dest];
        Table after = table.copy();
        after.columns[source] = without(cards, count);
        after.columns[dest] = Arrays.copyOf(target, target.length + count);
        System.arraycopy(
                cards, cards.length - count, after.columns[dest], target.length, count);
        return new Step(Place.Kind.COLUMN, source, Place.Kind.COLUMN, dest, count, last(cards),
                after);
    }

    private static Step unhold(Table table, byte card, int dest) {
        byte[] target = table.columns[dest];
        Table after = table.copy();
        after.held = withoutCard(table.held, card);
        after.columns[dest] = Arrays.copyOf(target, target.length + 1);
        after.columns[dest][target.length] = card;
        return new Step(Place.Kind.CELL, 0, Place.Kind.COLUMN, dest, 1, card, after);
    }

    /** How many cards at the end of a column are in sequence. */
    private static int run(byte[] cards) {
        int run = 1;
        while (run < cards.length
                && Cards.stacksOn(cards[cards.length - run], cards[cards.length - run - 1])) {
            run++;
        }
        return run;
    }

    private static byte last(byte[] cards) {
        return cards[cards.length - 1];
    }

    private static byte[] without(byte[] cards, int count) {
        return cards.length == count ? NONE : Arrays.copyOf(cards, cards.length - count);
    }

    /** Adds a card to sorted ones. */
    private static byte[] withCard(byte[] held, byte card) {
        byte[] all = Arrays.copyOf(held, held.length + 1);
        all[held.length] = card;
        Arrays.sort(all);
        return all;
    }

    private static byte[] withoutCard(byte[] held, byte card) {
        byte[] rest = new byte[held.length - 1];
        int at = 0;
        for (byte each : held) {
            if (each != card) {
                rest[at++] = each;
            }
        }
        return rest;
    }

    // --- turning the result into ordinary moves ---

    /** Replays the way to end on a real position, which checks that every move is legal. */
    private static List<Move> rebuild(Position start, Found end) {
        List<byte[]> path = new ArrayList<>();
        for (Found found = end; found != null; found = found.parent) {
            path.add(found.key);
        }
        Collections.reverse(path);

        List<Move> moves = new ArrayList<>();
        Position position = playHome(start, pack(start).playSafeCards(), moves);
        for (byte[] wanted : path.subList(1, path.size())) {
            position = follow(position, wanted, moves);
        }
        return List.copyOf(moves);
    }

    private static Position follow(Position position, byte[] wanted, List<Move> moves) {
        for (Step step : steps(pack(position))) {
            List<Integer> safe = step.after.playSafeCards();
            if (Arrays.equals(step.after.key(), wanted)) {
                Place source = step.from == Place.Kind.COLUMN
                        ? Place.column(step.source) : find(position, step.card);
                Place dest = step.to == Place.Kind.CELL
                        ? find(position, Position.EMPTY) : new Place(step.to, step.dest);
                Move move = new Move(source, dest, step.count);
                moves.add(move);
                return playHome(position.apply(move), safe, moves);
            }
        }
        throw new IllegalStateException("the solution does not replay");
    }

    private static Position playHome(Position position, List<Integer> cards, List<Move> moves) {
        Position after = position;
        for (int card : cards) {
            Move move = new Move(find(after, card), Place.foundation(Cards.suit(card)));
            moves.add(move);
            after = after.apply(move);
        }
        return after;
    }

    /** Where a playable card is, or the first empty free cell for EMPTY. */
    private static Place find(Position position, int card) {
        for (int i = 0; i < Position.CELLS; i++) {
            if (position.cell(i) == card) {
                return Place.cell(i);
            }
        }
        for (int i = 0; i < Position.COLUMNS; i++) {
            int size = position.columnSize(i);
            if (size > 0 && position.cardAt(i, size - 1) == card) {
                return Place.column(i);
            }
        }
        throw new IllegalStateException("card is not playable");
    }
}
