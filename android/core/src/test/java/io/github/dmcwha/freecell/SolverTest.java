package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SolverTest {
    private static void checkSolution(Position start, Solver.Result result) {
        assertEquals(Solver.Status.SOLVED, result.status());
        Position position = start;
        for (Move move : result.moves()) {
            position = position.apply(move); // throws if it isn't legal
        }
        assertTrue(position.isWon());
    }

    // --- small positions ---

    @Test
    void finishedAndNearlyFinishedGames() {
        assertEquals(List.of(), new Solver().solve(board("", tops(13, 13, 13, 13))).moves());
        assertEquals(List.of(Move.parse("c0>h3")),
                new Solver().solve(board("", tops(13, 13, 13, 12), "KS")).moves());
        Position buried = board("", tops(13, 13, 13, 11), "QS KS");
        checkSolution(buried, new Solver().solve(buried));
    }

    @Test
    void provesAPositionUnsolvable() {
        Solver.Result result = new Solver().solve(board("", tops(13, 13, 13, 11), "KS"));
        assertEquals(Solver.Status.UNSOLVABLE, result.status());
        assertEquals(List.of(), result.moves());
    }

    @Test
    void refusesDuplicateCards() {
        assertThrows(IllegalArgumentException.class,
                () -> new Solver().solve(board("KS", tops(13, 13, 13, 12), "KS")));
    }

    // --- compared with an exhaustive search ---

    /**
     * A cramped endgame, made harder by blockers so that some can't be won.
     *
     * <p>Blockers are low cards already counted as home. They can never be played, and are too
     * low for the cards still in play to interact with, or to stack on each other.
     */
    private static Position smallBoard(Random random) {
        int[] tops = IntStream.generate(() -> random.nextInt(3) == 0 ? 10 : 11).limit(4).toArray();
        List<Integer> cards = new ArrayList<>();
        for (int suit = 0; suit < 4; suit++) {
            for (int rank = tops[suit] + 1; rank <= 13; rank++) {
                cards.add((rank - 1) * 4 + suit);
            }
        }
        Collections.shuffle(cards, random);
        Deque<Integer> blockers = new ArrayDeque<>();
        for (int rank : new int[] {1, 3, 5}) {
            for (int suit = 0; suit < 4; suit++) {
                blockers.push((rank - 1) * 4 + suit);
            }
        }
        int piles = 1 + random.nextInt(3);
        int[][] columns = new int[Position.COLUMNS][];
        for (int i = 0; i < columns.length; i++) {
            int pile = i;
            columns[i] = i < piles
                    ? IntStream.range(0, cards.size()).filter(n -> n % piles == pile)
                            .map(cards::get).toArray()
                    : new int[] {blockers.pop()};
        }
        int[] cells = new int[Position.CELLS];
        Arrays.fill(cells, Position.EMPTY);
        int clogged = 2 + random.nextInt(3);
        for (int i = 0; i < clogged; i++) {
            cells[i] = blockers.pop();
        }
        return new Position(columns, cells, tops);
    }

    /** The same for positions that differ only in the order of their columns or cells. */
    private static List<Object> key(Position position) {
        List<String> columns = new ArrayList<>();
        for (int i = 0; i < Position.COLUMNS; i++) {
            int column = i;
            columns.add(IntStream.range(0, position.columnSize(i))
                    .mapToObj(n -> position.cardAt(column, n) + " ")
                    .collect(Collectors.joining()));
        }
        Collections.sort(columns);
        return List.of(columns,
                IntStream.range(0, Position.CELLS).map(position::cell).sorted().boxed().toList(),
                IntStream.range(0, 4).map(position::top).boxed().toList());
    }

    /** Whether start can be won, or null if there are too many positions to tell. */
    private static Boolean exhaustiveAnswer(Position start) {
        Set<List<Object>> seen = new HashSet<>(Set.of(key(start)));
        Deque<Position> todo = new ArrayDeque<>(List.of(start));
        while (!todo.isEmpty()) {
            Position position = todo.pop();
            if (position.isWon()) {
                return true;
            }
            for (Move move : position.legalMoves()) {
                Position after = position.apply(move);
                if (seen.add(key(after))) {
                    if (seen.size() > 1000) {
                        return null;
                    }
                    todo.push(after);
                }
            }
        }
        return false;
    }

    @Test
    void agreesWithAnExhaustiveSearch() {
        Random random = new Random(3);
        int won = 0;
        int lost = 0;
        for (int i = 0; i < 80; i++) {
            Position start = smallBoard(random);
            Boolean expected = exhaustiveAnswer(start);
            if (expected == null) {
                continue;
            }
            Solver.Result result = new Solver().solve(start);
            if (expected) {
                won++;
                checkSolution(start, result);
            } else {
                lost++;
                assertEquals(Solver.Status.UNSOLVABLE, result.status(), start.toString());
            }
        }
        // Guard against the generator drifting into testing only one outcome.
        assertTrue(won >= 10 && lost >= 10, won + " won, " + lost + " lost");
    }

    // --- limits and cancelling ---

    @Test
    void positionLimit() {
        Solver.Result result = new Solver().maxPositions(500).solve(Deals.deal(11982));
        assertEquals(Solver.Status.GAVE_UP, result.status());
        assertEquals(List.of(), result.moves());
        assertTrue(result.positions() <= 500);
    }

    @Test
    void timeLimit() {
        long began = System.nanoTime();
        Solver.Result result = new Solver().maxMillis(20).solve(Deals.deal(11982));
        assertEquals(Solver.Status.GAVE_UP, result.status());
        assertTrue(System.nanoTime() - began < 1_000_000_000L);
    }

    @Test
    void nonsenseLimitsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Solver().maxPositions(0));
        assertThrows(IllegalArgumentException.class, () -> new Solver().maxMillis(-1));
    }

    @Test
    void canBeCancelledFromAnotherThread() throws InterruptedException {
        AtomicBoolean cancel = new AtomicBoolean();
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                while (true) {
                    new Solver().cancelledWhen(cancel::get).solve(Deals.deal(11982));
                }
            } catch (CancellationException e) {
                thrown.set(e);
            }
        });
        thread.start();
        Thread.sleep(50);
        cancel.set(true);
        thread.join(1000);
        assertFalse(thread.isAlive());
        assertInstanceOf(CancellationException.class, thrown.get());
    }

    // --- many deals ---

    @ParameterizedTest
    @ValueSource(ints = {11982, 146692, 186216, 455889, 495505, 512118, 517776, 781948})
    void provesTheImpossibleDeals(int number) {
        assertEquals(Solver.Status.UNSOLVABLE, new Solver().solve(Deals.deal(number)).status());
    }

    @Test
    void solvesTheFirstThousandDeals() {
        for (int number = 1; number <= 1000; number++) {
            checkSolution(Deals.deal(number), new Solver().solve(Deals.deal(number)));
        }
    }
}
