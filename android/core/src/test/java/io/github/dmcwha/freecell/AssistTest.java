package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssistTest implements Assist.Table {
    private long now = 10_000;
    private Session session = new Session(1, () -> now);
    private boolean gliding;
    private Move hint;
    private final List<String> messages = new ArrayList<>();
    private final List<GuideTest.FakeSearch> searches = new ArrayList<>();
    private Assist assist;

    @BeforeEach
    void start() {
        assist = new Assist(this, new Guide(position -> {
            searches.add(new GuideTest.FakeSearch());
            return searches.get(searches.size() - 1);
        }), () -> now);
    }

    @Override
    public Session session() {
        return session;
    }

    @Override
    public void play(Move move) {
        session.play(move);
        assist.changed();
    }

    @Override
    public boolean isGliding() {
        return gliding;
    }

    @Override
    public void showHint(Move move) {
        hint = move;
    }

    @Override
    public void tell(String message) {
        messages.add(message);
    }

    private void answer(Solver.Status status) {
        List<Move> moves = status == Solver.Status.SOLVED
                ? new Solver().solve(session.position()).moves() : List.of();
        searches.get(searches.size() - 1).answer = new Solver.Result(status, moves, 1, 0);
        assist.tick();
    }

    private void tickAfter(long millis) {
        now += millis;
        assist.tick();
    }

    // --- hints ---

    @Test
    void aHintShowsTheNextMoveButDoesNotPlayIt() {
        assist.hint();
        assertTrue(assist.needsTicks());
        assertFalse(assist.isSearching()); // not until a moment has passed
        tickAfter(500);
        assertTrue(assist.isSearching());
        answer(Solver.Status.SOLVED);
        assertTrue(session.position().isLegal(hint));
        assertEquals(0, session.moveCount());
        assertFalse(session.isAssisted());
        assertFalse(assist.isSearching());
        assertFalse(assist.needsTicks());
    }

    @Test
    void movingOnDropsTheHint() {
        assist.hint();
        play(Move.parse("c0>f0"));
        assertTrue(searches.get(0).cancelled);
        assertFalse(assist.needsTicks());
        assist.tick();
        assertNull(hint);
    }

    @Test
    void badNews() {
        assist.hint();
        answer(Solver.Status.UNSOLVABLE);
        assertEquals(List.of(Assist.NO_WIN_AT_ALL), messages);
        play(Move.parse("c0>f0"));
        assist.hint();
        answer(Solver.Status.UNSOLVABLE);
        assertEquals(Assist.NO_WIN, messages.get(1));
        play(Move.parse("c0>f1"));
        assist.showSolution();
        answer(Solver.Status.GAVE_UP);
        assertEquals(Assist.NO_ANSWER, messages.get(2));
        assertFalse(assist.isShowing());
        assertFalse(assist.needsTicks());
    }

    // --- the solution ---

    @Test
    void theSolutionPlaysItselfAtTheChosenSpeed() {
        assist.showSolution();
        assertFalse(assist.canStep());
        answer(Solver.Status.SOLVED); // the first move is made at once
        assertTrue(session.isAssisted());
        Move first = session.lastMove();
        assertNotNull(first);
        tickAfter(Settings.Speed.NORMAL.millis - 10);
        assertSame(first, session.lastMove());
        gliding = true;
        tickAfter(1000);
        assertSame(first, session.lastMove());
        gliding = false;
        int guard = 0;
        while (!session.isWon()) {
            assertTrue(assist.isShowing() && assist.isPlaying() && guard++ < 300);
            tickAfter(Settings.Speed.NORMAL.millis);
        }
        assertFalse(assist.isShowing());
        assertFalse(assist.needsTicks());
        assertEquals(1, searches.size());
    }

    @Test
    void pausingSteppingAndSpeed() {
        assist.showSolution();
        answer(Solver.Status.SOLVED);
        assist.pause();
        int moves = session.moveCount();
        tickAfter(9000);
        assertEquals(moves, session.moveCount());
        assertFalse(assist.needsTicks());
        assertTrue(assist.isShowing() && !assist.isPlaying() && assist.canStep());
        assist.step();
        assertTrue(session.moveCount() > moves);
        assertTrue(assist.isShowing());
        assist.playOrPause();
        assertTrue(assist.isPlaying());
        assist.setSpeed(Settings.Speed.FAST);
        moves = session.moveCount();
        assist.tick();
        tickAfter(Settings.Speed.FAST.millis);
        assertTrue(session.moveCount() > moves);
    }

    @Test
    void thePlayersOwnMoveEndsTheSolution() {
        assist.showSolution();
        answer(Solver.Status.SOLVED);
        assist.pause();
        session.undo();
        assist.changed();
        assertFalse(assist.isShowing());
        assist.showSolution();
        assist.stopSolution();
        assertFalse(assist.isShowing());
    }

    @Test
    void stoppingWhileSearchingDropsTheSearch() {
        assist.showSolution();
        assist.stopSolution();
        assertTrue(searches.get(0).cancelled);
        assertFalse(assist.needsTicks());
    }

    // --- dead ends ---

    @Test
    void deadEndsAreNoticedOnlyIfAskedFor() {
        play(Move.parse("c0>f0"));
        assertEquals(0, searches.size());
        assist.setNotices(true);
        assertEquals(1, searches.size());
        answer(Solver.Status.UNSOLVABLE);
        assertTrue(assist.isDeadEnd());
        assertEquals(List.of(), messages);
        session.undo();
        assist.changed();
        assertFalse(assist.isDeadEnd());
        session.redo();
        assist.changed();
        assertTrue(assist.isDeadEnd()); // remembered
        assist.setNotices(false);
        assertFalse(assist.isDeadEnd());
    }

    @Test
    void noNoticesOnceWon() {
        session = new Session(1, new Game(board("", tops(13, 13, 13, 12), "KS")), () -> now);
        assist.changed();
        assist.setNotices(true);
        int before = searches.size();
        play(Move.parse("c0>h3"));
        assertEquals(before, searches.size());
        assertFalse(assist.needsTicks());
    }
}
