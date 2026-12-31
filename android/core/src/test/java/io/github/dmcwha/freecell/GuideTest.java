package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class GuideTest {
    /** Stands in for BackgroundSolver and answers when told to. */
    static final class FakeSearch implements Guide.Search {
        Solver.Result answer;
        boolean cancelled;

        @Override
        public Solver.Result poll() {
            return answer;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }

    private static final Position START = board("", tops(13, 13, 13, 11), "QS KS");
    private static final List<Move> SOLUTION =
            Stream.of("c0>f0", "c0>h3", "f0>h3").map(Move::parse).toList();

    private final List<FakeSearch> started = new ArrayList<>();
    private final Guide guide = new Guide(position -> {
        started.add(new FakeSearch());
        return started.get(started.size() - 1);
    });

    private void answer(Solver.Status status, List<Move> moves) {
        started.get(started.size() - 1).answer = new Solver.Result(status, moves, 1, 0);
        guide.update();
    }

    @Test
    void solvesAndRemembersTheWholeSolution() {
        assertNull(guide.verdict(START));
        guide.lookInto(START);
        guide.update();
        assertTrue(guide.isWorking());
        assertNull(guide.nextMove(START));
        answer(Solver.Status.SOLVED, SOLUTION);
        assertFalse(guide.isWorking());
        Position p = START;
        for (Move move : SOLUTION) {
            assertEquals(Solver.Status.SOLVED, guide.verdict(p));
            assertEquals(move, guide.nextMove(p));
            p = p.apply(move);
            guide.lookInto(p);
        }
        assertEquals(Solver.Status.SOLVED, guide.verdict(p));
        assertNull(guide.nextMove(p));
        assertEquals(1, started.size());
    }

    @ParameterizedTest
    @EnumSource(names = {"UNSOLVABLE", "GAVE_UP"})
    void remembersBadNews(Solver.Status status) {
        guide.lookInto(START);
        answer(status, List.of());
        guide.lookInto(START);
        assertEquals(status, guide.verdict(START));
        assertEquals(1, started.size());
    }

    @Test
    void aNewPositionReplacesTheOldSearch() {
        guide.stop();
        guide.lookInto(START);
        guide.lookInto(START);
        assertEquals(1, started.size());
        guide.lookInto(START.apply(SOLUTION.get(0)));
        assertTrue(started.get(0).cancelled);
        assertFalse(started.get(1).cancelled);
        guide.stop();
        assertTrue(started.get(1).cancelled);
        assertFalse(guide.isWorking());
    }

    @ParameterizedTest
    @CsvSource({"1,true", "1,false", "617,true", "617,false"})
    void followingTheGuideWinsWithoutSolvingAgain(int deal, boolean autoPlay) {
        Session s = new Session(deal, () -> 0);
        s.setAutoPlay(autoPlay);
        guide.lookInto(s.position());
        answer(Solver.Status.SOLVED, new Solver().solve(Deals.deal(deal)).moves());
        while (!s.isWon()) {
            s.play(guide.nextMove(s.position()));
        }
        assertEquals(1, started.size());
    }

    // --- the real thing ---

    private static Solver.Result await(Guide.Search search) throws InterruptedException {
        Solver.Result result;
        while ((result = search.poll()) == null) {
            Thread.sleep(2);
        }
        return result;
    }

    @Test
    @Timeout(20)
    void backgroundSolverGivesTheSameAnswer() throws InterruptedException {
        BackgroundSolver solver = new BackgroundSolver();
        assertEquals(new Solver().solve(Deals.deal(1)).moves(),
                await(solver.start(Deals.deal(1))).moves());
    }

    @Test
    @Timeout(20)
    void aCancelledSearchStopsAndMakesWayForTheNext() throws InterruptedException {
        BackgroundSolver solver = new BackgroundSolver();
        long began = System.nanoTime();
        List<Guide.Search> old = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            old.add(solver.start(Deals.deal(2172))); // takes over a second
            old.get(i).cancel();
        }
        assertEquals(Solver.Status.SOLVED, await(solver.start(Deals.deal(1))).status());
        assertTrue(System.nanoTime() - began < 5_000_000_000L);
        assertTrue(old.stream().allMatch(search -> search.poll() == null));
    }

    @Test
    @Timeout(20)
    void aFailureCountsAsGivingUp() throws InterruptedException {
        for (Throwable failure : List.of(new OutOfMemoryError(), new IllegalStateException())) {
            BackgroundSolver solver = new BackgroundSolver((position, cancelled) -> {
                if (failure instanceof Error error) {
                    throw error;
                }
                throw (RuntimeException) failure;
            });
            assertEquals(Solver.Status.GAVE_UP, await(solver.start(START)).status());
            assertEquals(Solver.Status.GAVE_UP, await(solver.start(START)).status());
        }
    }
}
